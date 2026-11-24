package dev.jackmeds.freezefactory.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Profiling, executor, and silent optimization parameters (PLAN §2.5.7 + CR-3).
 * Resolution order of every getter: in-memory override → loaded config file → default.
 * Tests switch to test values via {@link #useTestDefaults()} (which also disables silent mode by default so legacy
 * tests remain deterministic unless explicitly enabled).
 */
public final class FFConfig {
    /** Every configurable key with its default and test value. */
    public enum Key {
        PREWARM_TICKS("prewarmTicks", 240, 40),
        WINDOW_TICKS("windowTicks", 400, 400),
        MIN_COUNT("minCount", 8, 2),
        TOLERANCE("tolerance", 0.10, 0.25),
        MAX_STALL_RATIO("maxStallRatio", 0.02, 0.05),
        MAX_SAMPLING_TICKS("maxSamplingTicks", 12000, 2400),
        POLL_TICKS("pollTicks", 20, 20),
        BACKLOG_POLLS("backlogPolls", 1, 1),
        SILENT_ENABLED("enabled", 1, 0),
        SILENT_SCAN_INTERVAL_TICKS("scanIntervalTicks", 40, 5),
        SILENT_IDLE_THRESHOLD_TICKS("idleThresholdTicks", 100, 20),
        SILENT_ACTIVE_OBSERVE_TICKS("activeObserveTicks", 60, 20),
        SILENT_WINDOW_TICKS("silentWindowTicks", 200, 60),
        SILENT_MIN_COUNT("silentMinCount", 2, 1),
        SILENT_WAKE_COOLDOWN_TICKS("wakeCooldownTicks", 200, 30),
        SILENT_MAX_CLUSTER_SIZE("maxClusterSize", 16, 16),
        SILENT_L1_PROBE_TICKS("l1ProbeTicks", 40, 10);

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

    private static final ModConfigSpec.BooleanValue SILENT_ENABLED;
    private static final ModConfigSpec.IntValue SILENT_SCAN_INTERVAL_TICKS;
    private static final ModConfigSpec.IntValue SILENT_IDLE_THRESHOLD_TICKS;
    private static final ModConfigSpec.IntValue SILENT_ACTIVE_OBSERVE_TICKS;
    private static final ModConfigSpec.IntValue SILENT_WINDOW_TICKS;
    private static final ModConfigSpec.IntValue SILENT_MIN_COUNT;
    private static final ModConfigSpec.IntValue SILENT_WAKE_COOLDOWN_TICKS;
    private static final ModConfigSpec.IntValue SILENT_MAX_CLUSTER_SIZE;
    private static final ModConfigSpec.IntValue SILENT_L1_PROBE_TICKS;
    private static final ModConfigSpec.ConfigValue<String> DEFAULT_DISPLAY_STYLE;

    private static final Map<Key, Number> OVERRIDES = new ConcurrentHashMap<>();
    private static volatile SealDisplayStyle displayStyleOverride;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("FreezeFactory sampling and black box parameters (PLAN 2.5.7)").push("sampling");
        PREWARM_TICKS = b.comment("Ticks of PREWARM before sampling windows start")
                .defineInRange(Key.PREWARM_TICKS.configName(), 240, 1, 1_000_000);
        WINDOW_TICKS = b.comment("Length of one sampling window in ticks")
                .defineInRange(Key.WINDOW_TICKS.configName(), 400, 1, 1_000_000);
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
        b.pop().comment("Silent zero-config auto-takeover engine (CR-3)").push("silent");
        SILENT_ENABLED = b.comment("Automatically optimize idle/steady machines without placing controller/ports")
                .define(Key.SILENT_ENABLED.configName(), true);
        SILENT_SCAN_INTERVAL_TICKS = b.comment("Ticks between background silent scans")
                .defineInRange(Key.SILENT_SCAN_INTERVAL_TICKS.configName(), 40, 1, 1200);
        SILENT_IDLE_THRESHOLD_TICKS = b.comment("Idle/full ticks before L1 ticker sleep activates")
                .defineInRange(Key.SILENT_IDLE_THRESHOLD_TICKS.configName(), 100, 5, 72_000);
        SILENT_ACTIVE_OBSERVE_TICKS = b.comment("Steady active ticks before L2 single-machine virtualization activates")
                .defineInRange(Key.SILENT_ACTIVE_OBSERVE_TICKS.configName(), 60, 5, 72_000);
        SILENT_WINDOW_TICKS = b.comment("Sampling window ticks for L2 silent clusters")
                .defineInRange(Key.SILENT_WINDOW_TICKS.configName(), 200, 20, 72_000);
        SILENT_MIN_COUNT = b.comment("Minimum output count per window for L2 silent clusters")
                .defineInRange(Key.SILENT_MIN_COUNT.configName(), 2, 1, 1_000);
        SILENT_WAKE_COOLDOWN_TICKS = b.comment("Cooldown ticks after player/neighbor wake before re-entering silent mode")
                .defineInRange(Key.SILENT_WAKE_COOLDOWN_TICKS.configName(), 200, 0, 72_000);
        SILENT_MAX_CLUSTER_SIZE = b.comment("Maximum block entities in one L2 silent cluster")
                .defineInRange(Key.SILENT_MAX_CLUSTER_SIZE.configName(), 16, 2, 64);
        SILENT_L1_PROBE_TICKS = b.comment("Ticks between lightweight L1 neighbor probes")
                .defineInRange(Key.SILENT_L1_PROBE_TICKS.configName(), 40, 1, 1200);
        b.pop().comment("Visual seal box display defaults (CR-4)").push("visual");
        DEFAULT_DISPLAY_STYLE = b.comment("Default seal visual mode: monochrome, armored, barrier, glint, frost, minimal")
                .define("defaultDisplayStyle", SealDisplayStyle.MONOCHROME.getSerializedName());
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

    public static boolean silentEnabled() {
        Number o = OVERRIDES.get(Key.SILENT_ENABLED);
        if (o != null) {
            return o.intValue() != 0;
        }
        return SPEC.isLoaded() ? SILENT_ENABLED.get() : true;
    }

    public static int silentScanIntervalTicks() {
        return resolve(Key.SILENT_SCAN_INTERVAL_TICKS, SILENT_SCAN_INTERVAL_TICKS).intValue();
    }

    public static int silentIdleThresholdTicks() {
        return resolve(Key.SILENT_IDLE_THRESHOLD_TICKS, SILENT_IDLE_THRESHOLD_TICKS).intValue();
    }

    public static int silentActiveObserveTicks() {
        return resolve(Key.SILENT_ACTIVE_OBSERVE_TICKS, SILENT_ACTIVE_OBSERVE_TICKS).intValue();
    }

    public static int silentWindowTicks() {
        return resolve(Key.SILENT_WINDOW_TICKS, SILENT_WINDOW_TICKS).intValue();
    }

    public static int silentMinCount() {
        return resolve(Key.SILENT_MIN_COUNT, SILENT_MIN_COUNT).intValue();
    }

    public static int silentWakeCooldownTicks() {
        return resolve(Key.SILENT_WAKE_COOLDOWN_TICKS, SILENT_WAKE_COOLDOWN_TICKS).intValue();
    }

    public static int silentMaxClusterSize() {
        return resolve(Key.SILENT_MAX_CLUSTER_SIZE, SILENT_MAX_CLUSTER_SIZE).intValue();
    }

    public static int silentL1ProbeTicks() {
        return resolve(Key.SILENT_L1_PROBE_TICKS, SILENT_L1_PROBE_TICKS).intValue();
    }

    public static SealDisplayStyle defaultDisplayStyle() {
        SealDisplayStyle ov = displayStyleOverride;
        if (ov != null) {
            return ov;
        }
        return SPEC.isLoaded() ? SealDisplayStyle.byName(DEFAULT_DISPLAY_STYLE.get()) : SealDisplayStyle.MONOCHROME;
    }

    public static void setDisplayStyleOverride(SealDisplayStyle style) {
        displayStyleOverride = style;
    }

    public static void clearDisplayStyleOverride() {
        displayStyleOverride = null;
    }

    /** Overrides every key with its PLAN §2.5.7 / CR-3 test value. */
    public static void useTestDefaults() {
        for (Key k : Key.values()) {
            OVERRIDES.put(k, k.testValue());
        }
        displayStyleOverride = null;
    }

    /** In-memory override of one key (takes precedence over the config file). */
    public static void setOverride(Key key, Number value) {
        OVERRIDES.put(key, value);
    }

    public static void setBooleanOverride(Key key, boolean value) {
        OVERRIDES.put(key, value ? 1 : 0);
    }

    public static void clearOverride(Key key) {
        OVERRIDES.remove(key);
    }

    public static void clearOverrides() {
        OVERRIDES.clear();
        displayStyleOverride = null;
    }

    private static Number resolve(Key key, ModConfigSpec.ConfigValue<? extends Number> value) {
        Number o = OVERRIDES.get(key);
        if (o != null) {
            return o;
        }
        return SPEC.isLoaded() ? value.get() : key.defaultValue();
    }
}
