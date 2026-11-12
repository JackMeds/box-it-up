package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealQuery;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Track A {@link SealQuery}: attachment-backed predicates (controller and ports are never isolated or frozen, D3)
 * plus the real ticker white-box probe (PLAN §5.3 {@code server.ticker_cold_path}).
 */
public final class SealQueryImpl implements SealQuery {
    public static final SealQueryImpl INSTANCE = new SealQueryImpl();

    private SealQueryImpl() {
    }

    @Override
    public boolean isIsolated(Level level, BlockPos pos) {
        return SealDataAccess.boxAt(level, pos)
                .filter(b -> b.state().isIsolated() && b.isProtectedMember(pos)).isPresent();
    }

    @Override
    public boolean isFrozen(Level level, BlockPos pos) {
        return SealDataAccess.boxAt(level, pos)
                .filter(b -> b.state().isFrozen() && b.isProtectedMember(pos)).isPresent();
    }

    @Override
    public boolean isTickerReplaced(Level level, BlockPos pos) {
        return FreezeEngine.isTickerReplaced(level, pos);
    }

    @Override
    public Optional<SealBox> boxAt(Level level, BlockPos pos) {
        return SealDataAccess.boxAt(level, pos);
    }

    @Override
    public Optional<SealBox> boxByController(Level level, BlockPos controllerPos) {
        return SealDataAccess.boxByController(level, controllerPos);
    }
}
