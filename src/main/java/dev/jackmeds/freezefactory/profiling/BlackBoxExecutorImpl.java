package dev.jackmeds.freezefactory.profiling;

import dev.jackmeds.freezefactory.api.BlackBoxExecutor;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SealBox;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Transactional cumulative-target black box executor (PLAN §2.5.5).
 */
public final class BlackBoxExecutorImpl implements BlackBoxExecutor {
    private static final String KEY_LAST_GAME_TIME = "last_game_time";
    private static final String KEY_ACC_TICKS = "acc_ticks";
    private static final String KEY_CONSUMED = "consumed";
    private static final String KEY_PRODUCED = "produced";

    private final Recipe recipe;
    private long lastGameTime = -1L;
    private long accTicks;
    private final Map<ItemResource, Long> consumed = new LinkedHashMap<>();
    private final Map<ItemResource, Long> produced = new LinkedHashMap<>();

    public BlackBoxExecutorImpl(Recipe recipe) {
        this.recipe = Objects.requireNonNull(recipe, "recipe");
    }

    @Override
    public Recipe recipe() {
        return recipe;
    }

    @Override
    public boolean tickPoll(ServerLevel level, SealBox box, long gameTime) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(box, "box");

        int pollTicks = Math.max(1, FFConfig.pollTicks());
        int backlogPolls = Math.max(1, FFConfig.backlogPolls());

        long dt;
        if (lastGameTime < 0L) {
            dt = pollTicks;
            lastGameTime = gameTime;
        } else {
            long elapsed = gameTime - lastGameTime;
            if (elapsed < pollTicks) {
                if (elapsed < 0L) {
                    lastGameTime = gameTime;
                }
                return false;
            }
            long maxStep = (long) pollTicks * (long) backlogPolls;
            dt = Math.clamp(elapsed, 0L, maxStep);
            lastGameTime = gameTime;
        }

        if (!(level.getBlockEntity(box.inputPortPos()) instanceof PortLedgerAccess inPort)
                || !(level.getBlockEntity(box.outputPortPos()) instanceof PortLedgerAccess outPort)) {
            return false;
        }

        long candidateTicks = accTicks + dt;

        Map<ItemResource, Integer> dIn = new LinkedHashMap<>();
        for (Map.Entry<ItemResource, Long> entry : recipe.inputs().entrySet()) {
            ItemResource res = entry.getKey();
            long target = targetAt(entry.getValue(), candidateTicks, recipe.ticks());
            long delta = target - ResourceCounts.get(consumed, res);
            if (delta > Integer.MAX_VALUE) {
                return false;
            }
            if (delta > 0L) {
                dIn.put(res, (int) delta);
            }
        }

        Map<ItemResource, Integer> dOut = new LinkedHashMap<>();
        for (Map.Entry<ItemResource, Long> entry : recipe.outputs().entrySet()) {
            ItemResource res = entry.getKey();
            long target = targetAt(entry.getValue(), candidateTicks, recipe.ticks());
            long delta = target - ResourceCounts.get(produced, res);
            if (delta > Integer.MAX_VALUE) {
                return false;
            }
            if (delta > 0L) {
                dOut.put(res, (int) delta);
            }
        }

        if (dIn.isEmpty() && dOut.isEmpty()) {
            accTicks = candidateTicks;
            return false;
        }

        ResourceHandler<ItemResource> inBuf = inPort.getBufferHandler();
        ResourceHandler<ItemResource> outBuf = outPort.getBufferHandler();
        try (Transaction tx = Transaction.openRoot()) {
            for (Map.Entry<ItemResource, Integer> entry : dIn.entrySet()) {
                int want = entry.getValue();
                int extracted = inBuf.extract(entry.getKey(), want, tx);
                if (extracted != want) {
                    return false;
                }
            }
            for (Map.Entry<ItemResource, Integer> entry : dOut.entrySet()) {
                int want = entry.getValue();
                int inserted = outBuf.insert(entry.getKey(), want, tx);
                if (inserted != want) {
                    return false;
                }
            }
            tx.commit();
        }

        accTicks = candidateTicks;
        dIn.forEach((res, amt) -> consumed.merge(res, (long) amt, Long::sum));
        dOut.forEach((res, amt) -> produced.merge(res, (long) amt, Long::sum));
        return true;
    }

    @Override
    public void saveState(ValueOutput output) {
        Objects.requireNonNull(output, "output");
        output.putLong(KEY_LAST_GAME_TIME, lastGameTime);
        output.putLong(KEY_ACC_TICKS, accTicks);
        output.store(KEY_CONSUMED, ResourceCounts.CODEC, ResourceCounts.normalize(consumed));
        output.store(KEY_PRODUCED, ResourceCounts.CODEC, ResourceCounts.normalize(produced));
    }

    @Override
    public void loadState(ValueInput input) {
        Objects.requireNonNull(input, "input");
        this.lastGameTime = input.getLongOr(KEY_LAST_GAME_TIME, -1L);
        this.accTicks = Math.max(0L, input.getLongOr(KEY_ACC_TICKS, 0L));
        this.consumed.clear();
        input.read(KEY_CONSUMED, ResourceCounts.CODEC).ifPresent(this.consumed::putAll);
        this.produced.clear();
        input.read(KEY_PRODUCED, ResourceCounts.CODEC).ifPresent(this.produced::putAll);
    }

    private static long targetAt(long count, long t, long ticks) {
        try {
            return Math.floorDiv(Math.multiplyExact(count, t), ticks);
        } catch (ArithmeticException overflow) {
            return BigInteger.valueOf(count)
                    .multiply(BigInteger.valueOf(t))
                    .divide(BigInteger.valueOf(ticks))
                    .longValueExact();
        }
    }
}
