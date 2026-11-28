package dev.jackmeds.freezefactory.test;

import com.mojang.logging.LogUtils;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFConfig;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;

/**
 * 26.3 pure-code GameTest registry &amp; track filter ({@code ff.test.filter} / {@code FF_TEST_FILTER}) for all 15
 * FreezeFactory acceptance tests (PLAN §5.2, §5.3).
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class FFGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Identifier EMPTY_STRUCTURE = Identifier.withDefaultNamespace("empty");
    private static final int DEFAULT_PADDING = 12;

    private record TestEntry(
            String name,
            String group,
            String envName,
            int maxTicks,
            int padding,
            Consumer<GameTestHelper> body) {
        TestEntry(String name, String group, String envName, int maxTicks, Consumer<GameTestHelper> body) {
            this(name, group, envName, maxTicks, DEFAULT_PADDING, body);
        }

        Identifier id() {
            return Identifier.fromNamespaceAndPath(FreezeFactory.MODID, name);
        }

        boolean matchesFilter(String filter) {
            return switch (filter) {
                case "server" -> "server".equals(group);
                case "profiling" -> "profiling".equals(group);
                case "e2e" -> "e2e".equals(group);
                case "cr3" -> "cr3".equals(group);
                case "cr4" -> "cr4".equals(group);
                case "cr5" -> "cr5".equals(group);
                case "compat" -> false;
                case "", "all" -> true;
                default -> name.contains(filter);
            };
        }
    }

    private static final List<TestEntry> ENTRIES = List.of(
            // Track A: server_* (7 tests)
            new TestEntry("server_furnace_frozen", "server", "default", 400, ServerGameTests::furnaceFrozen),
            new TestEntry("server_ticker_cold_path", "server", "default", 400, ServerGameTests::tickerColdPath),
            new TestEntry("server_scheduled_ticks_preserved", "server", "default", 400, ServerGameTests::scheduledTicksPreserved),
            new TestEntry("server_isolation_blocks_external", "server", "default", 400, ServerGameTests::isolationBlocksExternal),
            new TestEntry("server_protection", "server", "default", 400, ServerGameTests::protection),
            new TestEntry("server_audit_leak", "server", "default", 400, ServerGameTests::auditLeak),
            new TestEntry("server_box_validation", "server", "default", 400, ServerGameTests::boxValidation),

            // Track B: profiling_* (4 tests)
            new TestEntry("profiling_recipe_positive", "profiling", "default", 3200, ProfilingGameTests::recipePositive),
            new TestEntry("profiling_recipe_negative_prestuffed", "profiling", "default", 3200, ProfilingGameTests::recipeNegativePrestuffed),
            new TestEntry("profiling_executor_atomic", "profiling", "default", 400, ProfilingGameTests::executorAtomic),
            new TestEntry("profiling_ledger_counts", "profiling", "default", 400, ProfilingGameTests::ledgerCounts),

            // Stage 2: e2e_* (4 tests)
            new TestEntry("e2e_full_flow", "e2e", "default", 3400, E2EGameTests::fullFlow),
            new TestEntry("e2e_bypass_rejected", "e2e", "default", 400, E2EGameTests::bypassRejected),
            new TestEntry("e2e_controller_removed", "e2e", "default", 400, E2EGameTests::controllerRemoved),
            new TestEntry("e2e_dangling_reconcile", "e2e", "default", 400, E2EGameTests::danglingReconcile),

            // CR-3: silent auto-takeover, wrench & bugfixes (7 tests; isolated environments for custom FFConfig overrides)
            new TestEntry("cr3_silent_l1_idle_sleep_and_wake", "cr3", "silent", 200, SilentAndPolishGameTests::l1IdleSleepAndWake),
            new TestEntry("cr3_silent_l2_single_furnace_virtualize", "cr3", "silent", 400, SilentAndPolishGameTests::l2SingleFurnaceVirtualize),
            new TestEntry("cr3_silent_l2_cluster_virtualize", "cr3", "silent", 700, SilentAndPolishGameTests::l2ClusterVirtualize),
            new TestEntry("cr3_silent_wake_on_interact_and_exempt", "cr3", "silent", 300, SilentAndPolishGameTests::silentWakeOnInteractAndExempt),
            new TestEntry("cr3_port_rotation_locked_while_sealed", "cr3", "default", 100, SilentAndPolishGameTests::portRotationLockedWhileSealed),
            new TestEntry("cr3_slow_sampling_no_window_inflation", "cr3", "custom_cfg", 200, SilentAndPolishGameTests::slowSamplingNoWindowInflation),
            new TestEntry("cr3_manual_overrides_silent", "cr3", "silent", 200, SilentAndPolishGameTests::manualOverridesSilent),
            new TestEntry("cr4_display_style_cycle_and_biu_command", "cr4", "default", 100, SilentAndPolishGameTests::displayStyleCycleAndBiuCommand),

            // CR-5 Tier 1 (41 tests)
            new TestEntry("cr5_blueprint_capture_basic", "cr5", "default", 200, CR5GameTests::blueprintCaptureBasic),
            new TestEntry("cr5_blueprint_strip_inventories", "cr5", "default", 200, CR5GameTests::blueprintStripInventories),
            new TestEntry("cr5_blueprint_crafting_duplication", "cr5", "default", 100, CR5GameTests::blueprintCraftingDuplication),
            new TestEntry("cr5_blueprint_manual_match_seal_north", "cr5", "default", 200, CR5GameTests::blueprintManualMatchSealNorth),
            new TestEntry("cr5_blueprint_manual_match_rotated_90_180_270", "cr5", "default", 300, CR5GameTests::blueprintManualMatchRotated90180270),
            new TestEntry("cr5_antiexploit_tier1_vanilla_machines", "cr5", "default", 200, CR5GameTests::antiexploitTier1VanillaMachines),
            new TestEntry("cr5_antiexploit_tier2_custom_component_rejected", "cr5", "default", 200, CR5GameTests::antiexploitTier2CustomComponentRejected),
            new TestEntry("cr5_antiexploit_blacklist_tag_rejected", "cr5", "default", 200, CR5GameTests::antiexploitBlacklistTagRejected),
            new TestEntry("cr5_antiexploit_whitelist_override_allows", "cr5", "custom_cfg", 250, CR5GameTests::antiexploitWhitelistOverrideAllows),
            new TestEntry("cr5_antiexploit_tier1_transient_furnace_burn_ignored", "cr5", "default", 250, CR5GameTests::antiexploitTier1TransientFurnaceBurnIgnored),
            new TestEntry("cr5_packaged_pack_lossless", "cr5", "default", 200, CR5GameTests::packagedPackLossless),
            new TestEntry("cr5_packaged_deploy_in_place_sealed", "cr5", "default", 200, CR5GameTests::packagedDeployInPlaceSealed),
            new TestEntry("cr5_packaged_lossless_be_and_port_buffers", "cr5", "default", 200, CR5GameTests::packagedLosslessBeAndPortBuffers),
            new TestEntry("cr5_packaged_rotate_4_ways", "cr5", "default", 250, CR5GameTests::packagedRotate4Ways),
            new TestEntry("cr5_packaged_pack_bypasses_tier2_restriction", "cr5", "default", 200, CR5GameTests::packagedPackBypassesTier2Restriction),
            new TestEntry("cr5_assembler_insert_and_retrieve_blueprint", "cr5", "default", 150, CR5GameTests::assemblerInsertAndRetrieveBlueprint),
            new TestEntry("cr5_assembler_smart_whitelist_pulls_only_bom", "cr5", "default", 150, CR5GameTests::assemblerSmartWhitelistPullsOnlyBom),
            new TestEntry("cr5_assembler_deploy_in_place_mode", "cr5", "default", 250, CR5GameTests::assemblerDeployInPlaceMode),
            new TestEntry("cr5_assembler_wrench_toggle_to_box_output", "cr5", "default", 150, CR5GameTests::assemblerWrenchToggleToBoxOutput),
            new TestEntry("cr5_assembler_box_output_produces_packaged_factory", "cr5", "default", 250, CR5GameTests::assemblerBoxOutputProducesPackagedFactory),
            new TestEntry("cr5_assembler_exempt_from_silent_opt", "cr5", "silent", 250, CR5GameTests::assemblerExemptFromSilentOpt),
            new TestEntry("cr5_datapack_load_exact_block_ids", "cr5", "custom_cfg", 250, CR5GameTests::datapackLoadExactBlockIds),
            new TestEntry("cr5_datapack_tag_and_state_predicate_key", "cr5", "custom_cfg", 250, CR5GameTests::datapackTagAndStatePredicateKey),
            new TestEntry("cr5_datapack_4way_rotation_matching", "cr5", "custom_cfg", 300, CR5GameTests::datapack4WayRotationMatching),
            new TestEntry("cr5_datapack_hot_reload_updates_definitions", "cr5", "custom_cfg", 300, CR5GameTests::datapackHotReloadUpdatesDefinitions),
            new TestEntry("cr5_datapack_allow_unseal_false_blocks_unseal", "cr5", "custom_cfg", 200, CR5GameTests::datapackAllowUnsealFalseBlocksUnseal),
            new TestEntry("cr5_datapack_tier3_overrides_blueprint_tamper", "cr5", "custom_cfg", 250, CR5GameTests::datapackTier3OverridesBlueprintTamper),
            new TestEntry("cr5_multirecipe_switches_on_available_input", "cr5", "default", 250, CR5GameTests::multirecipeSwitchesOnAvailableInput),
            new TestEntry("cr5_multirecipe_priority_and_deterministic_roundrobin", "cr5", "default", 300, CR5GameTests::multirecipePriorityAndDeterministicRoundrobin),
            new TestEntry("cr5_multirecipe_atomic_transaction_conservation", "cr5", "default", 200, CR5GameTests::multirecipeAtomicTransactionConservation),
            new TestEntry("cr5_channel_registry_item_channel_active", "cr5", "default", 100, CR5GameTests::channelRegistryItemChannelActive),
            new TestEntry("cr5_channel_registry_reserved_fluid_energy_schema", "cr5", "default", 150, CR5GameTests::channelRegistryReservedFluidEnergySchema),
            new TestEntry("cr5_command_biu_blueprint_export", "cr5", "default", 150, CR5GameTests::commandBiuBlueprintExport),
            new TestEntry("cr5_command_freezefactory_alias_export", "cr5", "default", 150, CR5GameTests::commandFreezefactoryAliasExport),
            new TestEntry("cr5_exported_json_roundtrips_into_datapack", "cr5", "custom_cfg", 250, CR5GameTests::exportedJsonRoundtripsIntoDatapack),
            new TestEntry("cr5_kubejs_absent_zero_overhead_isolation", "cr5", "default", 100, CR5GameTests::kubejsAbsentZeroOverheadIsolation),
            new TestEntry("cr5_client_tooltip_blueprint_bom_summary", "cr5", "default", 100, CR5GameTests::clientTooltipBlueprintBomSummary),
            new TestEntry("cr5_client_tooltip_packaged_factory_and_assembler", "cr5", "default", 100, CR5GameTests::clientTooltipPackagedFactoryAndAssembler),
            new TestEntry("cr5_server_rotate_preview_payload_updates_item", "cr5", "default", 100, CR5GameTests::serverRotatePreviewPayloadUpdatesItem),
            new TestEntry("cr5_jade_assembler_progress_data", "cr5", "default", 150, CR5GameTests::jadeAssemblerProgressData),
            new TestEntry("cr5_command_and_antiexploit_messages_translatable", "cr5", "default", 150, CR5GameTests::commandAndAntiexploitMessagesTranslatable),

            // CR-5 Tier 2 (45 tests)
            new TestEntry("cr5_bva_blueprint_min_size_1x1x3", "cr5", "default", 200, CR5GameTests::bvaBlueprintMinSize1x1x3),
            new TestEntry("cr5_bva_blueprint_max_size_16x16x16", "cr5", "default", 300, 20, CR5GameTests::bvaBlueprintMaxSize16x16x16),
            new TestEntry("cr5_blueprint_capture_on_non_sealed_rejected", "cr5", "default", 200, CR5GameTests::blueprintCaptureOnNonSealedRejected),
            new TestEntry("cr5_blueprint_imprinted_overwrite_prevented", "cr5", "default", 150, CR5GameTests::blueprintImprintedOverwritePrevented),
            new TestEntry("cr5_blueprint_manual_match_1_block_mismatch_rejected", "cr5", "default", 200, CR5GameTests::blueprintManualMatch1BlockMismatchRejected),
            new TestEntry("cr5_blueprint_manual_match_cross_chunk_or_overlap", "cr5", "default", 200, CR5GameTests::blueprintManualMatchCrossChunkOrOverlap),
            new TestEntry("cr5_antiexploit_empty_vs_stocked_inventory_identical", "cr5", "default", 200, CR5GameTests::antiexploitEmptyVsStockedInventoryIdentical),
            new TestEntry("cr5_antiexploit_nested_container_shulker_or_bundle", "cr5", "default", 200, CR5GameTests::antiexploitNestedContainerShulkerOrBundle),
            new TestEntry("cr5_antiexploit_partial_blacklist_and_multiple_violations", "cr5", "default", 200, CR5GameTests::antiexploitPartialBlacklistAndMultipleViolations),
            new TestEntry("cr5_antiexploit_blacklist_overrides_tier1_vanilla_block", "cr5", "custom_cfg", 250, CR5GameTests::antiexploitBlacklistOverridesTier1VanillaBlock),
            new TestEntry("cr5_antiexploit_whitelist_vs_blacklist_precedence", "cr5", "custom_cfg", 250, CR5GameTests::antiexploitWhitelistVsBlacklistPrecedence),
            new TestEntry("cr5_packaged_pack_non_sealed_rejected", "cr5", "default", 200, CR5GameTests::packagedPackNonSealedRejected),
            new TestEntry("cr5_packaged_deploy_cross_chunk_rejected", "cr5", "default", 150, CR5GameTests::packagedDeployCrossChunkRejected),
            new TestEntry("cr5_packaged_deploy_blocked_by_solid_or_entity", "cr5", "default", 150, CR5GameTests::packagedDeployBlockedBySolidOrEntity),
            new TestEntry("cr5_packaged_deploy_out_of_world_height", "cr5", "default", 150, CR5GameTests::packagedDeployOutOfWorldHeight),
            new TestEntry("cr5_packaged_empty_box_on_empty_minimal_seal", "cr5", "default", 200, CR5GameTests::packagedEmptyBoxOnEmptyMinimalSeal),
            new TestEntry("cr5_packaged_double_pack_prevention", "cr5", "default", 150, CR5GameTests::packagedDoublePackPrevention),
            new TestEntry("cr5_assembler_no_blueprint_rejects_all_items", "cr5", "default", 100, CR5GameTests::assemblerNoBlueprintRejectsAllItems),
            new TestEntry("cr5_assembler_overfill_beyond_bom_rejected", "cr5", "default", 150, CR5GameTests::assemblerOverfillBeyondBomRejected),
            new TestEntry("cr5_assembler_rollback_on_aborted_transaction", "cr5", "default", 100, CR5GameTests::assemblerRollbackOnAbortedTransaction),
            new TestEntry("cr5_assembler_deploy_blocked_or_cross_chunk_waits", "cr5", "default", 200, CR5GameTests::assemblerDeployBlockedOrCrossChunkWaits),
            new TestEntry("cr5_assembler_broken_mid_collection_drops_safely", "cr5", "default", 150, CR5GameTests::assemblerBrokenMidCollectionDropsSafely),
            new TestEntry("cr5_assembler_box_output_slot_full_holds_output", "cr5", "default", 200, CR5GameTests::assemblerBoxOutputSlotFullHoldsOutput),
            new TestEntry("cr5_datapack_malformed_json_isolated", "cr5", "custom_cfg", 200, CR5GameTests::datapackMalformedJsonIsolated),
            new TestEntry("cr5_datapack_key_char_mismatch_or_unbound", "cr5", "custom_cfg", 200, CR5GameTests::datapackKeyCharMismatchOrUnbound),
            new TestEntry("cr5_datapack_empty_tag_key", "cr5", "custom_cfg", 200, CR5GameTests::datapackEmptyTagKey),
            new TestEntry("cr5_datapack_pattern_size_17_rejected", "cr5", "custom_cfg", 200, CR5GameTests::datapackPatternSize17Rejected),
            new TestEntry("cr5_datapack_missing_controller_or_ports_in_pattern", "cr5", "custom_cfg", 200, CR5GameTests::datapackMissingControllerOrPortsInPattern),
            new TestEntry("cr5_multirecipe_empty_inputs_and_output_only_recipe", "cr5", "default", 150, CR5GameTests::multirecipeEmptyInputsAndOutputOnlyRecipe),
            new TestEntry("cr5_multirecipe_multiple_outputs_partial_space_rollback", "cr5", "default", 150, CR5GameTests::multirecipeMultipleOutputsPartialSpaceRollback),
            new TestEntry("cr5_multirecipe_zero_or_empty_table_rejected", "cr5", "default", 100, CR5GameTests::multirecipeZeroOrEmptyTableRejected),
            new TestEntry("cr5_multirecipe_fractional_rate_long_run_accuracy", "cr5", "default", 200, CR5GameTests::multirecipeFractionalRateLongRunAccuracy),
            new TestEntry("cr5_channel_registry_unknown_channel_type_rejected", "cr5", "custom_cfg", 200, CR5GameTests::channelRegistryUnknownChannelTypeRejected),
            new TestEntry("cr5_export_holding_blank_blueprint_or_empty_hand", "cr5", "default", 100, CR5GameTests::exportHoldingBlankBlueprintOrEmptyHand),
            new TestEntry("cr5_export_path_traversal_id_rejected", "cr5", "default", 100, CR5GameTests::exportPathTraversalIdRejected),
            new TestEntry("cr5_export_overwrite_existing_id", "cr5", "default", 150, CR5GameTests::exportOverwriteExistingId),
            new TestEntry("cr5_export_non_op_permission_denied", "cr5", "default", 100, CR5GameTests::exportNonOpPermissionDenied),
            new TestEntry("cr5_export_creates_missing_parent_dirs", "cr5", "default", 100, CR5GameTests::exportCreatesMissingParentDirs),
            new TestEntry("cr5_client_rotate_payload_invalid_delta_clamped", "cr5", "default", 100, CR5GameTests::clientRotatePayloadInvalidDeltaClamped),
            new TestEntry("cr5_client_tooltip_empty_bom_and_long_bom", "cr5", "default", 100, CR5GameTests::clientTooltipEmptyBomAndLongBom),
            new TestEntry("cr5_jade_assembler_empty_and_complete_states", "cr5", "default", 150, CR5GameTests::jadeAssemblerEmptyAndCompleteStates),
            new TestEntry("cr5_client_ghost_cross_chunk_and_blocked_markers", "cr5", "default", 150, CR5GameTests::clientGhostCrossChunkAndBlockedMarkers),
            new TestEntry("cr5_client_sync_reload_updates_client_state", "cr5", "custom_cfg", 200, CR5GameTests::clientSyncReloadUpdatesClientState),
            new TestEntry("cr5_lang_no_unsubstituted_key_strings", "cr5", "default", 100, CR5GameTests::langNoUnsubstitutedKeyStrings),
            new TestEntry("cr5_lang_all_enum_constants_localized", "cr5", "default", 100, CR5GameTests::langAllEnumConstantsLocalized),

            // CR-5 Tier 3 (14 tests)
            new TestEntry("cr5_pair_blueprint_x_display_style", "cr5", "default", 250, CR5GameTests::pairBlueprintXDisplayStyle),
            new TestEntry("cr5_pair_blueprint_x_assembler_deploy_x_antiexploit", "cr5", "default", 300, CR5GameTests::pairBlueprintXAssemblerDeployXAntiexploit),
            new TestEntry("cr5_pair_assembler_box_output_x_packaged_deploy", "cr5", "default", 350, CR5GameTests::pairAssemblerBoxOutputXPackagedDeploy),
            new TestEntry("cr5_pair_antiexploit_tier2_x_packaged_pack_x_redeploy", "cr5", "default", 300, CR5GameTests::pairAntiexploitTier2XPackagedPackXRedeploy),
            new TestEntry("cr5_pair_datapack_x_multirecipe_x_display_style", "cr5", "custom_cfg", 350, CR5GameTests::pairDatapackXMultirecipeXDisplayStyle),
            new TestEntry("cr5_pair_datapack_hot_reload_x_existing_sealed_box", "cr5", "custom_cfg", 300, CR5GameTests::pairDatapackHotReloadXExistingSealedBox),
            new TestEntry("cr5_pair_blueprint_export_x_datapack_x_channel_spi", "cr5", "custom_cfg", 300, CR5GameTests::pairBlueprintExportXDatapackXChannelSpi),
            new TestEntry("cr5_pair_assembler_x_silent_opt_manager", "cr5", "silent", 350, CR5GameTests::pairAssemblerXSilentOptManager),
            new TestEntry("cr5_pair_packaged_factory_x_silent_opt_manager", "cr5", "silent", 500, CR5GameTests::pairPackagedFactoryXSilentOptManager),
            new TestEntry("cr5_pair_assembler_wrench_x_port_rotation_x_controller", "cr5", "default", 200, CR5GameTests::pairAssemblerWrenchXPortRotationXController),
            new TestEntry("cr5_pair_packaged_factory_x_multiblock_allow_unseal_false", "cr5", "custom_cfg", 250, CR5GameTests::pairPackagedFactoryXMultiblockAllowUnsealFalse),
            new TestEntry("cr5_pair_blueprint_duplication_x_export_x_localization", "cr5", "default", 200, CR5GameTests::pairBlueprintDuplicationXExportXLocalization),
            new TestEntry("cr5_pair_jade_x_assembler_x_localization", "cr5", "default", 200, CR5GameTests::pairJadeXAssemblerXLocalization),
            new TestEntry("cr5_pair_kubejs_bridge_x_multirecipe_x_channel_spi", "cr5", "custom_cfg", 250, CR5GameTests::pairKubejsBridgeXMultirecipeXChannelSpi),

            // CR-5 Tier 4 (7 E2E tests)
            new TestEntry("cr5_e2e_factory_cloning_via_blueprint_and_assembler", "cr5", "default", 4800, CR5GameTests::e2eFactoryCloningViaBlueprintAndAssembler),
            new TestEntry("cr5_e2e_cross_chunk_factory_relocation_via_packaged", "cr5", "default", 600, CR5GameTests::e2eCrossChunkFactoryRelocationViaPackaged),
            new TestEntry("cr5_e2e_modpack_datapack_hot_reload_plant", "cr5", "custom_cfg", 500, CR5GameTests::e2eModpackDatapackHotReloadPlant),
            new TestEntry("cr5_e2e_assembler_pipe_fed_mass_boxing_pipeline", "cr5", "default", 500, CR5GameTests::e2eAssemblerPipeFedMassBoxingPipeline),
            new TestEntry("cr5_e2e_tier2_exploit_rejection_and_recovery", "cr5", "default", 400, CR5GameTests::e2eTier2ExploitRejectionAndRecovery),
            new TestEntry("cr5_e2e_export_datapack_reload_manual_seal_loop", "cr5", "custom_cfg", 400, CR5GameTests::e2eExportDatapackReloadManualSealLoop),
            new TestEntry("cr5_e2e_silent_plus_manual_blueprint_coexistence", "cr5", "silent", 600, CR5GameTests::e2eSilentPlusManualBlueprintCoexistence),

            // CR-5 Tier 5 Adversarial Hardening (23 tests)
            new TestEntry("cr5_t5_antiexploit_scoped_transient_keys_rejects_custom_speed_multiplier", "cr5", "default", 200, CR5GameTests::t5AntiexploitScopedTransientKeysRejectsCustomSpeedMultiplier),
            new TestEntry("cr5_t5_antiexploit_tier2_lock_loottable_customdata_rejected", "cr5", "default", 200, CR5GameTests::t5AntiexploitTier2LockLootTableCustomDataRejected),
            new TestEntry("cr5_t5_antiexploit_crafter_disabled_slots_vs_active_smoker_brewing_camp_shelf", "cr5", "default", 250, CR5GameTests::t5AntiexploitCrafterDisabledSlotsVsActiveSmokerBrewingCampShelf),
            new TestEntry("cr5_t5_antiexploit_unbuildable_fluid_and_itemless_block_rejected", "cr5", "default", 200, CR5GameTests::t5AntiexploitUnbuildableFluidAndItemlessBlockRejected),
            new TestEntry("cr5_t5_blueprint_craft_dup_edges_and_preset_hydration", "cr5", "custom_cfg", 200, CR5GameTests::t5BlueprintCraftDupEdgesAndPresetHydration),
            new TestEntry("cr5_t5_blueprint_stack_creative_full_inv_and_state_guards", "cr5", "custom_cfg", 250, CR5GameTests::t5BlueprintStackCreativeFullInvAndStateGuards),
            new TestEntry("cr5_t5_packaged_deploy_boundary_leak_rollback_lossless", "cr5", "default", 250, CR5GameTests::t5PackagedDeployBoundaryLeakRollbackLossless),
            new TestEntry("cr5_t5_packaged_creative_offhand_and_seal_blacklist_deploy", "cr5", "default", 200, CR5GameTests::t5PackagedCreativeOffhandAndSealBlacklistDeploy),
            new TestEntry("cr5_t5_protection_events_rightclick_break_place_and_redstone_unseal_guard", "cr5", "custom_cfg", 250, CR5GameTests::t5ProtectionEventsRightclickBreakPlaceAndRedstoneUnsealGuard),
            new TestEntry("cr5_t5_packaged_deployed_be_nbt_reload_persistence", "cr5", "custom_cfg", 250, CR5GameTests::t5PackagedDeployedBeNbtReloadPersistence),
            new TestEntry("cr5_t5_assembler_nested_tx_and_blueprint_swap_refund", "cr5", "default", 200, CR5GameTests::t5AssemblerNestedTxAndBlueprintSwapRefund),
            new TestEntry("cr5_t5_assembler_4way_rotation_and_hand_insert_extract", "cr5", "default", 300, CR5GameTests::t5Assembler4WayRotationAndHandInsertExtract),
            new TestEntry("cr5_t5_assembler_boundary_leak_rollback_and_full_break_drops", "cr5", "default", 200, CR5GameTests::t5AssemblerBoundaryLeakRollbackAndFullBreakDrops),
            new TestEntry("cr5_t5_assembler_and_controller_nbt_persistence_roundtrip", "cr5", "custom_cfg", 200, CR5GameTests::t5AssemblerAndControllerNbtPersistenceRoundtrip),
            new TestEntry("cr5_t5_tier2_lock_loot_crafter_active_be_and_modded_transient_exploit", "cr5", "default", 250, CR5GameTests::t5Tier2LockLootCrafterActiveBeAndModdedTransientExploit),
            new TestEntry("cr5_t5_datapack_duplicate_id_empty_recipes_and_asymmetric_tag_rotation", "cr5", "custom_cfg", 250, CR5GameTests::t5DatapackDuplicateIdEmptyRecipesAndAsymmetricTagRotation),
            new TestEntry("cr5_t5_multirecipe_time_jump_lcm_overflow_and_stalled_conservation", "cr5", "default", 200, CR5GameTests::t5MultirecipeTimeJumpLcmOverflowAndStalledConservation),
            new TestEntry("cr5_t5_channel_registry_and_extra_channels_preservation", "cr5", "custom_cfg", 200, CR5GameTests::t5ChannelRegistryAndExtraChannelsPreservation),
            new TestEntry("cr5_t5_export_transient_props_id_bounds_and_symbol_overflow", "cr5", "default", 250, CR5GameTests::t5ExportTransientPropsIdBoundsAndSymbolOverflow),
            new TestEntry("cr5_t5_kubejs_builder_validation_json_lifecycle_and_hooks", "cr5", "custom_cfg", 200, CR5GameTests::t5KubejsBuilderValidationJsonLifecycleAndHooks),
            new TestEntry("cr5_t5_network_rotate_offhand_min_int_empty_and_rejection_markers_codec", "cr5", "default", 150, CR5GameTests::t5NetworkRotateOffhandMinIntEmptyAndRejectionMarkersCodec),
            new TestEntry("cr5_t5_preset_blueprint_hydration_tooltip_duplication_and_seal", "cr5", "custom_cfg", 200, CR5GameTests::t5PresetBlueprintHydrationTooltipDuplicationAndSeal),
            new TestEntry("cr5_t5_jade_controller_preset_lock_corrupt_nbt_and_long_missing_bom", "cr5", "custom_cfg", 150, CR5GameTests::t5JadeControllerPresetLockCorruptNbtAndLongMissingBom)
    );

    private FFGameTests() {
    }

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> {
            for (TestEntry entry : ENTRIES) {
                registry.register(entry.id(), wrap(entry));
            }
        });
    }

    @SubscribeEvent
    public static void registerTests(RegisterGameTestsEvent event) {
        String filter = System.getProperty(
                "ff.test.filter",
                System.getenv("FF_TEST_FILTER") != null ? System.getenv("FF_TEST_FILTER") : "all")
                .trim()
                .toLowerCase(Locale.ROOT);

        if ("compat".equals(filter)) {
            LOGGER.info("FFGameTests: filter=compat -> skipping core acceptance test registration");
            return;
        }

        Holder<TestEnvironmentDefinition<?>> defaultEnv = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "default"));
        Holder<TestEnvironmentDefinition<?>> silentEnv = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "silent"));
        Holder<TestEnvironmentDefinition<?>> customCfgEnv = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "custom_cfg"));

        int registered = 0;
        for (TestEntry entry : ENTRIES) {
            if (!entry.matchesFilter(filter)) {
                continue;
            }
            Identifier id = entry.id();
            Holder<TestEnvironmentDefinition<?>> env = switch (entry.envName()) {
                case "silent" -> silentEnv;
                case "custom_cfg" -> customCfgEnv;
                default -> defaultEnv;
            };
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(
                    env,
                    Level.OVERWORLD,
                    EMPTY_STRUCTURE,
                    entry.maxTicks(),
                    0,
                    true,
                    Rotation.NONE,
                    false,
                    1,
                    1,
                    true,
                    entry.padding());
            event.registerTest(id, new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, id),
                    data));
            registered++;
        }
        LOGGER.info("FFGameTests: registered {} test(s) for filter='{}'", registered, filter);
    }

    private static Consumer<GameTestHelper> wrap(TestEntry entry) {
        return helper -> {
            helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
            FFConfig.useTestDefaults();
            helper.testInfo.addListener(new OutcomeLogListener(entry.name()));
            try {
                entry.body().accept(helper);
            } catch (AssertionError err) {
                String msg = err.getMessage() != null ? err.getMessage() : err.toString();
                helper.fail(msg);
            }
        };
    }

    private static final class OutcomeLogListener implements GameTestListener {
        private final String testName;

        OutcomeLogListener(String testName) {
            this.testName = testName;
        }

        @Override
        public void testStructureLoaded(GameTestInfo testInfo) {
            LOGGER.debug("GAMETEST_LOADED {}:{}", FreezeFactory.MODID, testName);
        }

        @Override
        public void testPassed(GameTestInfo testInfo, GameTestRunner runner) {
            LOGGER.info("GAMETEST_PASS {}:{}", FreezeFactory.MODID, testName);
        }

        @Override
        public void testFailed(GameTestInfo testInfo, GameTestRunner runner) {
            GameTestException error = testInfo.getError();
            String raw = error != null && error.getMessage() != null ? error.getMessage() : "unknown failure";
            String singleLine = raw.replace('\r', ' ').replace('\n', ' ').trim();
            if (singleLine.isEmpty()) {
                singleLine = "unknown failure";
            }
            LOGGER.error("GAMETEST_FAIL {}:{}: {}", FreezeFactory.MODID, testName, singleLine);
        }

        @Override
        public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
            copy.addListener(this);
        }
    }
}
