package dev.jackmeds.freezefactory.mixin.client;

import dev.jackmeds.freezefactory.api.ClientSealView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** PLAN §2.6.2 / §2.4.4: client {@code animateTick} (particles, ambient sounds) is skipped for SEALED box members. */
@Mixin(value = ClientLevel.class, remap = false)
public abstract class ClientLevelMixin {
    @Redirect(
            method = "doAnimateTick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/Block;animateTick("
                            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
                            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"),
            remap = false)
    private void ff$skipSealedAnimateTick(Block block, BlockState state, Level level, BlockPos pos,
            RandomSource random) {
        if (!ClientSealView.shouldSuppress(level.dimension(), pos)) {
            block.animateTick(state, level, pos, random);
        }
    }
}
