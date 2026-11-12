package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.server.FreezeEngine;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PLAN §2.4.2–3 on the server tick loop.
 * <ul>
 *   <li>§2.4.3 random ticks landing on a protected member of a frozen box are skipped. The chunk's frozen box list is
 *       read once per chunk (a field on the chunk, no attachment access).</li>
 *   <li>§2.4.2 / F-A2 safety net: a scheduled block/fluid tick that becomes due on a frozen member (scheduled after the
 *       freeze extracted the pending ones, e.g. by an outside neighbour update) is skipped and re-registered 1 tick
 *       later.</li>
 * </ul>
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Unique
    private List<SealBox> ff$randomTickFrozen = List.of();

    @Inject(method = "tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V", at = @At("HEAD"))
    private void ff$captureFrozen(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
        this.ff$randomTickFrozen = FreezeEngine.frozenBoxes(chunk);
    }

    @Inject(method = "tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V", at = @At("RETURN"))
    private void ff$releaseFrozen(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
        this.ff$randomTickFrozen = List.of();
    }

    @Unique
    private boolean ff$isRandomTickFrozen(BlockPos pos) {
        List<SealBox> frozen = this.ff$randomTickFrozen;
        if (frozen.isEmpty()) {
            return false;
        }
        for (SealBox box : frozen) {
            if (box.isProtectedMember(pos)) {
                return true;
            }
        }
        return false;
    }

    @Redirect(method = "tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void ff$blockRandomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!ff$isRandomTickFrozen(pos)) {
            state.randomTick(level, pos, random);
        }
    }

    @Redirect(method = "tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private void ff$fluidRandomTick(FluidState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!ff$isRandomTickFrozen(pos)) {
            state.randomTick(level, pos, random);
        }
    }

    @Inject(method = "tickBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;)V",
            at = @At("HEAD"), cancellable = true)
    private void ff$deferFrozenBlockTick(BlockPos pos, Block type, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (FreezeEngine.isFrozenAt(self, pos)) {
            self.scheduleTick(pos, type, 1);
            ci.cancel();
        }
    }

    @Inject(method = "tickFluid(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/Fluid;)V",
            at = @At("HEAD"), cancellable = true)
    private void ff$deferFrozenFluidTick(BlockPos pos, Fluid type, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (FreezeEngine.isFrozenAt(self, pos)) {
            self.scheduleTick(pos, type, 1);
            ci.cancel();
        }
    }
}
