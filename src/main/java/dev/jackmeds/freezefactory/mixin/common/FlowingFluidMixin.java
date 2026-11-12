package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.server.IsolationGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PLAN §2.3.4: fluid may not flow across the boundary of an isolated box ({@code pos} is the flow target, the source is
 * {@code pos.relative(direction.getOpposite())}). Flow inside one box is unaffected.
 */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
    @Inject(method = "spreadTo(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/material/FluidState;)V",
            at = @At("HEAD"), cancellable = true)
    private void ff$isolateFlow(LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target,
            CallbackInfo ci) {
        if (level instanceof Level realLevel
                && IsolationGuard.crossesBoundary(realLevel, pos, pos.relative(direction.getOpposite()))) {
            ci.cancel();
        }
    }
}
