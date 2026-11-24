package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.SavedScheduledTick;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;
import org.jspecify.annotations.Nullable;

/**
 * Cold-path freeze mechanics (PLAN §2.4), logical-side agnostic unless noted.
 * <ul>
 *   <li>§2.4.1 tickers: rebind each protected member's {@code RebindableTickingBlockEntityWrapper} to a
 *       {@link FrozenTicker}; restore through vanilla's {@code updateBlockEntityTicker}. The ticker creation point
 *       ({@code LevelChunk#createTicker}, see {@code LevelChunkMixin}) consults {@link #isFrozenAt} so tickers rebuilt
 *       while frozen, or created on chunk reload, stay frozen.</li>
 *   <li>§2.4.2 scheduled ticks: extracted from the chunk tick containers into {@link SavedScheduledTick}s and
 *       re-scheduled with their remaining delay on unfreeze (server only).</li>
 *   <li>Per-chunk frozen box list ({@link FFFrozenChunk}): the only state read on per-tick paths.</li>
 * </ul>
 */
public final class FreezeEngine {
    private FreezeEngine() {
    }

    // ------------------------------------------------------------------ per-chunk frozen index

    /** Physically frozen boxes of {@code chunk}; derived once from the attachment for a freshly loaded chunk. */
    public static List<SealBox> frozenBoxes(LevelChunk chunk) {
        FFFrozenChunk duck = (FFFrozenChunk) chunk;
        List<SealBox> boxes = duck.ff$getFrozenBoxes();
        if (boxes == null) {
            List<SealBox> derived = new ArrayList<>();
            for (SealBox box : SealDataAccess.get(chunk).boxes()) {
                if (box.state().isFrozen()) {
                    derived.add(box);
                }
            }
            boxes = List.copyOf(derived);
            duck.ff$setFrozenBoxes(boxes);
        }
        return boxes;
    }

    /** {@code pos} is a protected member of a physically frozen box of {@code chunk}, or silently frozen (CR-3). */
    public static boolean isFrozenAt(LevelChunk chunk, BlockPos pos) {
        FFFrozenChunk duck = (FFFrozenChunk) chunk;
        if (duck.ff$getSilentFrozen().contains(pos)) {
            return true;
        }
        List<SealBox> boxes = frozenBoxes(chunk);
        if (boxes.isEmpty()) {
            return false;
        }
        for (SealBox box : boxes) {
            if (box.isProtectedMember(pos)) {
                return true;
            }
        }
        return false;
    }

    /** Freezes a single block entity ticker on {@code chunk} for silent optimization (CR-3). */
    public static boolean freezeSingleTicker(LevelChunk chunk, BlockPos pos) {
        FFFrozenChunk duck = (FFFrozenChunk) chunk;
        TickingBlockEntity wrapper = duck.ff$tickersInLevel().get(pos);
        if (!(wrapper instanceof FFTickerWrapper rebindable)) {
            return false;
        }
        duck.ff$getSilentFrozen().add(pos.immutable());
        TickingBlockEntity current = rebindable.ff$getTicker();
        if (!(current instanceof FrozenTicker)) {
            rebindable.ff$rebind(new FrozenTicker(current));
        }
        return true;
    }

    /** Restores a single silently frozen ticker on {@code chunk} if not also covered by a manual box (CR-3). */
    public static void thawSingleTicker(LevelChunk chunk, BlockPos pos) {
        FFFrozenChunk duck = (FFFrozenChunk) chunk;
        duck.ff$getSilentFrozen().remove(pos);
        if (isFrozenAt(chunk, pos)) {
            return;
        }
        BlockEntity be = chunk.getBlockEntities().get(pos);
        if (be != null) {
            TickingBlockEntity wrapper = duck.ff$tickersInLevel().get(pos);
            if (wrapper instanceof FFTickerWrapper rebindable && rebindable.ff$getTicker() instanceof FrozenTicker) {
                duck.ff$rebuildTicker(be);
            }
        }
    }

    /** True if {@code pos} currently has a live ticker wrapper in {@code chunk}. */
    public static boolean hasLiveTicker(LevelChunk chunk, BlockPos pos) {
        TickingBlockEntity wrapper = ((FFFrozenChunk) chunk).ff$tickersInLevel().get(pos);
        return wrapper != null && !wrapper.isRemoved();
    }

    /** Same as {@link #isFrozenAt(LevelChunk, BlockPos)} for a level position (never loads chunks). */
    public static boolean isFrozenAt(Level level, BlockPos pos) {
        LevelChunk chunk = IsolationGuard.loadedChunk(level, pos);
        return chunk != null && isFrozenAt(chunk, pos);
    }

    static boolean isPhysicallyFrozen(LevelChunk chunk, BlockPos controllerPos) {
        for (SealBox box : frozenBoxes(chunk)) {
            if (box.controllerPos().equals(controllerPos)) {
                return true;
            }
        }
        return false;
    }

    private static void markFrozen(LevelChunk chunk, SealBox box) {
        List<SealBox> next = new ArrayList<>();
        for (SealBox b : frozenBoxes(chunk)) {
            if (!b.controllerPos().equals(box.controllerPos())) {
                next.add(b);
            }
        }
        next.add(box);
        ((FFFrozenChunk) chunk).ff$setFrozenBoxes(List.copyOf(next));
    }

    private static void markThawed(LevelChunk chunk, BlockPos controllerPos) {
        List<SealBox> next = new ArrayList<>();
        for (SealBox b : frozenBoxes(chunk)) {
            if (!b.controllerPos().equals(controllerPos)) {
                next.add(b);
            }
        }
        ((FFFrozenChunk) chunk).ff$setFrozenBoxes(List.copyOf(next));
    }

    // ------------------------------------------------------------------ §2.4.1 tickers

    /**
     * Marks {@code box} frozen in its chunk and rebinds every protected member ticker to a {@link FrozenTicker}.
     * Idempotent. Returns the number of block entities whose ticker is now frozen.
     */
    static int freezeTickers(LevelChunk chunk, SealBox box) {
        markFrozen(chunk, box);
        FFFrozenChunk duck = (FFFrozenChunk) chunk;
        int frozen = 0;
        for (BlockPos pos : List.copyOf(chunk.getBlockEntities().keySet())) {
            if (!box.isProtectedMember(pos)) {
                continue;
            }
            TickingBlockEntity wrapper = duck.ff$tickersInLevel().get(pos);
            if (wrapper instanceof FFTickerWrapper rebindable) {
                TickingBlockEntity current = rebindable.ff$getTicker();
                if (!(current instanceof FrozenTicker)) {
                    rebindable.ff$rebind(new FrozenTicker(current));
                }
                frozen++;
            }
        }
        return frozen;
    }

    /**
     * Removes {@code controllerPos} from the chunk's frozen set, then rebuilds every frozen member ticker through
     * vanilla's {@code updateBlockEntityTicker} (PLAN §2.4.5 step 1).
     */
    static void thawTickers(LevelChunk chunk, SealBox box) {
        markThawed(chunk, box.controllerPos());
        FFFrozenChunk duck = (FFFrozenChunk) chunk;
        List<BlockEntity> toRebuild = new ArrayList<>();
        for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
            BlockPos pos = be.getBlockPos();
            if (!box.contains(pos)) {
                continue;
            }
            TickingBlockEntity wrapper = duck.ff$tickersInLevel().get(pos);
            if (wrapper instanceof FFTickerWrapper rebindable && rebindable.ff$getTicker() instanceof FrozenTicker) {
                toRebuild.add(be);
            }
        }
        for (BlockEntity be : toRebuild) {
            if (!isFrozenAt(chunk, be.getBlockPos())) {
                duck.ff$rebuildTicker(be);
            }
        }
    }

    /** White-box probe for {@code SealQuery#isTickerReplaced}. */
    static boolean isTickerReplaced(Level level, BlockPos pos) {
        LevelChunk chunk = IsolationGuard.loadedChunk(level, pos);
        if (chunk == null) {
            return false;
        }
        TickingBlockEntity wrapper = ((FFFrozenChunk) chunk).ff$tickersInLevel().get(pos);
        return wrapper instanceof FFTickerWrapper rebindable && rebindable.ff$getTicker() instanceof FrozenTicker;
    }

    // ------------------------------------------------------------------ §2.4.2 scheduled ticks (server)

    /** Extracts the pending block and fluid ticks of protected members from the chunk tick containers. */
    static List<SavedScheduledTick> extractScheduledTicks(ServerLevel level, LevelChunk chunk, SealBox box) {
        long now = level.getGameTime();
        List<SavedScheduledTick> saved = new ArrayList<>();
        if (chunk.getBlockTicks() instanceof LevelChunkTicks<Block> blockTicks) {
            List<ScheduledTick<Block>> pending = blockTicks.getAll().filter(t -> box.isProtectedMember(t.pos())).toList();
            for (ScheduledTick<Block> t : pending) {
                saved.add(new SavedScheduledTick(t.pos(), BuiltInRegistries.BLOCK.getKey(t.type()), false,
                        remaining(t.triggerTick(), now), t.priority().getValue()));
            }
            if (!pending.isEmpty()) {
                blockTicks.removeIf(t -> box.isProtectedMember(t.pos()));
            }
        }
        if (chunk.getFluidTicks() instanceof LevelChunkTicks<Fluid> fluidTicks) {
            List<ScheduledTick<Fluid>> pending = fluidTicks.getAll().filter(t -> box.isProtectedMember(t.pos())).toList();
            for (ScheduledTick<Fluid> t : pending) {
                saved.add(new SavedScheduledTick(t.pos(), BuiltInRegistries.FLUID.getKey(t.type()), true,
                        remaining(t.triggerTick(), now), t.priority().getValue()));
            }
            if (!pending.isEmpty()) {
                fluidTicks.removeIf(t -> box.isProtectedMember(t.pos()));
            }
        }
        return saved;
    }

    private static int remaining(long triggerTick, long now) {
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, triggerTick - now));
    }

    /** Re-schedules saved ticks with their remaining delay (PLAN §2.4.5 step 2). */
    static void restoreScheduledTicks(ServerLevel level, List<SavedScheduledTick> ticks) {
        for (SavedScheduledTick t : ticks) {
            if (!level.isLoaded(t.pos())) {
                continue;
            }
            TickPriority priority = TickPriority.byValue(t.priorityValue());
            if (t.fluid()) {
                Fluid fluid = lookupFluid(t.targetId());
                if (fluid != null) {
                    level.scheduleTick(t.pos(), fluid, t.remainingDelay(), priority);
                }
            } else {
                Block block = lookupBlock(t.targetId());
                if (block != null) {
                    level.scheduleTick(t.pos(), block, t.remainingDelay(), priority);
                }
            }
        }
    }

    private static @Nullable Block lookupBlock(Identifier id) {
        return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : null;
    }

    private static @Nullable Fluid lookupFluid(Identifier id) {
        return BuiltInRegistries.FLUID.containsKey(id) ? BuiltInRegistries.FLUID.getValue(id) : null;
    }
}
