package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Box definition and validation (PLAN §2.1).
 */
final class BoxValidation {
    /** §2.1.1 vertical search radius around the controller. */
    static final int PORT_SEARCH_DY = 15;

    private BoxValidation() {
    }

    /**
     * §2.1.1: exactly one unbound input_port and one unbound output_port in the controller's chunk column, y ±15.
     * Then §2.1.2–4 via {@link #validate}. Success yields a box in AUDIT state (not registered).
     */
    static ValidationResult validateAndCreate(ServerLevel level, BlockPos controllerPos) {
        ChunkPos chunkPos = ChunkPos.containing(controllerPos);
        List<BlockPos> inputs = new ArrayList<>();
        List<BlockPos> outputs = new ArrayList<>();
        List<SealBox> registered = SealDataAccess.read(level, controllerPos)
                .map(d -> d.boxes()).orElse(List.of());
        int minY = controllerPos.getY() - PORT_SEARCH_DY;
        int maxY = controllerPos.getY() + PORT_SEARCH_DY;
        for (BlockPos cursor : BlockPos.betweenClosed(chunkPos.getMinBlockX(), minY, chunkPos.getMinBlockZ(),
                chunkPos.getMaxBlockX(), maxY, chunkPos.getMaxBlockZ())) {
            BlockState state = level.getBlockState(cursor);
            boolean input = state.is(FFRegistry.INPUT_PORT.get());
            boolean output = !input && state.is(FFRegistry.OUTPUT_PORT.get());
            if (!input && !output) {
                continue;
            }
            BlockPos pos = cursor.immutable();
            if (isBoundByOther(registered, pos, controllerPos)) {
                continue;
            }
            (input ? inputs : outputs).add(pos);
        }
        if (inputs.size() != 1 || outputs.size() != 1) {
            List<BlockPos> found = new ArrayList<>(inputs);
            found.addAll(outputs);
            return ValidationResult.fail(
                    RejectDiagnostic.of(RejectReason.PORTS_NOT_FOUND, found));
        }
        BlockPos in = inputs.get(0);
        BlockPos out = outputs.get(0);
        Optional<RejectDiagnostic> error = validate(level, controllerPos, in, out);
        if (error.isPresent()) {
            return ValidationResult.fail(error.get());
        }
        return ValidationResult.ok(
                SealBox.fromThreePoints(controllerPos, in, out).withState(SealState.AUDIT));
    }

    private static boolean isBoundByOther(List<SealBox> registered, BlockPos port, BlockPos controllerPos) {
        for (SealBox box : registered) {
            if (!box.controllerPos().equals(controllerPos)
                    && (box.inputPortPos().equals(port) || box.outputPortPos().equals(port))) {
                return true;
            }
        }
        return false;
    }

    /**
     * §2.1.2–4 in contract order: OUT_OF_BOUNDS → CROSS_CHUNK → PORTS_NOT_ON_SURFACE → OVERLAP → ENTITY_PRESENT →
     * BLACKLISTED_BLOCK. Pure check.
     */
    static Optional<RejectDiagnostic> validate(Level level, BlockPos controllerPos, BlockPos inputPortPos,
            BlockPos outputPortPos) {
        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        if (!box.isWithinMaxEdge()) {
            return Optional.of(RejectDiagnostic.of(RejectReason.OUT_OF_BOUNDS, controllerPos, inputPortPos, outputPortPos));
        }
        if (!box.isSingleChunk()) {
            return Optional.of(RejectDiagnostic.of(RejectReason.CROSS_CHUNK, controllerPos, inputPortPos, outputPortPos));
        }
        List<BlockPos> offSurface = new ArrayList<>();
        for (BlockPos p : List.of(controllerPos, inputPortPos, outputPortPos)) {
            if (!box.isOnSurface(p)) {
                offSurface.add(p);
            }
        }
        if (!offSurface.isEmpty()) {
            return Optional.of(RejectDiagnostic.of(RejectReason.PORTS_NOT_ON_SURFACE, offSurface));
        }
        List<SealBox> overlapping = SealDataAccess.read(level, controllerPos)
                .map(d -> d.overlapping(box, controllerPos)).orElse(List.of());
        if (!overlapping.isEmpty()) {
            List<BlockPos> controllers = new ArrayList<>();
            for (SealBox other : overlapping) {
                controllers.add(other.controllerPos());
            }
            return Optional.of(RejectDiagnostic.of(RejectReason.OVERLAP, controllers));
        }
        List<Entity> entities = level.getEntitiesOfClass(Entity.class, box.toWorldAABB(),
                e -> !(e instanceof Player) && !e.isRemoved());
        if (!entities.isEmpty()) {
            Set<BlockPos> at = new LinkedHashSet<>();
            for (Entity e : entities) {
                at.add(e.blockPosition().immutable());
            }
            return Optional.of(RejectDiagnostic.of(RejectReason.ENTITY_PRESENT, at));
        }
        List<BlockPos> blacklisted = new ArrayList<>();
        for (BlockPos cursor : box.allPositions()) {
            if (level.getBlockState(cursor).is(FFRegistry.SEAL_BLACKLIST)) {
                blacklisted.add(cursor.immutable());
                if (blacklisted.size() >= RejectDiagnostic.MAX_POSITIONS) {
                    break;
                }
            }
        }
        if (!blacklisted.isEmpty()) {
            return Optional.of(RejectDiagnostic.of(RejectReason.BLACKLISTED_BLOCK, blacklisted));
        }
        return Optional.empty();
    }
}
