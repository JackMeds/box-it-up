package dev.jackmeds.freezefactory.mixin.client;

import dev.jackmeds.freezefactory.api.ClientSealView;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * PLAN §2.6.1 "shell without core": while a box is SEALED, strictly interior positions are read as air by the section
 * compiler loop, so no block / fluid mesh and no block entity is collected for them. The shell layer, the controller
 * and the ports are untouched. Runs on section builder worker threads; {@link ClientSealView} is lock-free.
 */
@Mixin(value = SectionCompiler.class, remap = false)
public abstract class SectionCompilerMixin {
    @Redirect(
            method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;"
                    + "Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;"
                    + "Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;getBlockState("
                            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            remap = false)
    private BlockState ff$cullInterior(RenderSectionRegion region, BlockPos pos) {
        if (ClientSealView.shouldCullInterior(pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return region.getBlockState(pos);
    }
}
