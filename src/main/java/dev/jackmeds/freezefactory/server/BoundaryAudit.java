package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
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
        // ① outer neighbour exposes an item / fluid / energy capability (or Container BE) on the face toward the box,
        //    and inner has a BE
        if (innerHasBlockEntity
                && !(level.getBlockEntity(outer) instanceof AssemblerBlockEntity)
                && (level.getCapability(Capabilities.Item.BLOCK, outer, towardBox) != null
                || level.getCapability(Capabilities.Fluid.BLOCK, outer, towardBox) != null
                || level.getCapability(Capabilities.Energy.BLOCK, outer, towardBox) != null
                || hasContainerOnFace(level, outer, towardBox))) {
            return true;
        }
        // ② hopper / dropper / dispenser / crafter (vanilla or any modded subclass, e.g. copper hoppers or 0-slot
        //    Hopper/HopperBlockEntity chutes) pointing into the box, incl. a hopper right below pulling up
        Block outerBlock = outerState.getBlock();
        if (outerBlock instanceof HopperBlock || level.getBlockEntity(outer) instanceof Hopper) {
            if (isHopperLeak(outerState, out, towardBox, innerHasBlockEntity)) {
                return true;
            }
        } else if (outerBlock instanceof DispenserBlock && outerState.hasProperty(BlockStateProperties.FACING)) {
            if (outerState.getValue(BlockStateProperties.FACING) == towardBox) {
                return true;
            }
        } else if (outerBlock instanceof CrafterBlock && outerState.hasProperty(BlockStateProperties.ORIENTATION)) {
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

    private static boolean hasContainerOnFace(ServerLevel level, BlockPos outer, Direction towardBox) {
        BlockEntity be = level.getBlockEntity(outer);
        if (be instanceof WorldlyContainer wc) {
            int[] slots = wc.getSlotsForFace(towardBox);
            return slots != null && slots.length > 0;
        }
        if (be instanceof Container c) {
            return c.getContainerSize() > 0;
        }
        return false;
    }

    private static boolean isHopperLeak(BlockState outerState, Direction out, Direction towardBox,
            boolean innerHasBlockEntity) {
        if (out == Direction.DOWN) {
            return true;
        }
        EnumProperty<Direction> facingProp = outerState.hasProperty(BlockStateProperties.FACING_HOPPER)
                ? BlockStateProperties.FACING_HOPPER
                : outerState.hasProperty(BlockStateProperties.FACING) ? BlockStateProperties.FACING : null;
        if (facingProp != null) {
            return outerState.getValue(facingProp) == towardBox;
        }
        return out == Direction.UP || innerHasBlockEntity;
    }

    /** Comparator whose FACING points toward the box: it reads {@code pos.relative(FACING)}. */
    private static boolean isComparatorFacing(BlockState state, Direction towardBox) {
        return state.getBlock() instanceof ComparatorBlock && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == towardBox;
    }
}
