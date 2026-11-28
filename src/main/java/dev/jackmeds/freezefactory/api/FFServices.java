package dev.jackmeds.freezefactory.api;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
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

    /** Default no-op silent query before the silent engine registers. */
    public static final SilentQuery DEFAULT_SILENT = new SilentQuery() {
        @Override
        public Optional<SilentNodeInfo> inspect(Level level, BlockPos pos) {
            return level.isClientSide() ? ClientSilentView.nodeAt(level.dimension(), pos) : Optional.empty();
        }

        @Override
        public boolean isExempt(Level level, BlockPos pos) {
            return level.isClientSide() && ClientSilentView.isExempt(level.dimension(), pos);
        }

        @Override
        public boolean toggleExempt(ServerLevel level, BlockPos pos) {
            return false;
        }

        @Override
        public boolean isSilentFrozen(Level level, BlockPos pos) {
            return false;
        }

        @Override
        public void wakeAt(ServerLevel level, BlockPos pos, boolean withCooldown) {
            // intentional-noop: default no-op before silent engine registration
        }

        @Override
        public void wakeBox(ServerLevel level, SealBox box) {
            // intentional-noop: default no-op before silent engine registration
        }

        @Override
        public int wakeAll(ServerLevel level) {
            return 0;
        }

        @Override
        public SilentStats stats(ServerLevel level) {
            return SilentStats.EMPTY;
        }
    };

    private static volatile SealQuery query = DEFAULT_QUERY;
    private static volatile ThroughputView throughput = DEFAULT_THROUGHPUT;
    private static volatile SilentQuery silent = DEFAULT_SILENT;
    private static volatile SealControl control;
    private static volatile SamplingService sampling;
    private static volatile BlackBoxExecutor.Factory executorFactory;
    private static volatile MultiblockService multiblocks;
    private static volatile MultiRecipeExecutor.Factory multiExecutorFactory;

    private FFServices() {
    }

    public static SealQuery query() {
        return query;
    }

    public static ThroughputView throughput() {
        return throughput;
    }

    public static SilentQuery silent() {
        return silent;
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

    public static Optional<MultiblockService> multiblocks() {
        return Optional.ofNullable(multiblocks);
    }

    public static Optional<MultiRecipeExecutor.Factory> multiExecutorFactory() {
        return Optional.ofNullable(multiExecutorFactory);
    }

    public static void registerQuery(SealQuery impl) {
        query = Objects.requireNonNull(impl, "query");
    }

    public static void registerThroughputView(ThroughputView impl) {
        throughput = Objects.requireNonNull(impl, "throughput");
    }

    public static void registerSilentQuery(SilentQuery impl) {
        silent = Objects.requireNonNull(impl, "silent");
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

    public static void registerMultiblocks(MultiblockService impl) {
        multiblocks = Objects.requireNonNull(impl, "multiblocks");
    }

    public static void registerMultiExecutorFactory(MultiRecipeExecutor.Factory impl) {
        multiExecutorFactory = Objects.requireNonNull(impl, "multiExecutorFactory");
    }

    /** Restores the initial state (defaults for query/throughput, nothing else registered). For tests. */
    public static void resetToDefaults() {
        query = DEFAULT_QUERY;
        throughput = DEFAULT_THROUGHPUT;
        silent = DEFAULT_SILENT;
        control = null;
        sampling = null;
        executorFactory = null;
        multiblocks = null;
        multiExecutorFactory = null;
    }
}
