package dev.jackmeds.freezefactory.mixin.common;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Invoker for vanilla's ticker rebuild method, used on unfreeze (PLAN §2.4.1 / §2.4.5 step 1). */
@Mixin(LevelChunk.class)
public interface LevelChunkInvoker {
    @Invoker("updateBlockEntityTicker")
    <T extends BlockEntity> void ff$invokeUpdateBlockEntityTicker(T blockEntity);
}
