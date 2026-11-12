package dev.jackmeds.freezefactory.api;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Read-only seal queries, valid on both logical sides (PLAN §2.2 / §2.3 / §2.4). Implemented by Track A; a safe
 * attachment-backed default ({@link FFServices#DEFAULT_QUERY}) is active until Track A registers its own.
 * <p>
 * Positional predicates use {@link SealBox#isProtectedMember} semantics: controller and ports are never isolated
 * or frozen (D3). <b>Not for per-tick hot paths</b> (§2.4.1): they read the chunk attachment.
 */
public interface SealQuery {
    /** {@code pos} is a protected member of a box whose state {@link SealState#isIsolated() is isolated}. */
    boolean isIsolated(Level level, BlockPos pos);

    /** {@code pos} is a protected member of a box whose state {@link SealState#isFrozen() is frozen}. */
    boolean isFrozen(Level level, BlockPos pos);

    /**
     * White-box check for {@code server.ticker_cold_path} (§5.3): the block entity ticker at {@code pos} is
     * currently rebound to the freeze no-op (or short-circuited per F-A1). False when no BE / not frozen.
     */
    boolean isTickerReplaced(Level level, BlockPos pos);

    /** Box whose closed range contains {@code pos} (including controller/ports and the shell). */
    Optional<SealBox> boxAt(Level level, BlockPos pos);

    /** Box keyed by its controller position. */
    Optional<SealBox> boxByController(Level level, BlockPos controllerPos);
}
