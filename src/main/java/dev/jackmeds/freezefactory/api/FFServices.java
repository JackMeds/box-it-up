package dev.jackmeds.freezefactory.api;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Static service locator wired by S2 (and by each track's own init during standalone testing).
 * <ul>
 *   <li>{@link #query()} / {@link #throughput()} always return a usable implementation: the attachment-backed
 *       defaults until a track registers its own.</li>
 *   <li>{@link #control()}, {@link #sampling()}, {@link #executorFactory()} are empty until registered; callers must
 *       handle absence (e.g. the controller reports "service unavailable").</li>
 * </ul>
 * Registration is expected during mod construction / common setup; fields are volatile for safe publication.
 */
public final class FFServices {
    /**
     * Default query: derives isolation / freeze purely from the attachment state. {@code isTickerReplaced} is
     * false because no ticker can have been rebound before Track A's {@link SealControl} is registered.
     */
    public static final SealQuery DEFAULT_QUERY = new SealQuery() {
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
            return false;
        }

        @Override
        public Optional<SealBox> boxAt(Level level, BlockPos pos) {
            return SealDataAccess.boxAt(level, pos);
        }

        @Override
        public Optional<SealBox> boxByController(Level level, BlockPos controllerPos) {
            return SealDataAccess.boxByController(level, controllerPos);
        }
    };

    /** Default Jade source: the box containing the position, straight from the attachment. */
    public static final ThroughputView DEFAULT_THROUGHPUT = SealDataAccess::boxAt;

    private static volatile SealQuery query = DEFAULT_QUERY;
    private static volatile ThroughputView throughput = DEFAULT_THROUGHPUT;
    private static volatile SealControl control;
    private static volatile SamplingService sampling;
    private static volatile BlackBoxExecutor.Factory executorFactory;

    private FFServices() {
    }

    public static SealQuery query() {
        return query;
    }

    public static ThroughputView throughput() {
        return throughput;
    }

    public static Optional<SealControl> control() {
        return Optional.ofNullable(control);
    }

    public static Optional<SamplingService> sampling() {
        return Optional.ofNullable(sampling);
    }

    public static Optional<BlackBoxExecutor.Factory> executorFactory() {
        return Optional.ofNullable(executorFactory);
    }

    public static void registerQuery(SealQuery impl) {
        query = Objects.requireNonNull(impl, "query");
    }

    public static void registerThroughputView(ThroughputView impl) {
        throughput = Objects.requireNonNull(impl, "throughput");
    }

    public static void registerControl(SealControl impl) {
        control = Objects.requireNonNull(impl, "control");
    }

    public static void registerSampling(SamplingService impl) {
        sampling = Objects.requireNonNull(impl, "sampling");
    }

    public static void registerExecutorFactory(BlackBoxExecutor.Factory impl) {
        executorFactory = Objects.requireNonNull(impl, "executorFactory");
    }

    /** Restores the initial state (defaults for query/throughput, nothing else registered). For tests. */
    public static void resetToDefaults() {
        query = DEFAULT_QUERY;
        throughput = DEFAULT_THROUGHPUT;
        control = null;
        sampling = null;
        executorFactory = null;
    }
}
