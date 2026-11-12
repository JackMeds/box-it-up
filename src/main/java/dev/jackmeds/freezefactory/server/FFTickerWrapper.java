package dev.jackmeds.freezefactory.server;

import net.minecraft.world.level.block.entity.TickingBlockEntity;

/**
 * Duck interface mixed into {@code LevelChunk$RebindableTickingBlockEntityWrapper} (PLAN §2.4.1): exposes the
 * currently bound ticker and the vanilla rebind operation.
 */
public interface FFTickerWrapper {
    TickingBlockEntity ff$getTicker();

    void ff$rebind(TickingBlockEntity ticker);
}
