package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SealBox;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * One-shot boundary audit (PLAN §2.3 "审计"). Every outward face of every surface block (controller and ports
 * excluded) is inspected; offending in-box surface positions are reported as {@code BOUNDARY_LEAK}.
 */
final class BoundaryAudit {
    private BoundaryAudit() {
    }

    static Optional<RejectDiagnostic> audit(ServerLevel level, SealBox box) {
        Set<BlockPos> leaks = new LinkedHashSet<>();
        IsolationGuard.setBypass(true);
        try {
            for (BlockPos cursor : box.allPositions()) {
                if (!box.isOnSurface(cursor) || box.isControlOrPort(cursor)) {
                    continue;
                }
                BlockPos inner = cursor.immutable();
                boolean innerHasBlockEntity = level.getBlockEntity(inner) != null;
                for (Direction out : Direction.values()) {
                    BlockPos outer = inner.relative(out);
                    if (box.contains(outer)) {
                        continue;
                    }
                    if (leaksThrough(level, inner, innerHasBlockEntity, outer, out)) {
                        leaks.add(inner);
                        break;
                    }
                }
            }
        } finally {
            IsolationGuard.setBypass(false);
        }
        return leaks.isEmpty() ? Optional.empty() : Optional.of(RejectDiagnostic.of(RejectReason.BOUNDARY_LEAK, leaks));
    }

    /**
     * @param inner surface block inside the box
     * @param outer neighbour outside the box, {@code inner.relative(out)}
     * @param out   direction from inner to outer
     */
    private static boolean leaksThrough(ServerLevel level, BlockPos inner, boolean innerHasBlockEntity, BlockPos outer,
            Direction out) {
        Direction towardBox = out.getOpposite();
        BlockState outerState = level.getBlockState(outer);
        // ① outer neighbour exposes an item / fluid / energy capability on the face toward the box, inner has a BE
        if (innerHasBlockEntity
                && (level.getCapability(Capabilities.Item.BLOCK, outer, towardBox) != null
                || level.getCapability(Capabilities.Fluid.BLOCK, outer, towardBox) != null
                || level.getCapability(Capabilities.Energy.BLOCK, outer, towardBox) != null)) {
            return true;
        }
        // ② vanilla hopper / dropper / dispenser / crafter pointing into the box (incl. a hopper right below pulling up)
        if (outerState.is(Blocks.HOPPER)) {
            if (outerState.getValue(BlockStateProperties.FACING_HOPPER) == towardBox || out == Direction.DOWN) {
                return true;
            }
        } else if (outerState.is(Blocks.DROPPER) || outerState.is(Blocks.DISPENSER)) {
            if (outerState.getValue(BlockStateProperties.FACING) == towardBox) {
                return true;
            }
        } else if (outerState.is(Blocks.CRAFTER)) {
            if (outerState.getValue(BlockStateProperties.ORIENTATION).front() == towardBox) {
                return true;
            }
        }
        // ③ comparator reading the in-box block, directly or through one solid block
        if (isComparatorFacing(outerState, towardBox)) {
            return true;
        }
        if (outerState.isRedstoneConductor(level, outer)) {
            BlockPos further = outer.relative(out);
            return isComparatorFacing(level.getBlockState(further), towardBox);
        }
        return false;
    }

    /** Comparator whose FACING points toward the box: it reads {@code pos.relative(FACING)}. */
    private static boolean isComparatorFacing(BlockState state, Direction towardBox) {
        return state.is(Blocks.COMPARATOR) && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == towardBox;
    }
}
