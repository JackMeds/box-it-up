package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.server.IsolationGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PLAN §2.3.2: a comparator reading a protected member of an isolated box it is not part of (directly, or through one
 * solid block) outputs 0.
 */
@Mixin(ComparatorBlock.class)
public abstract class ComparatorBlockMixin {
    @Inject(method = "getInputSignal(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)I",
            at = @At("RETURN"), cancellable = true)
    private void ff$isolateComparator(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() == 0) {
            return;
        }
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        BlockPos target = pos.relative(facing);
        if (IsolationGuard.crossesBoundary(level, target, pos)) {
            cir.setReturnValue(0);
            return;
        }
        BlockPos through = target.relative(facing);
        if (level.getBlockState(target).isRedstoneConductor(level, target)
                && IsolationGuard.crossesBoundary(level, through, pos)) {
            cir.setReturnValue(0);
        }
    }
}
