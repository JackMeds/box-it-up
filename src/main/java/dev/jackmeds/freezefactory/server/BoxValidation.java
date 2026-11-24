package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Box definition and validation (PLAN §2.1).
 */
public final class BoxValidation {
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
        SealBox box = computeEnvelope(level, controllerPos, in, out);
        Optional<RejectDiagnostic> error = validateBox(level, box, controllerPos, in, out);
        if (error.isPresent()) {
            return ValidationResult.fail(error.get());
        }
        return ValidationResult.ok(box.withState(SealState.AUDIT));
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
        SealBox box = computeEnvelope(level, controllerPos, inputPortPos, outputPortPos);
        return validateBox(level, box, controllerPos, inputPortPos, outputPortPos);
    }

    static Optional<RejectDiagnostic> validateBox(Level level, SealBox box, BlockPos controllerPos, BlockPos inputPortPos,
            BlockPos outputPortPos) {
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

    public static SealBox computeEnvelope(Level level, BlockPos controllerPos, BlockPos inputPortPos, BlockPos outputPortPos) {
        SealBox baseBox = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        ChunkPos chunkPos = ChunkPos.containing(controllerPos);

        BlockState inState = level.getBlockState(inputPortPos);
        BlockState outState = level.getBlockState(outputPortPos);
        Direction inFacing = inState.hasProperty(PortBlock.FACING) ? inState.getValue(PortBlock.FACING) : null;
        Direction outFacing = outState.hasProperty(PortBlock.FACING) ? outState.getValue(PortBlock.FACING) : null;

        BlockPos inInner = inFacing != null ? inputPortPos.relative(inFacing) : null;
        BlockPos outInner = outFacing != null ? outputPortPos.relative(outFacing) : null;

        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        visited.add(controllerPos);
        visited.add(inputPortPos);
        visited.add(outputPortPos);

        if (inInner != null && isValidMachineBlock(level, inInner, chunkPos)) {
            queue.add(inInner);
            visited.add(inInner);
        }
        if (outInner != null && !visited.contains(outInner) && isValidMachineBlock(level, outInner, chunkPos)) {
            queue.add(outInner);
            visited.add(outInner);
        }

        if (queue.isEmpty()) {
            return baseBox;
        }

        int minX = baseBox.minX(), maxX = baseBox.maxX();
        int minY = baseBox.minY(), maxY = baseBox.maxY();
        int minZ = baseBox.minZ(), maxZ = baseBox.maxZ();

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            int nMinX = Math.min(minX, current.getX()), nMaxX = Math.max(maxX, current.getX());
            int nMinY = Math.min(minY, current.getY()), nMaxY = Math.max(maxY, current.getY());
            int nMinZ = Math.min(minZ, current.getZ()), nMaxZ = Math.max(maxZ, current.getZ());

            if (nMaxX - nMinX + 1 > 16 || nMaxY - nMinY + 1 > 16 || nMaxZ - nMinZ + 1 > 16) {
                continue;
            }

            // Port outer direction bounds & side-attached external logistics: never swallow external chests/feeders
            if (inFacing != null && exceedsOuterDirection(current, inputPortPos, inFacing.getOpposite())) {
                continue;
            }
            if (outFacing != null && exceedsOuterDirection(current, outputPortPos, outFacing.getOpposite())) {
                continue;
            }
            if ((!baseBox.contains(current) && isExternalPortSideFeeder(current, inputPortPos, inInner))
                    || (!baseBox.contains(current) && isExternalPortSideFeeder(current, outputPortPos, outInner))) {
                continue;
            }

            // Ensure controller, input port, output port remain on surface
            if (!isPointOnSurface(controllerPos, nMinX, nMaxX, nMinY, nMaxY, nMinZ, nMaxZ)
                    || !isPointOnSurface(inputPortPos, nMinX, nMaxX, nMinY, nMaxY, nMinZ, nMaxZ)
                    || !isPointOnSurface(outputPortPos, nMinX, nMaxX, nMinY, nMaxY, nMinZ, nMaxZ)) {
                continue;
            }

            minX = nMinX;
            maxX = nMaxX;
            minY = nMinY;
            maxY = nMaxY;
            minZ = nMinZ;
            maxZ = nMaxZ;

            for (Direction d : Direction.values()) {
                BlockPos next = current.relative(d);
                if (!visited.contains(next) && isValidMachineBlock(level, next, chunkPos)) {
                    visited.add(next);
                    queue.add(next);
                }
            }
        }

        return new SealBox(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ),
                controllerPos, inputPortPos, outputPortPos, SealState.INACTIVE, Optional.empty(),
                Optional.empty(), 0, 0, List.of(), FFConfig.defaultDisplayStyle());
    }

    private static boolean isExternalPortSideFeeder(BlockPos candidate, BlockPos portPos, BlockPos portInner) {
        if (portInner != null && candidate.equals(portInner)) {
            return false;
        }
        int dist = Math.abs(candidate.getX() - portPos.getX())
                + Math.abs(candidate.getY() - portPos.getY())
                + Math.abs(candidate.getZ() - portPos.getZ());
        return dist == 1;
    }

    private static boolean isValidMachineBlock(Level level, BlockPos pos, ChunkPos chunkPos) {
        if ((pos.getX() >> 4) != chunkPos.x() || (pos.getZ() >> 4) != chunkPos.z()) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.is(FFRegistry.CONTROLLER.get()) || state.is(FFRegistry.INPUT_PORT.get()) || state.is(FFRegistry.OUTPUT_PORT.get())) {
            return false;
        }
        return level.getBlockEntity(pos) != null || level.getCapability(Capabilities.Item.BLOCK, pos, null) != null;
    }

    private static boolean exceedsOuterDirection(BlockPos pos, BlockPos portPos, Direction outerDir) {
        return switch (outerDir) {
            case EAST -> pos.getX() > portPos.getX();
            case WEST -> pos.getX() < portPos.getX();
            case SOUTH -> pos.getZ() > portPos.getZ();
            case NORTH -> pos.getZ() < portPos.getZ();
            case UP -> pos.getY() > portPos.getY();
            case DOWN -> pos.getY() < portPos.getY();
        };
    }

    private static boolean isPointOnSurface(BlockPos p, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        int x = p.getX(), y = p.getY(), z = p.getZ();
        if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
            return false;
        }
        return x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
    }
}
