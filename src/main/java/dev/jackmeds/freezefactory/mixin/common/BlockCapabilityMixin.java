package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.server.IsolationGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PLAN §2.3.1: every block capability lookup ({@code Level#getCapability} and {@code BlockCapabilityCache} both end
 * here) on a protected member of an isolated box returns {@code null} when the accessor
 * {@code pos.relative(side)} is outside the box, or when the side is {@code null}. Lookups between blocks of the same
 * box (and from an in-box member out of its box) follow {@link IsolationGuard#blocksCapability}.
 */
@Mixin(BlockCapability.class)
public abstract class BlockCapabilityMixin {
    @Inject(method = "getCapability(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Ljava/lang/Object;)Ljava/lang/Object;",
            at = @At("HEAD"), cancellable = true)
    private void ff$isolate(Level level, BlockPos pos, @Nullable BlockState state, @Nullable BlockEntity blockEntity,
            @Nullable Object context, CallbackInfoReturnable<Object> cir) {
        if (IsolationGuard.blocksCapability(level, pos, context)) {
            cir.setReturnValue(null);
        }
    }
}
