package dev.jackmeds.freezefactory.api;

/**
 * Every translation key shipped in {@code assets/freezefactory/lang/*.json} (S0 pre-sets all keys; lang files are
 * frozen afterwards). Format arguments are listed per key.
 */
public final class FFLang {
    public static final String MODID = "freezefactory";

    // blocks
    public static final String BLOCK_CONTROLLER = "block.freezefactory.controller";
    public static final String BLOCK_INPUT_PORT = "block.freezefactory.input_port";
    public static final String BLOCK_OUTPUT_PORT = "block.freezefactory.output_port";

    /** + {@link SealState#getSerializedName()}, see {@link SealState#translationKey()}. */
    public static final String STATE_PREFIX = "freezefactory.state.";
    /** + lower-case reason name, see {@link RejectReason#translationKey()}. */
    public static final String REJECT_PREFIX = "freezefactory.reject.";

    // Jade (§2.7) — line 1 status
    /** args: percent (0..100). */
    public static final String JADE_STATUS_PREWARM = "freezefactory.jade.status.prewarm";
    /** args: percent (0..100). */
    public static final String JADE_STATUS_SAMPLING = "freezefactory.jade.status.sampling";
    public static final String JADE_STATUS_SEALED = "freezefactory.jade.status.sealed";
    public static final String JADE_STATUS_INACTIVE = "freezefactory.jade.status.inactive";
    public static final String JADE_STATUS_AUDIT = "freezefactory.jade.status.audit";
    /** args: reason name (e.g. BOUNDARY_LEAK), position component ({@link #POSITION}) or empty. */
    public static final String JADE_STATUS_REJECTED = "freezefactory.jade.status.rejected";
    // line 2 throughput
    /** args: inputs component, outputs component. */
    public static final String JADE_THROUGHPUT = "freezefactory.jade.throughput";
    /** args: amount per minute (formatted), item name. */
    public static final String JADE_THROUGHPUT_ENTRY = "freezefactory.jade.throughput.entry";
    public static final String JADE_THROUGHPUT_SEPARATOR = "freezefactory.jade.throughput.separator";
    public static final String JADE_THROUGHPUT_NONE = "freezefactory.jade.throughput.none";
    // line 3 sleeping
    /** args: count. */
    public static final String JADE_SLEEPING = "freezefactory.jade.sleeping";
    /** Jade plugin config entries (uid {@code freezefactory:seal_info}). */
    public static final String JADE_CONFIG_PLUGIN = "config.jade.plugin_freezefactory";
    public static final String JADE_CONFIG_SEAL_INFO = "config.jade.plugin_freezefactory.seal_info";

    /** args: x, y, z. */
    public static final String POSITION = "freezefactory.position";

    // chat (§2.2 D2)
    public static final String CHAT_AUDIT_PASSED = "freezefactory.chat.audit_passed";
    public static final String CHAT_PREWARM_STARTED = "freezefactory.chat.prewarm_started";
    public static final String CHAT_SAMPLING_STARTED = "freezefactory.chat.sampling_started";
    public static final String CHAT_SEALED = "freezefactory.chat.sealed";
    /** args: reason component ({@link RejectReason#translationKey()}), positions component. */
    public static final String CHAT_REJECTED = "freezefactory.chat.rejected";
    public static final String CHAT_CANCELLED = "freezefactory.chat.cancelled";
    public static final String CHAT_UNSEALED = "freezefactory.chat.unsealed";
    public static final String CHAT_CONTROLLER_REMOVED = "freezefactory.chat.controller_removed";
    public static final String CHAT_SERVICE_UNAVAILABLE = "freezefactory.chat.service_unavailable";
    /** args: state component. */
    public static final String CHAT_STATUS = "freezefactory.chat.status";
    public static final String CHAT_PROTECTED = "freezefactory.chat.protected";

    // commands (§1.1)
    /** args: requested n, generated count. */
    public static final String CMD_BENCH_SUCCESS = "freezefactory.command.bench.success";
    /** args: reason text. */
    public static final String CMD_BENCH_FAILED = "freezefactory.command.bench.failed";
    /** args: count. */
    public static final String CMD_UNSEALALL_SUCCESS = "freezefactory.command.unsealall.success";
    public static final String CMD_UNSEALALL_NONE = "freezefactory.command.unsealall.none";

    // port tooltip / misc
    /** args: inner facing name. */
    public static final String PORT_FACING = "freezefactory.port.facing";

    private FFLang() {
    }
}
