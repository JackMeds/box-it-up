package dev.jackmeds.freezefactory.mixin.common;

import dev.jackmeds.freezefactory.server.FFTickerWrapper;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * PLAN §2.4.1: exposes vanilla's rebindable ticker wrapper so a frozen BE's ticker can be swapped for the no-op
 * {@code FrozenTicker} (and inspected by {@code SealQuery#isTickerReplaced}).
 */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
public abstract class RebindableTickingBlockEntityWrapperMixin implements FFTickerWrapper {
    @Shadow
    private TickingBlockEntity ticker;

    @Override
    public TickingBlockEntity ff$getTicker() {
        return this.ticker;
    }

    @Override
    public void ff$rebind(TickingBlockEntity ticker) {
        this.ticker = ticker;
    }
}
