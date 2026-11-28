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

    // CR-5 blocks & items
    public static final String ITEM_BLUEPRINT = "item.freezefactory.blueprint";
    /** args: display name or size label. */
    public static final String ITEM_BLUEPRINT_IMPRINTED = "item.freezefactory.blueprint.imprinted";
    public static final String ITEM_PACKAGED_FACTORY = "item.freezefactory.packaged_factory";
    public static final String ITEM_PACKAGED_FACTORY_BOXED = "item.freezefactory.packaged_factory.boxed";
    public static final String BLOCK_ASSEMBLER = "block.freezefactory.assembler";

    // CR-5 item tooltips
    public static final String TOOLTIP_BLUEPRINT_BLANK_1 = "tooltip.freezefactory.blueprint.blank.1";
    public static final String TOOLTIP_BLUEPRINT_BLANK_2 = "tooltip.freezefactory.blueprint.blank.2";
    /** args: sizeX, sizeY, sizeZ, recipeSummary. */
    public static final String TOOLTIP_BLUEPRINT_IMPRINTED_1 = "tooltip.freezefactory.blueprint.imprinted.1";
    public static final String TOOLTIP_BLUEPRINT_IMPRINTED_2 = "tooltip.freezefactory.blueprint.imprinted.2";
    /** args: totalBlocks, uniqueMaterialTypes. */
    public static final String TOOLTIP_BLUEPRINT_BOM_COUNT = "tooltip.freezefactory.blueprint.bom_count";
    /** args: blueprintId. */
    public static final String TOOLTIP_BLUEPRINT_PRESET = "tooltip.freezefactory.blueprint.preset";
    public static final String TOOLTIP_PACKAGED_FACTORY_EMPTY_1 = "tooltip.freezefactory.packaged_factory.empty.1";
    public static final String TOOLTIP_PACKAGED_FACTORY_EMPTY_2 = "tooltip.freezefactory.packaged_factory.empty.2";
    /** args: sizeX, sizeY, sizeZ, blockEntityCount. */
    public static final String TOOLTIP_PACKAGED_FACTORY_FILLED_1 = "tooltip.freezefactory.packaged_factory.filled.1";
    public static final String TOOLTIP_PACKAGED_FACTORY_FILLED_2 = "tooltip.freezefactory.packaged_factory.filled.2";
    /** args: rotation component. */
    public static final String TOOLTIP_PACKAGED_FACTORY_ROTATION = "tooltip.freezefactory.packaged_factory.rotation";
    public static final String TOOLTIP_ASSEMBLER_1 = "tooltip.freezefactory.assembler.1";
    public static final String TOOLTIP_ASSEMBLER_2 = "tooltip.freezefactory.assembler.2";

    // CR-5 assembler modes & Jade overlay
    public static final String ASSEMBLER_MODE_DEPLOY = "freezefactory.assembler.mode.deploy";
    public static final String ASSEMBLER_MODE_BOX = "freezefactory.assembler.mode.box";
    public static final String JADE_ASSEMBLER_EMPTY = "freezefactory.jade.assembler.empty";
    /** args: mode component. */
    public static final String JADE_ASSEMBLER_MODE = "freezefactory.jade.assembler.mode";
    /** args: suppliedCount, totalCount, percent. */
    public static final String JADE_ASSEMBLER_PROGRESS = "freezefactory.jade.assembler.progress";
    /** args: missingSummary. */
    public static final String JADE_ASSEMBLER_MISSING = "freezefactory.jade.assembler.missing";
    public static final String JADE_ASSEMBLER_READY = "freezefactory.jade.assembler.ready";

    // CR-5 blueprint / anti-exploit / packaged factory / assembler chat & status
    /** args: sizeX, sizeY, sizeZ. */
    public static final String CHAT_BLUEPRINT_IMPRINTED = "freezefactory.chat.blueprint.imprinted";
    public static final String CHAT_BLUEPRINT_NEED_SEALED = "freezefactory.chat.blueprint.need_sealed";
    /** args: position component. */
    public static final String CHAT_BLUEPRINT_BLACKLISTED = "freezefactory.chat.blueprint.blacklisted";
    /** args: position component. */
    public static final String CHAT_BLUEPRINT_TIER2_REJECTED = "freezefactory.chat.blueprint.tier2_rejected";
    /** args: position component. */
    public static final String CHAT_BLUEPRINT_MATCH_FAILED = "freezefactory.chat.blueprint.match_failed";
    public static final String CHAT_BLUEPRINT_SEALED = "freezefactory.chat.blueprint.sealed";
    public static final String CHAT_BLUEPRINT_ALREADY_IMPRINTED = "freezefactory.chat.blueprint.already_imprinted";
    /** args: multiblock id. */
    public static final String CHAT_MULTIBLOCK_UNKNOWN = "freezefactory.chat.multiblock.unknown";
    /** args: multiblock id. */
    public static final String CHAT_MULTIBLOCK_SEALED = "freezefactory.chat.multiblock.sealed";

    public static final String CHAT_PACKAGED_PACKED = "freezefactory.chat.packaged.packed";
    public static final String CHAT_PACKAGED_NEED_SEALED = "freezefactory.chat.packaged.need_sealed";
    public static final String CHAT_PACKAGED_DEPLOYED = "freezefactory.chat.packaged.deployed";
    /** args: position component. */
    public static final String CHAT_PACKAGED_BLOCKED = "freezefactory.chat.packaged.blocked";
    /** args: position component. */
    public static final String CHAT_PACKAGED_OVERLAP = "freezefactory.chat.packaged.overlap";
    public static final String CHAT_PACKAGED_CROSS_CHUNK = "freezefactory.chat.packaged.cross_chunk";
    /** args: rotation component. */
    public static final String CHAT_PACKAGED_ROTATED = "freezefactory.chat.packaged.rotated";
    public static final String CHAT_UNSEAL_DISALLOWED = "freezefactory.chat.unseal_disallowed";

    public static final String CHAT_ASSEMBLER_INSERTED = "freezefactory.chat.assembler.inserted";
    public static final String CHAT_ASSEMBLER_REMOVED = "freezefactory.chat.assembler.removed";
    public static final String CHAT_ASSEMBLER_HAS_BLUEPRINT = "freezefactory.chat.assembler.has_blueprint";
    /** args: mode component, missingTypeCount, missingTotalCount. */
    public static final String CHAT_ASSEMBLER_STATUS = "freezefactory.chat.assembler.status";
    /** args: mode component. */
    public static final String CHAT_ASSEMBLER_MODE_CHANGED = "freezefactory.chat.assembler.mode_changed";
    public static final String CHAT_ASSEMBLER_BUILT_SEALED = "freezefactory.chat.assembler.built_sealed";
    public static final String CHAT_ASSEMBLER_BUILT_BOXED = "freezefactory.chat.assembler.built_boxed";
    public static final String CHAT_ASSEMBLER_OUTPUT_TAKEN = "freezefactory.chat.assembler.output_taken";
    /** args: position component. */
    public static final String CHAT_ASSEMBLER_BLOCKED = "freezefactory.chat.assembler.blocked";

    // CR-5 commands, rotations & keybinds
    /** args: requested n, generated count, block entities count. */
    public static final String CMD_BENCH_SUCCESS_BES = "freezefactory.command.bench.success_bes";
    /** args: blueprint id, file path. */
    public static final String CMD_EXPORT_SUCCESS = "freezefactory.command.export.success";
    /** args: blueprint id. */
    public static final String CMD_EXPORT_NOT_FOUND = "freezefactory.command.export.not_found";
    /** args: blueprint id, error message. */
    public static final String CMD_EXPORT_FAILED = "freezefactory.command.export.failed";
    /** args: raw export id. */
    public static final String CMD_EXPORT_INVALID_ID = "freezefactory.command.export.invalid_id";

    public static final String ROTATION_NONE = "freezefactory.rotation.none";
    public static final String ROTATION_CW_90 = "freezefactory.rotation.clockwise_90";
    public static final String ROTATION_180 = "freezefactory.rotation.180";
    public static final String ROTATION_CCW_90 = "freezefactory.rotation.counterclockwise_90";

    public static final String KEY_CATEGORY = "key.categories.freezefactory";
    public static final String KEY_CATEGORY_MAIN = "key.category.freezefactory.main";
    public static final String KEY_ROTATE_PREVIEW = "key.freezefactory.rotate_preview";

    // M4 localization parity, tooltips, Jade & rotation feedback
    public static final String UNKNOWN = "freezefactory.unknown";
    /** + {@code Direction#getName()} (north/south/east/west/up/down). */
    public static final String DIRECTION_PREFIX = "freezefactory.direction.";
    /** args: rotation component. */
    public static final String CHAT_PREVIEW_ROTATED = "freezefactory.chat.preview.rotated";
    public static final String TOOLTIP_HOLD_SHIFT = "tooltip.freezefactory.hold_shift";
    /** args: remaining count. */
    public static final String TOOLTIP_MORE_ENTRIES = "tooltip.freezefactory.more_entries";
    /** args: blueprint label. */
    public static final String TOOLTIP_BLUEPRINT_LABEL = "tooltip.freezefactory.blueprint.label";
    /** args: rotation component. */
    public static final String TOOLTIP_BLUEPRINT_ROTATION = "tooltip.freezefactory.blueprint.rotation";
    public static final String TOOLTIP_BLUEPRINT_ROTATE_HINT = "tooltip.freezefactory.blueprint.rotate_hint";
    /** args: count, item name. */
    public static final String TOOLTIP_BLUEPRINT_BOM_ENTRY = "tooltip.freezefactory.blueprint.bom_entry";
    /** args: recipe summary. */
    public static final String TOOLTIP_PACKAGED_FACTORY_RECIPE = "tooltip.freezefactory.packaged_factory.recipe";
    /** args: input buffer stacks, output buffer stacks. */
    public static final String TOOLTIP_PACKAGED_FACTORY_BUFFERS = "tooltip.freezefactory.packaged_factory.buffers";
    public static final String TOOLTIP_ASSEMBLER_3 = "tooltip.freezefactory.assembler.3";
    /** args: blueprint label. */
    public static final String JADE_ASSEMBLER_BLUEPRINT = "freezefactory.jade.assembler.blueprint";
    public static final String JADE_ASSEMBLER_OUTPUT_READY = "freezefactory.jade.assembler.output_ready";
    /** args: preset id. */
    public static final String JADE_PRESET = "freezefactory.jade.preset";
    public static final String JADE_UNSEAL_LOCKED = "freezefactory.jade.unseal_locked";

    private FFLang() {
    }
}
