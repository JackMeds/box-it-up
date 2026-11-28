package dev.jackmeds.freezefactory.api;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Box validation, audit, isolation and freezing mechanisms (PLAN §2.1, §2.3, §2.4). Implemented by Track A,
 * driven by the S2 controller state machine. Registered through {@link FFServices#registerControl}.
 * <p>
 * <b>Attachment ownership:</b> the chunk attachment ({@link SealDataAccess}) is authoritative for box state.
 * The methods below keep it coherent for the transitions they perform (documented per method); every other
 * state change (AUDIT, SAMPLING, REJECTED, progress, recipe, removal) is written by S2 via {@link SealDataAccess}.
 * <p>
 * <b>Rejection positions convention:</b> diagnostics carry block positions <i>inside</i> the box (the offending
 * surface / member block), except {@code PORTS_NOT_FOUND} (candidate ports found, possibly empty) and
 * {@code OVERLAP} (controller positions of the overlapped boxes).
 */
public interface SealControl {
    /**
     * §2.1.1 + §2.1.2–4: searches the controller's chunk column (y ±15) for exactly one unbound input_port and one
     * unbound output_port, then runs {@link #validateBox}. On success returns a box in state
     * {@link SealState#AUDIT}. Does <b>not</b> register the box in the attachment.
     */
    ValidationResult validateAndCreateBox(ServerLevel level, BlockPos controllerPos);

    /**
     * §2.1.2–4 for explicit points, in order: OUT_OF_BOUNDS, CROSS_CHUNK, PORTS_NOT_ON_SURFACE, OVERLAP (against
     * registered boxes other than the one keyed by {@code controllerPos}), ENTITY_PRESENT (non-player entities
     * intersecting {@link SealBox#toWorldAABB()}), BLACKLISTED_BLOCK ({@code freezefactory:seal_blacklist}).
     * Empty = valid. Pure check, no side effects.
     */
    Optional<RejectDiagnostic> validateBox(Level level, BlockPos controllerPos, BlockPos inputPortPos, BlockPos outputPortPos);

    /**
     * Validates an explicit bounding box (such as a matched datapack multiblock or blueprint footprint) without
     * recomputing the envelope from the three control/port points. Pure check, no side effects.
     */
    default Optional<RejectDiagnostic> validateExplicitBox(Level level, SealBox box) {
        return validateBox(level, box.controllerPos(), box.inputPortPos(), box.outputPortPos());
    }

    /**
     * §2.3 one-shot boundary audit. Returns {@code BOUNDARY_LEAK} with up to 8 offending in-box surface positions,
     * or empty when no leak was found. Pure check, no side effects.
     */
    Optional<RejectDiagnostic> auditBoundary(ServerLevel level, SealBox box);

    /**
     * §2.3 isolation on. Upserts {@code box} into the attachment with state {@code box.state()} if that state is
     * already isolated, otherwise {@link SealState#PREWARM}; then invalidates capabilities on the surface and the
     * outer ring (§2.3.3).
     */
    void isolate(ServerLevel level, SealBox box);

    /**
     * §2.3 isolation off. If the box is frozen, performs {@link #unfreeze} first. Sets the entry state to
     * {@link SealState#INACTIVE} (the entry is kept; S2 removes it if desired) and invalidates capabilities on the
     * surface and the outer ring. No-op if no box is keyed by {@code controllerPos}.
     */
    void deisolate(ServerLevel level, BlockPos controllerPos);

    /**
     * §2.4.1–4 freeze; logical-side agnostic. Rebinds every protected member BE ticker to the no-op. On the server it
     * also extracts the box's scheduled block/fluid ticks and upserts the entry with state {@link SealState#SEALED},
     * {@code savedTicks} and {@code sleepingBlockEntityCount}. On the client it only rebinds tickers (state arrives
     * by attachment sync). Idempotent.
     */
    void freeze(Level level, SealBox box);

    /**
     * §2.4.5 unfreeze; logical-side agnostic. Restores tickers; on the server additionally re-schedules the saved
     * ticks, invalidates capabilities, calls {@code updateNeighborsAt} on the surface, and updates the entry:
     * SEALED → {@link SealState#PREWARM} (still isolated, no longer frozen), saved ticks cleared, sleeping count 0.
     * No-op if no box is keyed by {@code controllerPos} or it is not frozen.
     */
    void unfreeze(Level level, BlockPos controllerPos);

    /**
     * §2.4.6 self-heal: for each box registered in {@code chunk} whose controller block is missing, performs
     * {@link #unfreeze} + {@link #deisolate} and removes the entry. Called on chunk load and by
     * {@code e2e.dangling_reconcile}.
     */
    void reconcileChunk(ServerLevel level, LevelChunk chunk);
}
