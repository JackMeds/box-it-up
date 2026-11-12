package dev.jackmeds.freezefactory.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Profiling / executor parameters (PLAN §2.5.7), a {@code ModConfig.Type.LOCAL} {@link ModConfigSpec} (26.3 has no COMMON; LOCAL loads on both sides at startup) registered by the mod constructor.
 * Resolution order of every getter: in-memory override → loaded config file → default. Tests switch to the
 * PLAN test values with {@link #useTestDefaults()} without touching config files (§5.3).
 */
public final class FFConfig {
    /** Every configurable key with its PLAN §2.5.7 default and test value. */
    public enum Key {
        PREWARM_TICKS("prewarmTicks", 600, 40),
        WINDOW_TICKS("windowTicks", 1200, 400),
        MIN_COUNT("minCount", 8, 2),
        TOLERANCE("tolerance", 0.10, 0.25),
        MAX_STALL_RATIO("maxStallRatio", 0.02, 0.05),
        MAX_SAMPLING_TICKS("maxSamplingTicks", 12000, 2400),
        POLL_TICKS("pollTicks", 20, 20),
        BACKLOG_POLLS("backlogPolls", 1, 1);

        private final String configName;
        private final Number defaultValue;
        private final Number testValue;

        Key(String configName, Number defaultValue, Number testValue) {
            this.configName = configName;
            this.defaultValue = defaultValue;
            this.testValue = testValue;
        }

        public String configName() {
            return configName;
        }

        public Number defaultValue() {
            return defaultValue;
        }

        public Number testValue() {
            return testValue;
        }
    }

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue PREWARM_TICKS;
    private static final ModConfigSpec.IntValue WINDOW_TICKS;
    private static final ModConfigSpec.IntValue MIN_COUNT;
    private static final ModConfigSpec.DoubleValue TOLERANCE;
    private static final ModConfigSpec.DoubleValue MAX_STALL_RATIO;
    private static final ModConfigSpec.IntValue MAX_SAMPLING_TICKS;
    private static final ModConfigSpec.IntValue POLL_TICKS;
    private static final ModConfigSpec.IntValue BACKLOG_POLLS;

    private static final Map<Key, Number> OVERRIDES = new ConcurrentHashMap<>();

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("FreezeFactory sampling and black box parameters (PLAN 2.5.7)").push("sampling");
        PREWARM_TICKS = b.comment("Ticks of PREWARM before sampling windows start")
                .defineInRange(Key.PREWARM_TICKS.configName(), 600, 1, 1_000_000);
        WINDOW_TICKS = b.comment("Length of one sampling window in ticks")
                .defineInRange(Key.WINDOW_TICKS.configName(), 1200, 1, 1_000_000);
        MIN_COUNT = b.comment("Minimum count of every non-zero resource per window")
                .defineInRange(Key.MIN_COUNT.configName(), 8, 1, 1_000_000);
        TOLERANCE = b.comment("Relative tolerance between two consecutive windows")
                .defineInRange(Key.TOLERANCE.configName(), 0.10, 0.0, 1.0);
        MAX_STALL_RATIO = b.comment("Max fraction of starved+blocked ticks before a window is discarded")
                .defineInRange(Key.MAX_STALL_RATIO.configName(), 0.02, 0.0, 1.0);
        MAX_SAMPLING_TICKS = b.comment("Sampling gives up (STARVED / NOT_STEADY) after this many ticks")
                .defineInRange(Key.MAX_SAMPLING_TICKS.configName(), 12000, 1, 10_000_000);
        b.pop().comment("Black box executor").push("executor");
        POLL_TICKS = b.comment("Executor acts every N ticks")
                .defineInRange(Key.POLL_TICKS.configName(), 20, 1, 72_000);
        BACKLOG_POLLS = b.comment("Max polls worth of backlog one poll may catch up")
                .defineInRange(Key.BACKLOG_POLLS.configName(), 1, 1, 1_000);
        b.pop();
        SPEC = b.build();
    }

    private FFConfig() {
    }

    public static int prewarmTicks() {
        return resolve(Key.PREWARM_TICKS, PREWARM_TICKS).intValue();
    }

    public static int windowTicks() {
        return resolve(Key.WINDOW_TICKS, WINDOW_TICKS).intValue();
    }

    public static int minCount() {
        return resolve(Key.MIN_COUNT, MIN_COUNT).intValue();
    }

    public static double tolerance() {
        return resolve(Key.TOLERANCE, TOLERANCE).doubleValue();
    }

    public static double maxStallRatio() {
        return resolve(Key.MAX_STALL_RATIO, MAX_STALL_RATIO).doubleValue();
    }

    public static int maxSamplingTicks() {
        return resolve(Key.MAX_SAMPLING_TICKS, MAX_SAMPLING_TICKS).intValue();
    }

    public static int pollTicks() {
        return resolve(Key.POLL_TICKS, POLL_TICKS).intValue();
    }

    public static int backlogPolls() {
        return resolve(Key.BACKLOG_POLLS, BACKLOG_POLLS).intValue();
    }

    /** Overrides every key with its PLAN §2.5.7 test value. */
    public static void useTestDefaults() {
        for (Key k : Key.values()) {
            OVERRIDES.put(k, k.testValue());
        }
    }

    /** In-memory override of one key (takes precedence over the config file). */
    public static void setOverride(Key key, Number value) {
        OVERRIDES.put(key, value);
    }

    public static void clearOverride(Key key) {
        OVERRIDES.remove(key);
    }

    public static void clearOverrides() {
        OVERRIDES.clear();
    }

    private static Number resolve(Key key, ModConfigSpec.ConfigValue<? extends Number> value) {
        Number o = OVERRIDES.get(key);
        if (o != null) {
            return o;
        }
        return SPEC.isLoaded() ? value.get() : key.defaultValue();
    }
}
