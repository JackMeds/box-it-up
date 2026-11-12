package dev.jackmeds.freezefactory.profiling;

import dev.jackmeds.freezefactory.api.ConservationResult;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SamplingSession;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.server.IsolationGuard;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Track B implementation of {@link SamplingService} (PLAN §2.5.2–§2.5.4).
 */
public final class SamplingServiceImpl implements SamplingService {
    public static final SamplingServiceImpl INSTANCE = new SamplingServiceImpl();

    @Override
    public Map<ItemResource, Long> takeSnapshot(ServerLevel level, SealBox box) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(box, "box");
        // #49: the box's own null-face reads must not be refused by the isolation capability guard.
        return IsolationGuard.withInternalSnapshot(() -> snapshotMembers(level, box));
    }

    private static Map<ItemResource, Long> snapshotMembers(ServerLevel level, SealBox box) {

        Map<ItemResource, Long> counts = new LinkedHashMap<>();
        for (BlockPos cursor : box.allPositions()) {
            if (!box.isProtectedMember(cursor)) {
                continue;
            }
            BlockEntity be = level.getBlockEntity(cursor);
            if (be == null || be.isRemoved()) {
                continue;
            }
            if (be instanceof Container container) {
                int size = container.getContainerSize();
                for (int slot = 0; slot < size; slot++) {
                    ItemStack stack = container.getItem(slot);
                    if (!stack.isEmpty() && stack.getCount() > 0) {
                        ItemResource resource = ItemResource.of(stack);
                        if (!resource.isEmpty()) {
                            counts.merge(resource, (long) stack.getCount(), Long::sum);
                        }
                    }
                }
            } else {
                BlockPos bePos = be.getBlockPos();
                ResourceHandler<ItemResource> handler = Capabilities.Item.BLOCK.getCapability(
                        level, bePos, be.getBlockState(), be, null);
                if (handler != null) {
                    int size = handler.size();
                    for (int i = 0; i < size; i++) {
                        ItemResource resource = handler.getResource(i);
                        long amount = handler.getAmountAsLong(i);
                        if (resource != null && !resource.isEmpty() && amount > 0L) {
                            counts.merge(resource, amount, Long::sum);
                        }
                    }
                }
            }
        }
        return ResourceCounts.normalize(counts);
    }

    @Override
    public ConservationResult computeConservation(
            Map<ItemResource, Long> inLedger,
            Map<ItemResource, Long> outLedger,
            Map<ItemResource, Long> s0,
            Map<ItemResource, Long> s1,
            long windowTicks) {
        Map<ItemResource, Long> normIn = ResourceCounts.normalize(inLedger);
        Map<ItemResource, Long> normOut = ResourceCounts.normalize(outLedger);
        Map<ItemResource, Long> normS0 = ResourceCounts.normalize(s0);
        Map<ItemResource, Long> normS1 = ResourceCounts.normalize(s1);

        Set<ItemResource> allResources = new LinkedHashSet<>();
        allResources.addAll(normIn.keySet());
        allResources.addAll(normOut.keySet());
        allResources.addAll(normS0.keySet());
        allResources.addAll(normS1.keySet());

        Map<ItemResource, Long> deltaSnapshot = new LinkedHashMap<>();
        Map<ItemResource, Long> net = new LinkedHashMap<>();
        for (ItemResource r : allResources) {
            if (r == null || r.isEmpty()) {
                continue;
            }
            long ds = ResourceCounts.get(normS1, r) - ResourceCounts.get(normS0, r);
            if (ds != 0L) {
                deltaSnapshot.put(r, ds);
            }
            long p = ResourceCounts.get(normOut, r) - ResourceCounts.get(normIn, r) + ds;
            if (p != 0L) {
                net.put(r, p);
            }
        }

        if (hasComponentDrift(deltaSnapshot) || hasComponentDrift(net)) {
            return new ConservationResult(net, Optional.of(RejectReason.COMPONENT_DRIFT));
        }

        boolean hasPositiveOutput = false;
        for (long p : net.values()) {
            if (p > 0L) {
                hasPositiveOutput = true;
                break;
            }
        }
        if (!hasPositiveOutput) {
            return new ConservationResult(net, Optional.of(RejectReason.NO_NET_OUTPUT));
        }

        return new ConservationResult(net, Optional.empty());
    }

    @Override
    public SamplingSession createSession(SealBox box) {
        Objects.requireNonNull(box, "box");
        return new SamplingSessionImpl(this);
    }

    /**
     * Detects §2.5.3 component drift: the same {@link Item} appears under distinct component variants with one
     * variant increasing ({@code > 0}) and another variant decreasing ({@code < 0}).
     */
    private static boolean hasComponentDrift(Map<ItemResource, Long> deltas) {
        Map<Item, Integer> signMasks = new IdentityHashMap<>();
        for (Map.Entry<ItemResource, Long> entry : deltas.entrySet()) {
            ItemResource resource = entry.getKey();
            long value = entry.getValue();
            if (resource == null || resource.isEmpty() || value == 0L) {
                continue;
            }
            int bit = value > 0L ? 1 : 2;
            int mask = signMasks.merge(resource.getItem(), bit, (a, b) -> a | b);
            if (mask == 3) {
                return true;
            }
        }
        return false;
    }
}
