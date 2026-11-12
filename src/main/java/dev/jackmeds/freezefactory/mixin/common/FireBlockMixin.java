package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.server.IsolationGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PLAN §2.3.4 fire spread: protected members of an isolated box neither burn away ({@code checkBurnOut}) nor count as
 * ignitable spread targets ({@code getIgniteOdds} → 0, which is what gates {@code FireBlock#tick} spreading).
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "checkBurnOut(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;)V",
            at = @At("HEAD"), cancellable = true)
    private void ff$protectBurnOut(Level level, BlockPos pos, int chance, RandomSource random, int age, Direction face,
            CallbackInfo ci) {
        if (IsolationGuard.isIsolatedMember(level, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"), cancellable = true)
    private void ff$protectIgnite(LevelReader level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (level instanceof Level realLevel && IsolationGuard.isIsolatedMember(realLevel, pos)) {
            cir.setReturnValue(0);
        }
    }
}
