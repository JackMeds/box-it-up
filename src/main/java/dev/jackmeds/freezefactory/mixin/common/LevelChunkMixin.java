package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.server.FFFrozenChunk;
import dev.jackmeds.freezefactory.server.FreezeEngine;
import dev.jackmeds.freezefactory.server.FrozenTicker;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PLAN §2.4.1 ticker creation point: every ticker vanilla creates for a protected member of a physically frozen box
 * (BE placement, block state change, chunk reload) is wrapped in a {@link FrozenTicker}. Also carries the per-chunk
 * frozen box list ({@link FFFrozenChunk}), so per-tick checks never read the attachment.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin implements FFFrozenChunk {
    @Shadow
    @Final
    private Map<BlockPos, ? extends TickingBlockEntity> tickersInLevel;

    @Unique
    private @Nullable List<SealBox> ff$frozenBoxes;

    @Unique
    private @Nullable Set<BlockPos> ff$silentFrozen;

    @Inject(method = "createTicker", at = @At("RETURN"), cancellable = true)
    private void ff$freezeAtCreation(BlockEntity blockEntity, BlockEntityTicker<?> ticker,
            CallbackInfoReturnable<TickingBlockEntity> cir) {
        if (FreezeEngine.isFrozenAt((LevelChunk) (Object) this, blockEntity.getBlockPos())) {
            cir.setReturnValue(new FrozenTicker(cir.getReturnValue()));
        }
    }

    @Override
    public @Nullable List<SealBox> ff$getFrozenBoxes() {
        return this.ff$frozenBoxes;
    }

    @Override
    public void ff$setFrozenBoxes(List<SealBox> boxes) {
        this.ff$frozenBoxes = boxes;
    }

    @Override
    public Map<BlockPos, ? extends TickingBlockEntity> ff$tickersInLevel() {
        return this.tickersInLevel;
    }

    @Override
    public void ff$rebuildTicker(BlockEntity blockEntity) {
        ((LevelChunkInvoker) this).ff$invokeUpdateBlockEntityTicker(blockEntity);
    }

    @Override
    public Set<BlockPos> ff$getSilentFrozen() {
        if (this.ff$silentFrozen == null) {
            this.ff$silentFrozen = new HashSet<>();
        }
        return this.ff$silentFrozen;
    }
}
