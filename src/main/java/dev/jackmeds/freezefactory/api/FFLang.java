package dev.jackmeds.freezefactory.api;

/**
 * Every translation key shipped in {@code assets/freezefactory/lang/*.json} (S0 pre-sets all keys; lang files are
 * frozen afterwards). Format arguments are listed per key.
 */
public final class FFLang {
    public static final String MODID = "freezefactory";

    // blocks & items
    public static final String BLOCK_CONTROLLER = "block.freezefactory.controller";
    public static final String BLOCK_INPUT_PORT = "block.freezefactory.input_port";
    public static final String BLOCK_OUTPUT_PORT = "block.freezefactory.output_port";
    public static final String ITEM_SEAL_WRENCH = "item.freezefactory.seal_wrench";

    /** + {@link SealState#getSerializedName()}, see {@link SealState#translationKey()}. */
    public static final String STATE_PREFIX = "freezefactory.state.";
    /** + lower-case reason name, see {@link RejectReason#translationKey()}. */
    public static final String REJECT_PREFIX = "freezefactory.reject.";
    /** + {@link SealDisplayStyle#getSerializedName()}, see {@link SealDisplayStyle#translationKey()}. */
    public static final String STYLE_PREFIX = "freezefactory.style.";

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

    // port tooltip / misc / CR-3 silent & wrench
    /** args: inner facing name. */
    public static final String PORT_FACING = "freezefactory.port.facing";
    public static final String CHAT_PORT_LOCKED = "freezefactory.chat.port_locked";

    public static final String WRENCH_EXEMPT_ON = "freezefactory.wrench.exempt_on";
    public static final String WRENCH_EXEMPT_OFF = "freezefactory.wrench.exempt_off";
    public static final String WRENCH_DIAG_SEALED = "freezefactory.wrench.diag_sealed";
    public static final String WRENCH_DIAG_SILENT_L1 = "freezefactory.wrench.diag_silent_l1";
    /** args: clusterSize. */
    public static final String WRENCH_DIAG_SILENT_L2 = "freezefactory.wrench.diag_silent_l2";
    public static final String WRENCH_DIAG_NATIVE = "freezefactory.wrench.diag_native";
    /** args: display style name component. */
    public static final String WRENCH_STYLE_CHANGED = "freezefactory.wrench.style_changed";

    public static final String JADE_SILENT_L1 = "freezefactory.jade.silent.l1";
    /** args: clusterSize. */
    public static final String JADE_SILENT_L2 = "freezefactory.jade.silent.l2";
    public static final String JADE_SILENT_EXEMPT = "freezefactory.jade.silent.exempt";

    /** args: l1, l2Clusters, l2Blocks, exempt. */
    public static final String CMD_SILENT_STATUS = "freezefactory.command.silent.status";
    /** args: wokenCount. */
    public static final String CMD_SILENT_WAKEALL = "freezefactory.command.silent.wakeall";
    /** args: style component, updated box count. */
    public static final String CMD_STYLE_APPLIED = "freezefactory.command.style.applied";

    public static final String TOOLTIP_CONTROLLER_1 = "tooltip.freezefactory.controller.1";
    public static final String TOOLTIP_CONTROLLER_2 = "tooltip.freezefactory.controller.2";
    public static final String TOOLTIP_INPUT_PORT_1 = "tooltip.freezefactory.input_port.1";
    public static final String TOOLTIP_INPUT_PORT_2 = "tooltip.freezefactory.input_port.2";
    public static final String TOOLTIP_OUTPUT_PORT_1 = "tooltip.freezefactory.output_port.1";
    public static final String TOOLTIP_OUTPUT_PORT_2 = "tooltip.freezefactory.output_port.2";
    public static final String TOOLTIP_WRENCH_1 = "tooltip.freezefactory.seal_wrench.1";
    public static final String TOOLTIP_WRENCH_2 = "tooltip.freezefactory.seal_wrench.2";
    public static final String TOOLTIP_WRENCH_3 = "tooltip.freezefactory.seal_wrench.3";
    public static final String TOOLTIP_WRENCH_4 = "tooltip.freezefactory.seal_wrench.4";

    private FFLang() {
    }
}
