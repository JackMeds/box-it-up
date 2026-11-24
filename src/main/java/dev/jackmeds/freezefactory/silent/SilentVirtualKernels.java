package dev.jackmeds.freezefactory.silent;

import dev.jackmeds.freezefactory.api.ChunkSilentData;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import dev.jackmeds.freezefactory.mixin.common.AbstractFurnaceAccessor;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.FreezeEngine;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/**
 * Helper kernels for L1 idle fingerprinting, L2-A single-furnace stepped virtualization, and L2-B atomic cluster
 * execution (CR-3). Keeps {@link SilentOptManager} concise and focused on lifecycle scheduling.
 */
final class SilentVirtualKernels {
    private SilentVirtualKernels() {
    }

    /** Computes a deterministic fingerprint of {@code be} + its 6 neighbors (+ item entities above hoppers). */
    static long computeNodeFingerprint(ServerLevel level, BlockPos pos, BlockEntity be) {
        long hash = 1469598103934665603L;
        hash = mix(hash, be.saveWithoutMetadata(level.registryAccess()).toString().hashCode());
        hash = mix(hash, neighborFingerprint(level, pos, be));
        return hash;
    }

    static long neighborFingerprint(ServerLevel level, BlockPos pos, @Nullable BlockEntity selfBe) {
        long hash = 2166136261L;
        for (Direction d : Direction.values()) {
            BlockPos adjPos = pos.relative(d);
            BlockState adjState = level.getBlockState(adjPos);
            hash = mix(hash, Block.getId(adjState));
            BlockEntity adjBe = level.getBlockEntity(adjPos);
            if (adjBe != null) {
                hash = mix(hash, inventorySummary(level, adjPos, adjState, adjBe, d.getOpposite()));
            }
        }
        if (selfBe instanceof HopperBlockEntity) {
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(pos.getX(), pos.getY() + 1.0, pos.getZ(), pos.getX() + 1.0, pos.getY() + 2.0, pos.getZ() + 1.0),
                    e -> !e.isRemoved());
            hash = mix(hash, items.size());
        }
        return hash;
    }

    private static long inventorySummary(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be, Direction face) {
        if (be instanceof Container c) {
            long h = c.getContainerSize();
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (!s.isEmpty()) {
                    h = mix(h, s.getItem().hashCode());
                    h = mix(h, s.getCount());
                }
            }
            return h;
        }
        ResourceHandler<ItemResource> handler = Capabilities.Item.BLOCK.getCapability(level, pos, state, be, face);
        if (handler != null) {
            long h = handler.size();
            for (int i = 0; i < handler.size(); i++) {
                long amt = handler.getAmountAsLong(i);
                if (amt > 0) {
                    h = mix(h, handler.getResource(i).hashCode());
                    h = mix(h, amt);
                }
            }
            return h;
        }
        return 0L;
    }

    static boolean isIdleFurnace(AbstractFurnaceBlockEntity furnace, ServerLevel level) {
        AbstractFurnaceAccessor acc = (AbstractFurnaceAccessor) furnace;
        if (acc.ff$getLitTimeRemaining() > 0) {
            return false;
        }
        NonNullList<ItemStack> items = acc.ff$getItems();
        ItemStack ingredient = items.get(0);
        ItemStack fuel = items.get(1);
        if (ingredient.isEmpty() || fuel.isEmpty()) {
            return true;
        }
        Optional<? extends RecipeHolder<? extends AbstractCookingRecipe>> recipe =
                acc.ff$getQuickCheck().getRecipeFor(new SingleRecipeInput(ingredient), level);
        if (recipe.isEmpty()) {
            return true;
        }
        ItemStack result = recipe.get().value().assemble(new SingleRecipeInput(ingredient));
        return result.isEmpty() || !AbstractFurnaceAccessor.ff$invokeCanBurn(items, furnace.getMaxStackSize(), result);
    }

    static @Nullable Recipe inspectActiveFurnaceRecipe(ServerLevel level, AbstractFurnaceBlockEntity furnace) {
        AbstractFurnaceAccessor acc = (AbstractFurnaceAccessor) furnace;
        if (acc.ff$getLitTimeRemaining() <= 0) {
            return null;
        }
        NonNullList<ItemStack> items = acc.ff$getItems();
        ItemStack ingredient = items.get(0);
        ItemStack fuel = items.get(1);
        if (ingredient.isEmpty() || fuel.isEmpty()) {
            return null;
        }
        if (fuel.getCraftingRemainder() != null) {
            return null;
        }
        Optional<? extends RecipeHolder<? extends AbstractCookingRecipe>> holderOpt =
                acc.ff$getQuickCheck().getRecipeFor(new SingleRecipeInput(ingredient), level);
        if (holderOpt.isEmpty()) {
            return null;
        }
        RecipeHolder<? extends AbstractCookingRecipe> holder = holderOpt.get();
        ItemStack result = holder.value().assemble(new SingleRecipeInput(ingredient));
        if (result.isEmpty() || !AbstractFurnaceAccessor.ff$invokeCanBurn(items, furnace.getMaxStackSize(), result)) {
            return null;
        }
        int cookTicks = Math.max(1, AbstractFurnaceAccessor.ff$invokeGetTotalCookTime(holder, furnace));
        int burnDuration = Math.max(1, acc.ff$invokeGetBurnDuration(level, fuel));
        // Express recipe over burnDuration ticks so integer fuel count >= 1 is clean and accurate
        long window = Math.max(cookTicks, burnDuration);
        long itemsCooked = Math.max(1L, window / cookTicks);
        long fuelUsed = Math.max(1L, (itemsCooked * cookTicks + burnDuration - 1) / burnDuration);
        long exactWindow = itemsCooked * cookTicks;

        Map<ItemResource, Long> in = new LinkedHashMap<>();
        in.put(ItemResource.of(ingredient), itemsCooked);
        ItemResource fuelRes = ItemResource.of(fuel);
        if (!fuelRes.isEmpty()) {
            in.merge(fuelRes, fuelUsed, Long::sum);
        }
        Map<ItemResource, Long> out = new LinkedHashMap<>();
        out.put(ItemResource.of(result), itemsCooked * result.getCount());
        return new Recipe(in, out, exactWindow);
    }

    /**
     * Advances a silently virtualized single furnace by {@code dt} ticks via O(completions) jumps.
     * Returns {@code true} if the furnace can remain virtualized, {@code false} when it hits empty/full and must wake.
     */
    static boolean stepVirtualFurnace(ServerLevel level, BlockPos pos, AbstractFurnaceBlockEntity furnace, long dt) {
        if (dt <= 0L) {
            return true;
        }
        AbstractFurnaceAccessor acc = (AbstractFurnaceAccessor) furnace;
        NonNullList<ItemStack> items = acc.ff$getItems();
        boolean changed = false;
        long remaining = dt;

        while (remaining > 0L) {
            ItemStack ingredient = items.get(0);
            if (ingredient.isEmpty()) {
                finishFurnaceStep(level, pos, furnace, acc, changed, false);
                return false;
            }
            SingleRecipeInput singleInput = new SingleRecipeInput(ingredient);
            RecipeHolder<? extends AbstractCookingRecipe> holder =
                    acc.ff$getQuickCheck().getRecipeFor(singleInput, level).orElse(null);
            if (holder == null) {
                finishFurnaceStep(level, pos, furnace, acc, changed, acc.ff$getLitTimeRemaining() > 0);
                return false;
            }
            ItemStack burnResult = holder.value().assemble(singleInput);
            if (burnResult.isEmpty() || !AbstractFurnaceAccessor.ff$invokeCanBurn(items, furnace.getMaxStackSize(), burnResult)) {
                finishFurnaceStep(level, pos, furnace, acc, changed, acc.ff$getLitTimeRemaining() > 0);
                return false;
            }

            if (acc.ff$getLitTimeRemaining() <= 0) {
                ItemStack fuel = items.get(1);
                if (fuel.isEmpty() || fuel.getCraftingRemainder() != null) {
                    acc.ff$setCookingTimer(0);
                    finishFurnaceStep(level, pos, furnace, acc, true, false);
                    return false;
                }
                int newLitTime = acc.ff$invokeGetBurnDuration(level, fuel);
                if (newLitTime <= 0) {
                    acc.ff$setCookingTimer(0);
                    finishFurnaceStep(level, pos, furnace, acc, true, false);
                    return false;
                }
                float newSpeed = acc.ff$invokeGetSpeedMultiplier(level, fuel);
                acc.ff$setLitTimeRemaining(newLitTime);
                acc.ff$setLitTotalTime(newLitTime);
                acc.ff$setSpeedMultiplier(newSpeed);
                if (acc.ff$getCookingTotalTime() > 0 && acc.ff$getCookingTimer() < acc.ff$getCookingTotalTime()) {
                    float ratio = (float) acc.ff$getCookingTimer() / (float) acc.ff$getCookingTotalTime();
                    int nextTotal = AbstractFurnaceAccessor.ff$invokeGetTotalCookTime(holder, furnace);
                    acc.ff$setCookingTotalTime(nextTotal);
                    acc.ff$setCookingTimer((int) Math.ceil(ratio * nextTotal));
                }
                fuel.shrink(1);
                changed = true;
            }

            int cookTotal = acc.ff$getCookingTotalTime();
            if (cookTotal <= 0) {
                cookTotal = AbstractFurnaceAccessor.ff$invokeGetTotalCookTime(holder, furnace);
                acc.ff$setCookingTotalTime(cookTotal);
            }
            int cookLeft = Math.max(1, cookTotal - acc.ff$getCookingTimer());
            int litLeft = Math.max(1, acc.ff$getLitTimeRemaining());
            long step = Math.min(remaining, Math.min(cookLeft, litLeft));

            acc.ff$setLitTimeRemaining((int) (litLeft - step));
            acc.ff$setCookingTimer((int) (acc.ff$getCookingTimer() + step));
            remaining -= step;
            changed = true;

            if (acc.ff$getCookingTimer() >= cookTotal) {
                acc.ff$setCookingTimer(0);
                acc.ff$setCookingTotalTime(AbstractFurnaceAccessor.ff$invokeGetTotalCookTime(holder, furnace));
                AbstractFurnaceAccessor.ff$invokeBurn(items, ingredient, burnResult);
                furnace.setRecipeUsed(holder);
            }
        }

        finishFurnaceStep(level, pos, furnace, acc, changed, acc.ff$getLitTimeRemaining() > 0);
        return true;
    }

    private static void finishFurnaceStep(ServerLevel level, BlockPos pos, AbstractFurnaceBlockEntity furnace,
            AbstractFurnaceAccessor acc, boolean changed, boolean lit) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(AbstractFurnaceBlock.LIT) && state.getValue(AbstractFurnaceBlock.LIT) != lit) {
            state = state.setValue(AbstractFurnaceBlock.LIT, lit);
            level.setBlockAndUpdate(pos, state);
            changed = true;
        }
        if (changed) {
            furnace.setChanged();
        }
    }

    /** Snapshots all item stacks across a set of block entities inside an L2-B silent cluster. */
    static Map<ItemResource, Long> snapshotPositions(ServerLevel level, Set<BlockPos> positions) {
        Map<ItemResource, Long> counts = new LinkedHashMap<>();
        for (BlockPos p : positions) {
            BlockEntity be = level.getBlockEntity(p);
            if (be == null || be.isRemoved()) {
                continue;
            }
            if (be instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack s = c.getItem(i);
                    if (!s.isEmpty() && s.getCount() > 0) {
                        ItemResource res = ItemResource.of(s);
                        if (!res.isEmpty()) {
                            counts.merge(res, (long) s.getCount(), Long::sum);
                        }
                    }
                }
            } else {
                ResourceHandler<ItemResource> h = Capabilities.Item.BLOCK.getCapability(level, p, be.getBlockState(), be, null);
                if (h != null) {
                    for (int i = 0; i < h.size(); i++) {
                        ItemResource r = h.getResource(i);
                        long amt = h.getAmountAsLong(i);
                        if (r != null && !r.isEmpty() && amt > 0) {
                            counts.merge(r, amt, Long::sum);
                        }
                    }
                }
            }
        }
        return ResourceCounts.normalize(counts);
    }

    /** Executes one atomic cumulative-target transfer between virtual external containers of an L2-B cluster. */
    static int executeClusterPoll(ServerLevel level, SilentOptManager.L2ClusterEntry cluster, long gameTime) {
        int pollTicks = Math.max(1, FFConfig.pollTicks());
        long dt;
        if (cluster.lastExecTick < 0L) {
            dt = pollTicks;
            cluster.lastExecTick = gameTime;
        } else {
            long elapsed = gameTime - cluster.lastExecTick;
            if (elapsed < pollTicks) {
                if (elapsed < 0L) {
                    cluster.lastExecTick = gameTime;
                }
                return 0;
            }
            dt = Math.min(elapsed, (long) pollTicks * Math.max(1, FFConfig.backlogPolls()));
            cluster.lastExecTick = gameTime;
        }

        long candidateTicks = cluster.accTicks + dt;
        Recipe recipe = cluster.recipe;

        Map<ItemResource, Integer> dIn = new LinkedHashMap<>();
        for (Map.Entry<ItemResource, Long> e : recipe.inputs().entrySet()) {
            long target = targetAt(e.getValue(), candidateTicks, recipe.ticks());
            long delta = target - ResourceCounts.get(cluster.consumed, e.getKey());
            if (delta > Integer.MAX_VALUE) {
                return -1;
            }
            if (delta > 0L) {
                dIn.put(e.getKey(), (int) delta);
            }
        }

        Map<ItemResource, Integer> dOut = new LinkedHashMap<>();
        for (Map.Entry<ItemResource, Long> e : recipe.outputs().entrySet()) {
            long target = targetAt(e.getValue(), candidateTicks, recipe.ticks());
            long delta = target - ResourceCounts.get(cluster.produced, e.getKey());
            if (delta > Integer.MAX_VALUE) {
                return -1;
            }
            if (delta > 0L) {
                dOut.put(e.getKey(), (int) delta);
            }
        }

        if (dIn.isEmpty() && dOut.isEmpty()) {
            cluster.accTicks = candidateTicks;
            return 0;
        }

        List<ResourceHandler<ItemResource>> inHandlers = resolveHandlers(level, cluster.inputContainers);
        List<ResourceHandler<ItemResource>> outHandlers = resolveHandlers(level, cluster.outputContainers);
        if (inHandlers.isEmpty() || outHandlers.isEmpty()) {
            return -1;
        }

        try (Transaction tx = Transaction.openRoot()) {
            for (Map.Entry<ItemResource, Integer> e : dIn.entrySet()) {
                int remaining = e.getValue();
                for (ResourceHandler<ItemResource> h : inHandlers) {
                    if (remaining <= 0) {
                        break;
                    }
                    remaining -= h.extract(e.getKey(), remaining, tx);
                }
                if (remaining > 0) {
                    return -1;
                }
            }
            for (Map.Entry<ItemResource, Integer> e : dOut.entrySet()) {
                int remaining = e.getValue();
                for (ResourceHandler<ItemResource> h : outHandlers) {
                    if (remaining <= 0) {
                        break;
                    }
                    remaining -= h.insert(e.getKey(), remaining, tx);
                }
                if (remaining > 0) {
                    return -1;
                }
            }
            tx.commit();
        }

        cluster.accTicks = candidateTicks;
        dIn.forEach((res, amt) -> cluster.consumed.merge(res, (long) amt, Long::sum));
        dOut.forEach((res, amt) -> cluster.produced.merge(res, (long) amt, Long::sum));
        return 1;
    }

    private static List<ResourceHandler<ItemResource>> resolveHandlers(ServerLevel level,
            List<SilentOptManager.BoundaryEndpoint> endpoints) {
        List<ResourceHandler<ItemResource>> list = new ArrayList<>(endpoints.size());
        for (SilentOptManager.BoundaryEndpoint ep : endpoints) {
            BlockEntity be = level.getBlockEntity(ep.pos());
            if (be == null || be.isRemoved()) {
                return List.of();
            }
            ResourceHandler<ItemResource> handler = Capabilities.Item.BLOCK.getCapability(
                    level, ep.pos(), be.getBlockState(), be, ep.faceTowardCluster());
            if (handler == null && be instanceof WorldlyContainer wc) {
                handler = new WorldlyContainerWrapper(wc, ep.faceTowardCluster());
            }
            if (handler == null && be instanceof Container c) {
                handler = VanillaContainerWrapper.of(c);
            }
            if (handler == null) {
                return List.of();
            }
            list.add(handler);
        }
        return list;
    }

    static boolean matchesSilentFilter(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (be.isRemoved() || level.getBlockState(pos).is(FFRegistry.SEAL_BLACKLIST)) {
            return false;
        }
        if (FFServices.query().boxAt(level, pos).isPresent()) {
            return false;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !FreezeEngine.hasLiveTicker(chunk, pos)) {
            return false;
        }
        ChunkSilentData silentData = chunk.getData(FFRegistry.SILENT_CHUNK_DATA);
        if (silentData.isExempt(pos)) {
            return false;
        }
        return be instanceof AbstractFurnaceBlockEntity
                || be instanceof HopperBlockEntity
                || be instanceof Container
                || Capabilities.Item.BLOCK.getCapability(level, pos, be.getBlockState(), be, null) != null;
    }

    static void syncChunkSilentNodes(ServerLevel level, LevelChunk chunk, List<SilentNodeInfo> nodes) {
        ChunkSilentData current = chunk.getData(FFRegistry.SILENT_CHUNK_DATA);
        if (current.activeNodes().equals(nodes)) {
            return;
        }
        chunk.setData(FFRegistry.SILENT_CHUNK_DATA, current.withActiveNodes(nodes));
        chunk.syncData(FFRegistry.SILENT_CHUNK_DATA);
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

    private static long mix(long h, long v) {
        h ^= v;
        h *= 1099511628211L;
        return h;
    }
}
