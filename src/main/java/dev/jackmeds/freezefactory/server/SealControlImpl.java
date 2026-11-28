package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.SavedScheduledTick;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/**
 * Track A implementation of {@link SealControl} (PLAN §2.1, §2.3, §2.4).
 */
public final class SealControlImpl implements SealControl {
    public static final SealControlImpl INSTANCE = new SealControlImpl();

    private SealControlImpl() {
    }

    // ------------------------------------------------------------------ §2.1

    @Override
    public ValidationResult validateAndCreateBox(ServerLevel level, BlockPos controllerPos) {
        return BoxValidation.validateAndCreate(level, controllerPos.immutable());
    }

    @Override
    public Optional<RejectDiagnostic> validateBox(Level level, BlockPos controllerPos, BlockPos inputPortPos,
            BlockPos outputPortPos) {
        return BoxValidation.validate(level, controllerPos.immutable(), inputPortPos.immutable(), outputPortPos.immutable());
    }

    @Override
    public Optional<RejectDiagnostic> validateExplicitBox(Level level, SealBox box) {
        return BoxValidation.validateBox(level, box, box.controllerPos(), box.inputPortPos(), box.outputPortPos());
    }

    // ------------------------------------------------------------------ §2.3

    @Override
    public Optional<RejectDiagnostic> auditBoundary(ServerLevel level, SealBox box) {
        return BoundaryAudit.audit(level, box);
    }

    @Override
    public void isolate(ServerLevel level, SealBox box) {
        FFServices.silent().wakeBox(level, box);
        SealState state = box.state().isIsolated() ? box.state() : SealState.PREWARM;
        SealDataAccess.upsert(level, box.withState(state));
        invalidateBoundary(level, box);
    }

    @Override
    public void deisolate(ServerLevel level, BlockPos controllerPos) {
        Optional<SealBox> existing = SealDataAccess.boxByController(level, controllerPos);
        if (existing.isEmpty()) {
            return;
        }
        LevelChunk chunk = chunkOf(level, controllerPos);
        if (existing.get().state().isFrozen() || (chunk != null && FreezeEngine.isPhysicallyFrozen(chunk, controllerPos))) {
            unfreeze(level, controllerPos);
        }
        SealBox current = SealDataAccess.boxByController(level, controllerPos).orElse(existing.get());
        SealDataAccess.upsert(level, current.withState(SealState.INACTIVE).withSavedTicks(List.of())
                .withSleepingBlockEntityCount(0));
        invalidateBoundary(level, current);
    }

    /** §2.3.3: invalidate capabilities on the surface and the outer ring so pipe caches re-query. */
    static void invalidateBoundary(Level level, SealBox box) {
        for (BlockPos cursor : BlockPos.betweenClosed(box.minX() - 1, box.minY() - 1, box.minZ() - 1,
                box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1)) {
            if (!box.isInterior(cursor)) {
                level.invalidateCapabilities(cursor.immutable());
            }
        }
    }

    // ------------------------------------------------------------------ §2.4

    @Override
    public void freeze(Level level, SealBox box) {
        LevelChunk chunk = chunkOf(level, box.controllerPos());
        if (chunk == null) {
            return;
        }
        SealBox base = SealDataAccess.get(chunk).byController(box.controllerPos()).orElse(box);
        if (level.isClientSide()) {
            FreezeEngine.freezeTickers(chunk, base);
            return;
        }
        ServerLevel serverLevel = (ServerLevel) level;
        FFServices.silent().wakeBox(serverLevel, base);
        int sleeping = FreezeEngine.freezeTickers(chunk, base);
        List<SavedScheduledTick> saved = new ArrayList<>(base.savedTicks());
        saved.addAll(FreezeEngine.extractScheduledTicks(serverLevel, chunk, base));
        SealBox sealed = base.withState(SealState.SEALED).withSavedTicks(saved).withSleepingBlockEntityCount(sleeping);
        SealDataAccess.write(chunk, SealDataAccess.get(chunk).upsert(sealed));
    }

    @Override
    public void unfreeze(Level level, BlockPos controllerPos) {
        LevelChunk chunk = chunkOf(level, controllerPos);
        if (chunk == null) {
            return;
        }
        Optional<SealBox> entry = SealDataAccess.get(chunk).byController(controllerPos);
        boolean physicallyFrozen = FreezeEngine.isPhysicallyFrozen(chunk, controllerPos);
        SealBox box = entry.orElse(null);
        if (box == null) {
            box = physicalBox(chunk, controllerPos);
        }
        if (box == null || (!physicallyFrozen && !box.state().isFrozen() && box.savedTicks().isEmpty())) {
            return;
        }
        // §2.4.5 step 1: restore tickers (always, on both sides)
        FreezeEngine.thawTickers(chunk, box);
        if (level.isClientSide()) {
            return;
        }
        ServerLevel serverLevel = (ServerLevel) level;
        // step 2: re-schedule saved ticks with their remaining delay
        FreezeEngine.restoreScheduledTicks(serverLevel, box.savedTicks());
        if (entry.isPresent()) {
            SealState next = box.state().isFrozen() ? SealState.PREWARM : box.state();
            SealDataAccess.write(chunk, SealDataAccess.get(chunk).upsert(
                    box.withState(next).withSavedTicks(List.of()).withSleepingBlockEntityCount(0)));
        }
        // step 3: capability invalidation; step 4: one synchronous neighbour update on the surface
        invalidateBoundary(serverLevel, box);
        for (BlockPos cursor : box.allPositions()) {
            if (box.isOnSurface(cursor)) {
                BlockPos pos = cursor.immutable();
                serverLevel.updateNeighborsAt(pos, serverLevel.getBlockState(pos).getBlock());
            }
        }
    }

    private static @Nullable SealBox physicalBox(LevelChunk chunk, BlockPos controllerPos) {
        for (SealBox b : FreezeEngine.frozenBoxes(chunk)) {
            if (b.controllerPos().equals(controllerPos)) {
                return b;
            }
        }
        return null;
    }

    @Override
    public void reconcileChunk(ServerLevel level, LevelChunk chunk) {
        for (SealBox box : List.copyOf(SealDataAccess.get(chunk).boxes())) {
            if (chunk.getBlockState(box.controllerPos()).is(FFRegistry.CONTROLLER.get())) {
                continue;
            }
            BlockPos controllerPos = box.controllerPos();
            unfreeze(level, controllerPos);
            deisolate(level, controllerPos);
            SealDataAccess.write(chunk, SealDataAccess.get(chunk).remove(controllerPos));
        }
    }

    private static @Nullable LevelChunk chunkOf(Level level, BlockPos pos) {
        LevelChunk chunk = IsolationGuard.loadedChunk(level, pos);
        if (chunk == null && level.isLoaded(pos)) {
            chunk = level.getChunkAt(pos);
        }
        return chunk;
    }
}
