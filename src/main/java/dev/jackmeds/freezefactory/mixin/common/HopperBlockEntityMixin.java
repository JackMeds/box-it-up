package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.server.IsolationGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.item.ContainerOrHandler;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PLAN §2.3.2 vanilla {@code Container} path. Every hopper eject ({@code ejectItems}), hopper pull
 * ({@code suckInItems}), dropper and crafter output resolves its target through this private overload with the face
 * of the target being accessed, so the accessor is {@code pos.relative(side)}. A boundary-crossing access to or from
 * an isolated box resolves to {@link ContainerOrHandler#EMPTY}; transfers inside one box are untouched.
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {
    @Inject(method = "getContainerOrHandlerAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;DDDLnet/minecraft/core/Direction;)Lnet/neoforged/neoforge/transfer/item/ContainerOrHandler;",
            at = @At("HEAD"), cancellable = true)
    private static void ff$isolateContainer(Level level, BlockPos pos, BlockState state, double x, double y, double z,
            @Nullable Direction side, CallbackInfoReturnable<ContainerOrHandler> cir) {
        if (side != null && IsolationGuard.crossesBoundary(level, pos, pos.relative(side))) {
            cir.setReturnValue(ContainerOrHandler.EMPTY);
        }
    }
}
