package dev.jackmeds.freezefactory.server;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

/**
 * The no-op ticker a frozen block entity's {@code RebindableTickingBlockEntityWrapper} is rebound to (PLAN §2.4.1).
 * <p>
 * {@link #tick()} does nothing, so the steady-state per-tick cost of a frozen BE is one virtual call with no attachment
 * lookups. Unlike vanilla's {@code NULL_TICKER} it does <b>not</b> report itself removed (that would make
 * {@code Level#tickBlockEntities} drop the wrapper for good); removal is delegated to the original ticker so a BE
 * destroyed while frozen is still cleaned up normally.
 */
public final class FrozenTicker implements TickingBlockEntity {
    private final TickingBlockEntity original;

    public FrozenTicker(TickingBlockEntity original) {
        this.original = original;
    }

    public TickingBlockEntity original() {
        return original;
    }

    @Override
    public void tick() {
        // intentional-noop: frozen block entities must not advance (PLAN §2.4.1 cold path).
    }

    @Override
    public boolean isRemoved() {
        return original.isRemoved();
    }

    @Override
    public BlockPos getPos() {
        return original.getPos();
    }

    @Override
    public String getType() {
        return original.getType();
    }

    @Override
    public String toString() {
        return "FreezeFactory frozen " + original;
    }
}
