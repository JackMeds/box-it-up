package dev.jackmeds.freezefactory.profiling;

import dev.jackmeds.freezefactory.api.ConservationResult;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SamplingSession;
import dev.jackmeds.freezefactory.api.SamplingStepResult;
import dev.jackmeds.freezefactory.api.SealBox;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Stateful dual-window steady-state profiler (PLAN §2.5.4).
 */
public final class SamplingSessionImpl implements SamplingSession {
    private static final double EPS = 1e-9;

    private final SamplingService samplingService;
    private long elapsedTicks;
    private long prewarmElapsed;
    private long samplingElapsed;
    private boolean inSampling;

    private int windowElapsed;
    private int windowStallTicks;
    private int totalWindows;
    private int stalledWindows;
    private long totalStarvedTicks;
    private long totalBlockedTicks;

    private Map<ItemResource, Long> s0 = Map.of();
    private @Nullable ConservationResult prevValidWindow;
    private int prevValidWindowTicks;
    private int nextCheckElapsed;
    private @Nullable SamplingStepResult terminalResult;

    public SamplingSessionImpl(SamplingService samplingService) {
        this.samplingService = Objects.requireNonNull(samplingService, "samplingService");
    }

    @Override
    public long elapsedTicks() {
        return elapsedTicks;
    }

    @Override
    public SamplingStepResult tick(ServerLevel level, SealBox box) {
        if (terminalResult != null) {
            return terminalResult;
        }
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(box, "box");

        if (!(level.getBlockEntity(box.inputPortPos()) instanceof PortLedgerAccess inPort)
                || !(level.getBlockEntity(box.outputPortPos()) instanceof PortLedgerAccess outPort)) {
            terminalResult = new SamplingStepResult.Rejected(RejectDiagnostic.of(RejectReason.PORTS_NOT_FOUND));
            return terminalResult;
        }

        elapsedTicks++;

        int prewarmTicks = Math.max(1, FFConfig.prewarmTicks());
        int windowTicks = Math.max(1, FFConfig.windowTicks());
        int minCount = Math.max(1, FFConfig.minCount());
        double tolerance = FFConfig.tolerance();
        double maxStallRatio = FFConfig.maxStallRatio();
        int maxSamplingTicks = Math.max(1, FFConfig.maxSamplingTicks());

        if (!inSampling) {
            prewarmElapsed++;
            if (prewarmElapsed < prewarmTicks) {
                return new SamplingStepResult.Prewarming(
                        computeProgressPermille(prewarmTicks, windowTicks, maxSamplingTicks));
            }
            inPort.resetLedger();
            outPort.resetLedger();
            s0 = samplingService.takeSnapshot(level, box);
            inSampling = true;
            windowElapsed = 0;
            windowStallTicks = 0;
            return new SamplingStepResult.Sampling(
                    computeProgressPermille(prewarmTicks, windowTicks, maxSamplingTicks));
        }

        samplingElapsed++;
        windowElapsed++;

        boolean starved = inPort.wasBufferEmptyLastTick() && hasInputReceiver(level, box, inPort);
        boolean blocked = outPort.wasBufferFullLastTick();
        if (starved) {
            totalStarvedTicks++;
        }
        if (blocked) {
            totalBlockedTicks++;
        }
        if (starved || blocked) {
            windowStallTicks++;
        }

        int targetTicks = prevValidWindowTicks > 0 ? prevValidWindowTicks : windowTicks;
        int checkAt = nextCheckElapsed > 0 ? nextCheckElapsed : targetTicks;
        if (windowElapsed >= checkAt) {
            double stallRatio = (double) windowStallTicks / (double) windowElapsed;
            if (stallRatio > maxStallRatio + EPS) {
                totalWindows++;
                stalledWindows++;
                prevValidWindow = null;
                prevValidWindowTicks = 0;
                nextCheckElapsed = 0;
                inPort.resetLedger();
                outPort.resetLedger();
                s0 = samplingService.takeSnapshot(level, box);
                windowElapsed = 0;
                windowStallTicks = 0;
            } else {
                Map<ItemResource, Long> inLedger = inPort.getLedgerCounts();
                Map<ItemResource, Long> outLedger = outPort.getLedgerCounts();
                Map<ItemResource, Long> s1 = samplingService.takeSnapshot(level, box);
                ConservationResult current = samplingService.computeConservation(
                        inLedger, outLedger, s0, s1, windowElapsed);
                if (!current.isOk()) {
                    totalWindows++;
                    RejectReason reason = current.rejectReason().orElse(RejectReason.NO_NET_OUTPUT);
                    terminalResult = new SamplingStepResult.Rejected(RejectDiagnostic.of(reason));
                    return terminalResult;
                }
                if (isSlowNonZero(current, minCount) && samplingElapsed < maxSamplingTicks) {
                    int step = Math.max(40, windowTicks / 4);
                    nextCheckElapsed = windowElapsed + step;
                    return new SamplingStepResult.Sampling(computeProgressPermille(prewarmTicks, windowTicks, maxSamplingTicks));
                }
                totalWindows++;
                nextCheckElapsed = 0;
                if (prevValidWindow != null && windowsConverged(prevValidWindow, current, minCount, tolerance)) {
                    Map<ItemResource, Long> mergedIn = ResourceCounts.add(prevValidWindow.inputs(), current.inputs());
                    Map<ItemResource, Long> mergedOut = ResourceCounts.add(prevValidWindow.outputs(), current.outputs());
                    Recipe recipe = new Recipe(mergedIn, mergedOut, (long) prevValidWindowTicks + windowElapsed);
                    terminalResult = new SamplingStepResult.Converged(recipe);
                    return terminalResult;
                }
                prevValidWindow = current;
                prevValidWindowTicks = windowElapsed;
                inPort.resetLedger();
                outPort.resetLedger();
                s0 = s1;
                windowElapsed = 0;
                windowStallTicks = 0;
            }
        }

        if (samplingElapsed >= maxSamplingTicks) {
            int effectiveTotal = totalWindows;
            int effectiveStalled = stalledWindows;
            if (windowElapsed > 0) {
                effectiveTotal++;
                if (((double) windowStallTicks / (double) windowElapsed) > maxStallRatio + EPS) {
                    effectiveStalled++;
                }
            }
            if (effectiveTotal > 0 && effectiveStalled * 2 > effectiveTotal) {
                BlockPos stallPos = totalStarvedTicks >= totalBlockedTicks ? box.inputPortPos() : box.outputPortPos();
                terminalResult = new SamplingStepResult.Rejected(RejectDiagnostic.of(RejectReason.STARVED, stallPos));
            } else {
                terminalResult = new SamplingStepResult.Rejected(RejectDiagnostic.of(RejectReason.NOT_STEADY));
            }
            return terminalResult;
        }

        return new SamplingStepResult.Sampling(
                computeProgressPermille(prewarmTicks, windowTicks, maxSamplingTicks));
    }

    private int computeProgressPermille(int prewarmTicks, int windowTicks, int maxSamplingTicks) {
        long nominalTotal = Math.max(1L, (long) prewarmTicks + 2L * windowTicks);
        long completedWindowTicks = prevValidWindow != null ? windowTicks : 0L;
        long nominalDone = inSampling
                ? (long) prewarmTicks + completedWindowTicks + windowElapsed
                : prewarmElapsed;
        int byNominal = (int) Math.min(999L, (nominalDone * 1000L) / nominalTotal);
        long maxTotal = Math.max(1L, (long) prewarmTicks + maxSamplingTicks);
        int byMax = (int) Math.min(999L, (elapsedTicks * 1000L) / maxTotal);
        return Math.clamp(Math.max(byNominal, byMax), 0, 999);
    }

    private static boolean windowsConverged(
            ConservationResult w1, ConservationResult w2, int minCount, double tolerance) {
        Set<ItemResource> keys = new LinkedHashSet<>();
        keys.addAll(w1.net().keySet());
        keys.addAll(w2.net().keySet());
        if (keys.isEmpty()) {
            return false;
        }
        for (ItemResource r : keys) {
            long v1 = ResourceCounts.get(w1.net(), r);
            long v2 = ResourceCounts.get(w2.net(), r);
            if ((v1 > 0L && v2 < 0L) || (v1 < 0L && v2 > 0L)) {
                return false;
            }
            long c1 = Math.abs(v1);
            long c2 = Math.abs(v2);
            if ((c1 > 0L && c1 < minCount) || (c2 > 0L && c2 < minCount)) {
                return false;
            }
            double allowedDiff = 1.0 + tolerance * Math.max(c1, c2) + EPS;
            if (Math.abs(c1 - c2) > allowedDiff) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasInputReceiver(ServerLevel level, SealBox box, PortLedgerAccess inPort) {
        Direction inner = inPort.getInnerFacing();
        BlockPos targetPos = box.inputPortPos().relative(inner);
        if (!box.contains(targetPos)) {
            return false;
        }
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be instanceof Container) {
            return true;
        }
        ResourceHandler<ItemResource> cap = Capabilities.Item.BLOCK.getCapability(
                level, targetPos, level.getBlockState(targetPos), be, inner.getOpposite());
        return cap != null;
    }

    private static boolean isSlowNonZero(ConservationResult current, int minCount) {
        for (long count : current.net().values()) {
            long abs = Math.abs(count);
            if (abs > 0 && abs < minCount) {
                return true;
            }
        }
        for (long count : current.inputs().values()) {
            if (count > 0 && count < minCount) {
                return true;
            }
        }
        for (long count : current.outputs().values()) {
            if (count > 0 && count < minCount) {
                return true;
            }
        }
        return false;
    }
}
