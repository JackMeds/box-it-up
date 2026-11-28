package dev.jackmeds.freezefactory.test;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Facade registering all 107 CR-5 headless server GameTests (TEST_INFRA.md §4.1–§4.4):
 * 41 Tier 1 + 45 Tier 2 + 14 Tier 3 + 7 Tier 4.
 */
public final class CR5GameTests {
    private CR5GameTests() {
    }

    // ------------------------------------------------------------------ Tier 1 (41)

    public static void blueprintCaptureBasic(GameTestHelper h) {
        CR5Tier1Tests.blueprintCaptureBasic(h);
    }

    public static void blueprintStripInventories(GameTestHelper h) {
        CR5Tier1Tests.blueprintStripInventories(h);
    }

    public static void blueprintCraftingDuplication(GameTestHelper h) {
        CR5Tier1Tests.blueprintCraftingDuplication(h);
    }

    public static void blueprintManualMatchSealNorth(GameTestHelper h) {
        CR5Tier1Tests.blueprintManualMatchSealNorth(h);
    }

    public static void blueprintManualMatchRotated90180270(GameTestHelper h) {
        CR5Tier1Tests.blueprintManualMatchRotated90180270(h);
    }

    public static void antiexploitTier1VanillaMachines(GameTestHelper h) {
        CR5Tier1Tests.antiexploitTier1VanillaMachines(h);
    }

    public static void antiexploitTier2CustomComponentRejected(GameTestHelper h) {
        CR5Tier1Tests.antiexploitTier2CustomComponentRejected(h);
    }

    public static void antiexploitBlacklistTagRejected(GameTestHelper h) {
        CR5Tier1Tests.antiexploitBlacklistTagRejected(h);
    }

    public static void antiexploitWhitelistOverrideAllows(GameTestHelper h) {
        CR5Tier1Tests.antiexploitWhitelistOverrideAllows(h);
    }

    public static void antiexploitTier1TransientFurnaceBurnIgnored(GameTestHelper h) {
        CR5Tier1Tests.antiexploitTier1TransientFurnaceBurnIgnored(h);
    }

    public static void packagedPackLossless(GameTestHelper h) {
        CR5Tier1Tests.packagedPackLossless(h);
    }

    public static void packagedDeployInPlaceSealed(GameTestHelper h) {
        CR5Tier1Tests.packagedDeployInPlaceSealed(h);
    }

    public static void packagedLosslessBeAndPortBuffers(GameTestHelper h) {
        CR5Tier1Tests.packagedLosslessBeAndPortBuffers(h);
    }

    public static void packagedRotate4Ways(GameTestHelper h) {
        CR5Tier1Tests.packagedRotate4Ways(h);
    }

    public static void packagedPackBypassesTier2Restriction(GameTestHelper h) {
        CR5Tier1Tests.packagedPackBypassesTier2Restriction(h);
    }

    public static void assemblerInsertAndRetrieveBlueprint(GameTestHelper h) {
        CR5Tier1Tests.assemblerInsertAndRetrieveBlueprint(h);
    }

    public static void assemblerSmartWhitelistPullsOnlyBom(GameTestHelper h) {
        CR5Tier1Tests.assemblerSmartWhitelistPullsOnlyBom(h);
    }

    public static void assemblerDeployInPlaceMode(GameTestHelper h) {
        CR5Tier1Tests.assemblerDeployInPlaceMode(h);
    }

    public static void assemblerWrenchToggleToBoxOutput(GameTestHelper h) {
        CR5Tier1Tests.assemblerWrenchToggleToBoxOutput(h);
    }

    public static void assemblerBoxOutputProducesPackagedFactory(GameTestHelper h) {
        CR5Tier1Tests.assemblerBoxOutputProducesPackagedFactory(h);
    }

    public static void assemblerExemptFromSilentOpt(GameTestHelper h) {
        CR5Tier1Tests.assemblerExemptFromSilentOpt(h);
    }

    public static void datapackLoadExactBlockIds(GameTestHelper h) {
        CR5Tier1Tests.datapackLoadExactBlockIds(h);
    }

    public static void datapackTagAndStatePredicateKey(GameTestHelper h) {
        CR5Tier1Tests.datapackTagAndStatePredicateKey(h);
    }

    public static void datapack4WayRotationMatching(GameTestHelper h) {
        CR5Tier1Tests.datapack4WayRotationMatching(h);
    }

    public static void datapackHotReloadUpdatesDefinitions(GameTestHelper h) {
        CR5Tier1Tests.datapackHotReloadUpdatesDefinitions(h);
    }

    public static void datapackAllowUnsealFalseBlocksUnseal(GameTestHelper h) {
        CR5Tier1Tests.datapackAllowUnsealFalseBlocksUnseal(h);
    }

    public static void datapackTier3OverridesBlueprintTamper(GameTestHelper h) {
        CR5Tier1Tests.datapackTier3OverridesBlueprintTamper(h);
    }

    public static void multirecipeSwitchesOnAvailableInput(GameTestHelper h) {
        CR5Tier1Tests.multirecipeSwitchesOnAvailableInput(h);
    }

    public static void multirecipePriorityAndDeterministicRoundrobin(GameTestHelper h) {
        CR5Tier1Tests.multirecipePriorityAndDeterministicRoundrobin(h);
    }

    public static void multirecipeAtomicTransactionConservation(GameTestHelper h) {
        CR5Tier1Tests.multirecipeAtomicTransactionConservation(h);
    }

    public static void channelRegistryItemChannelActive(GameTestHelper h) {
        CR5Tier1Tests.channelRegistryItemChannelActive(h);
    }

    public static void channelRegistryReservedFluidEnergySchema(GameTestHelper h) {
        CR5Tier1Tests.channelRegistryReservedFluidEnergySchema(h);
    }

    public static void commandBiuBlueprintExport(GameTestHelper h) {
        CR5Tier1Tests.commandBiuBlueprintExport(h);
    }

    public static void commandFreezefactoryAliasExport(GameTestHelper h) {
        CR5Tier1Tests.commandFreezefactoryAliasExport(h);
    }

    public static void exportedJsonRoundtripsIntoDatapack(GameTestHelper h) {
        CR5Tier1Tests.exportedJsonRoundtripsIntoDatapack(h);
    }

    public static void kubejsAbsentZeroOverheadIsolation(GameTestHelper h) {
        CR5Tier1Tests.kubejsAbsentZeroOverheadIsolation(h);
    }

    public static void clientTooltipBlueprintBomSummary(GameTestHelper h) {
        CR5Tier1Tests.clientTooltipBlueprintBomSummary(h);
    }

    public static void clientTooltipPackagedFactoryAndAssembler(GameTestHelper h) {
        CR5Tier1Tests.clientTooltipPackagedFactoryAndAssembler(h);
    }

    public static void serverRotatePreviewPayloadUpdatesItem(GameTestHelper h) {
        CR5Tier1Tests.serverRotatePreviewPayloadUpdatesItem(h);
    }

    public static void jadeAssemblerProgressData(GameTestHelper h) {
        CR5Tier1Tests.jadeAssemblerProgressData(h);
    }

    public static void commandAndAntiexploitMessagesTranslatable(GameTestHelper h) {
        CR5Tier1Tests.commandAndAntiexploitMessagesTranslatable(h);
    }

    // ------------------------------------------------------------------ Tier 2 (45)

    public static void bvaBlueprintMinSize1x1x3(GameTestHelper h) {
        CR5Tier2Tests.bvaBlueprintMinSize1x1x3(h);
    }

    public static void bvaBlueprintMaxSize16x16x16(GameTestHelper h) {
        CR5Tier2Tests.bvaBlueprintMaxSize16x16x16(h);
    }

    public static void blueprintCaptureOnNonSealedRejected(GameTestHelper h) {
        CR5Tier2Tests.blueprintCaptureOnNonSealedRejected(h);
    }

    public static void blueprintImprintedOverwritePrevented(GameTestHelper h) {
        CR5Tier2Tests.blueprintImprintedOverwritePrevented(h);
    }

    public static void blueprintManualMatch1BlockMismatchRejected(GameTestHelper h) {
        CR5Tier2Tests.blueprintManualMatch1BlockMismatchRejected(h);
    }

    public static void blueprintManualMatchCrossChunkOrOverlap(GameTestHelper h) {
        CR5Tier2Tests.blueprintManualMatchCrossChunkOrOverlap(h);
    }

    public static void antiexploitEmptyVsStockedInventoryIdentical(GameTestHelper h) {
        CR5Tier2Tests.antiexploitEmptyVsStockedInventoryIdentical(h);
    }

    public static void antiexploitNestedContainerShulkerOrBundle(GameTestHelper h) {
        CR5Tier2Tests.antiexploitNestedContainerShulkerOrBundle(h);
    }

    public static void antiexploitPartialBlacklistAndMultipleViolations(GameTestHelper h) {
        CR5Tier2Tests.antiexploitPartialBlacklistAndMultipleViolations(h);
    }

    public static void antiexploitBlacklistOverridesTier1VanillaBlock(GameTestHelper h) {
        CR5Tier2Tests.antiexploitBlacklistOverridesTier1VanillaBlock(h);
    }

    public static void antiexploitWhitelistVsBlacklistPrecedence(GameTestHelper h) {
        CR5Tier2Tests.antiexploitWhitelistVsBlacklistPrecedence(h);
    }

    public static void packagedPackNonSealedRejected(GameTestHelper h) {
        CR5Tier2Tests.packagedPackNonSealedRejected(h);
    }

    public static void packagedDeployCrossChunkRejected(GameTestHelper h) {
        CR5Tier2Tests.packagedDeployCrossChunkRejected(h);
    }

    public static void packagedDeployBlockedBySolidOrEntity(GameTestHelper h) {
        CR5Tier2Tests.packagedDeployBlockedBySolidOrEntity(h);
    }

    public static void packagedDeployOutOfWorldHeight(GameTestHelper h) {
        CR5Tier2Tests.packagedDeployOutOfWorldHeight(h);
    }

    public static void packagedEmptyBoxOnEmptyMinimalSeal(GameTestHelper h) {
        CR5Tier2Tests.packagedEmptyBoxOnEmptyMinimalSeal(h);
    }

    public static void packagedDoublePackPrevention(GameTestHelper h) {
        CR5Tier2Tests.packagedDoublePackPrevention(h);
    }

    public static void assemblerNoBlueprintRejectsAllItems(GameTestHelper h) {
        CR5Tier2Tests.assemblerNoBlueprintRejectsAllItems(h);
    }

    public static void assemblerOverfillBeyondBomRejected(GameTestHelper h) {
        CR5Tier2Tests.assemblerOverfillBeyondBomRejected(h);
    }

    public static void assemblerRollbackOnAbortedTransaction(GameTestHelper h) {
        CR5Tier2Tests.assemblerRollbackOnAbortedTransaction(h);
    }

    public static void assemblerDeployBlockedOrCrossChunkWaits(GameTestHelper h) {
        CR5Tier2Tests.assemblerDeployBlockedOrCrossChunkWaits(h);
    }

    public static void assemblerBrokenMidCollectionDropsSafely(GameTestHelper h) {
        CR5Tier2Tests.assemblerBrokenMidCollectionDropsSafely(h);
    }

    public static void assemblerBoxOutputSlotFullHoldsOutput(GameTestHelper h) {
        CR5Tier2Tests.assemblerBoxOutputSlotFullHoldsOutput(h);
    }

    public static void datapackMalformedJsonIsolated(GameTestHelper h) {
        CR5Tier2Tests.datapackMalformedJsonIsolated(h);
    }

    public static void datapackKeyCharMismatchOrUnbound(GameTestHelper h) {
        CR5Tier2Tests.datapackKeyCharMismatchOrUnbound(h);
    }

    public static void datapackEmptyTagKey(GameTestHelper h) {
        CR5Tier2Tests.datapackEmptyTagKey(h);
    }

    public static void datapackPatternSize17Rejected(GameTestHelper h) {
        CR5Tier2Tests.datapackPatternSize17Rejected(h);
    }

    public static void datapackMissingControllerOrPortsInPattern(GameTestHelper h) {
        CR5Tier2Tests.datapackMissingControllerOrPortsInPattern(h);
    }

    public static void multirecipeEmptyInputsAndOutputOnlyRecipe(GameTestHelper h) {
        CR5Tier2Tests.multirecipeEmptyInputsAndOutputOnlyRecipe(h);
    }

    public static void multirecipeMultipleOutputsPartialSpaceRollback(GameTestHelper h) {
        CR5Tier2Tests.multirecipeMultipleOutputsPartialSpaceRollback(h);
    }

    public static void multirecipeZeroOrEmptyTableRejected(GameTestHelper h) {
        CR5Tier2Tests.multirecipeZeroOrEmptyTableRejected(h);
    }

    public static void multirecipeFractionalRateLongRunAccuracy(GameTestHelper h) {
        CR5Tier2Tests.multirecipeFractionalRateLongRunAccuracy(h);
    }

    public static void channelRegistryUnknownChannelTypeRejected(GameTestHelper h) {
        CR5Tier2Tests.channelRegistryUnknownChannelTypeRejected(h);
    }

    public static void exportHoldingBlankBlueprintOrEmptyHand(GameTestHelper h) {
        CR5Tier2Tests.exportHoldingBlankBlueprintOrEmptyHand(h);
    }

    public static void exportPathTraversalIdRejected(GameTestHelper h) {
        CR5Tier2Tests.exportPathTraversalIdRejected(h);
    }

    public static void exportOverwriteExistingId(GameTestHelper h) {
        CR5Tier2Tests.exportOverwriteExistingId(h);
    }

    public static void exportNonOpPermissionDenied(GameTestHelper h) {
        CR5Tier2Tests.exportNonOpPermissionDenied(h);
    }

    public static void exportCreatesMissingParentDirs(GameTestHelper h) {
        CR5Tier2Tests.exportCreatesMissingParentDirs(h);
    }

    public static void clientRotatePayloadInvalidDeltaClamped(GameTestHelper h) {
        CR5Tier2Tests.clientRotatePayloadInvalidDeltaClamped(h);
    }

    public static void clientTooltipEmptyBomAndLongBom(GameTestHelper h) {
        CR5Tier2Tests.clientTooltipEmptyBomAndLongBom(h);
    }

    public static void jadeAssemblerEmptyAndCompleteStates(GameTestHelper h) {
        CR5Tier2Tests.jadeAssemblerEmptyAndCompleteStates(h);
    }

    public static void clientGhostCrossChunkAndBlockedMarkers(GameTestHelper h) {
        CR5Tier2Tests.clientGhostCrossChunkAndBlockedMarkers(h);
    }

    public static void clientSyncReloadUpdatesClientState(GameTestHelper h) {
        CR5Tier2Tests.clientSyncReloadUpdatesClientState(h);
    }

    public static void langNoUnsubstitutedKeyStrings(GameTestHelper h) {
        CR5Tier2Tests.langNoUnsubstitutedKeyStrings(h);
    }

    public static void langAllEnumConstantsLocalized(GameTestHelper h) {
        CR5Tier2Tests.langAllEnumConstantsLocalized(h);
    }

    // ------------------------------------------------------------------ Tier 3 (14)

    public static void pairBlueprintXDisplayStyle(GameTestHelper h) {
        CR5Tier3And4Tests.pairBlueprintXDisplayStyle(h);
    }

    public static void pairBlueprintXAssemblerDeployXAntiexploit(GameTestHelper h) {
        CR5Tier3And4Tests.pairBlueprintXAssemblerDeployXAntiexploit(h);
    }

    public static void pairAssemblerBoxOutputXPackagedDeploy(GameTestHelper h) {
        CR5Tier3And4Tests.pairAssemblerBoxOutputXPackagedDeploy(h);
    }

    public static void pairAntiexploitTier2XPackagedPackXRedeploy(GameTestHelper h) {
        CR5Tier3And4Tests.pairAntiexploitTier2XPackagedPackXRedeploy(h);
    }

    public static void pairDatapackXMultirecipeXDisplayStyle(GameTestHelper h) {
        CR5Tier3And4Tests.pairDatapackXMultirecipeXDisplayStyle(h);
    }

    public static void pairDatapackHotReloadXExistingSealedBox(GameTestHelper h) {
        CR5Tier3And4Tests.pairDatapackHotReloadXExistingSealedBox(h);
    }

    public static void pairBlueprintExportXDatapackXChannelSpi(GameTestHelper h) {
        CR5Tier3And4Tests.pairBlueprintExportXDatapackXChannelSpi(h);
    }

    public static void pairAssemblerXSilentOptManager(GameTestHelper h) {
        CR5Tier3And4Tests.pairAssemblerXSilentOptManager(h);
    }

    public static void pairPackagedFactoryXSilentOptManager(GameTestHelper h) {
        CR5Tier3And4Tests.pairPackagedFactoryXSilentOptManager(h);
    }

    public static void pairAssemblerWrenchXPortRotationXController(GameTestHelper h) {
        CR5Tier3And4Tests.pairAssemblerWrenchXPortRotationXController(h);
    }

    public static void pairPackagedFactoryXMultiblockAllowUnsealFalse(GameTestHelper h) {
        CR5Tier3And4Tests.pairPackagedFactoryXMultiblockAllowUnsealFalse(h);
    }

    public static void pairBlueprintDuplicationXExportXLocalization(GameTestHelper h) {
        CR5Tier3And4Tests.pairBlueprintDuplicationXExportXLocalization(h);
    }

    public static void pairJadeXAssemblerXLocalization(GameTestHelper h) {
        CR5Tier3And4Tests.pairJadeXAssemblerXLocalization(h);
    }

    public static void pairKubejsBridgeXMultirecipeXChannelSpi(GameTestHelper h) {
        CR5Tier3And4Tests.pairKubejsBridgeXMultirecipeXChannelSpi(h);
    }

    // ------------------------------------------------------------------ Tier 4 (7)

    public static void e2eFactoryCloningViaBlueprintAndAssembler(GameTestHelper h) {
        CR5Tier3And4Tests.e2eFactoryCloningViaBlueprintAndAssembler(h);
    }

    public static void e2eCrossChunkFactoryRelocationViaPackaged(GameTestHelper h) {
        CR5Tier3And4Tests.e2eCrossChunkFactoryRelocationViaPackaged(h);
    }

    public static void e2eModpackDatapackHotReloadPlant(GameTestHelper h) {
        CR5Tier3And4Tests.e2eModpackDatapackHotReloadPlant(h);
    }

    public static void e2eAssemblerPipeFedMassBoxingPipeline(GameTestHelper h) {
        CR5Tier3And4Tests.e2eAssemblerPipeFedMassBoxingPipeline(h);
    }

    public static void e2eTier2ExploitRejectionAndRecovery(GameTestHelper h) {
        CR5Tier3And4Tests.e2eTier2ExploitRejectionAndRecovery(h);
    }

    public static void e2eExportDatapackReloadManualSealLoop(GameTestHelper h) {
        CR5Tier3And4Tests.e2eExportDatapackReloadManualSealLoop(h);
    }

    public static void e2eSilentPlusManualBlueprintCoexistence(GameTestHelper h) {
        CR5Tier3And4Tests.e2eSilentPlusManualBlueprintCoexistence(h);
    }

    // ------------------------------------------------------------------ Tier 5 (23)

    public static void t5AntiexploitScopedTransientKeysRejectsCustomSpeedMultiplier(GameTestHelper h) {
        CR5Tier5Tests.antiexploitScopedTransientKeysRejectsCustomSpeedMultiplier(h);
    }

    public static void t5AntiexploitTier2LockLootTableCustomDataRejected(GameTestHelper h) {
        CR5Tier5Tests.antiexploitTier2LockLootTableCustomDataRejected(h);
    }

    public static void t5AntiexploitCrafterDisabledSlotsVsActiveSmokerBrewingCampShelf(GameTestHelper h) {
        CR5Tier5Tests.antiexploitCrafterDisabledSlotsVsActiveSmokerBrewingCampShelf(h);
    }

    public static void t5AntiexploitUnbuildableFluidAndItemlessBlockRejected(GameTestHelper h) {
        CR5Tier5Tests.antiexploitUnbuildableFluidAndItemlessBlockRejected(h);
    }

    public static void t5BlueprintCraftDupEdgesAndPresetHydration(GameTestHelper h) {
        CR5Tier5Tests.blueprintCraftDupEdgesAndPresetHydration(h);
    }

    public static void t5BlueprintStackCreativeFullInvAndStateGuards(GameTestHelper h) {
        CR5Tier5Tests.blueprintStackCreativeFullInvAndStateGuards(h);
    }

    public static void t5PackagedDeployBoundaryLeakRollbackLossless(GameTestHelper h) {
        CR5Tier5Tests.packagedDeployBoundaryLeakRollbackLossless(h);
    }

    public static void t5PackagedCreativeOffhandAndSealBlacklistDeploy(GameTestHelper h) {
        CR5Tier5Tests.packagedCreativeOffhandAndSealBlacklistDeploy(h);
    }

    public static void t5ProtectionEventsRightclickBreakPlaceAndRedstoneUnsealGuard(GameTestHelper h) {
        CR5Tier5Tests.protectionEventsRightclickBreakPlaceAndRedstoneUnsealGuard(h);
    }

    public static void t5PackagedDeployedBeNbtReloadPersistence(GameTestHelper h) {
        CR5Tier5Tests.packagedDeployedBeNbtReloadPersistence(h);
    }

    public static void t5AssemblerNestedTxAndBlueprintSwapRefund(GameTestHelper h) {
        CR5Tier5Tests.assemblerNestedTxAndBlueprintSwapRefund(h);
    }

    public static void t5Assembler4WayRotationAndHandInsertExtract(GameTestHelper h) {
        CR5Tier5Tests.assembler4WayRotationAndHandInsertExtract(h);
    }

    public static void t5AssemblerBoundaryLeakRollbackAndFullBreakDrops(GameTestHelper h) {
        CR5Tier5Tests.assemblerBoundaryLeakRollbackAndFullBreakDrops(h);
    }

    public static void t5AssemblerAndControllerNbtPersistenceRoundtrip(GameTestHelper h) {
        CR5Tier5Tests.assemblerAndControllerNbtPersistenceRoundtrip(h);
    }

    public static void t5Tier2LockLootCrafterActiveBeAndModdedTransientExploit(GameTestHelper h) {
        CR5Tier5Tests.tier2LockLootCrafterActiveBeAndModdedTransientExploit(h);
    }

    public static void t5DatapackDuplicateIdEmptyRecipesAndAsymmetricTagRotation(GameTestHelper h) {
        CR5Tier5Tests.datapackDuplicateIdEmptyRecipesAndAsymmetricTagRotation(h);
    }

    public static void t5MultirecipeTimeJumpLcmOverflowAndStalledConservation(GameTestHelper h) {
        CR5Tier5Tests.multirecipeTimeJumpLcmOverflowAndStalledConservation(h);
    }

    public static void t5ChannelRegistryAndExtraChannelsPreservation(GameTestHelper h) {
        CR5Tier5Tests.channelRegistryAndExtraChannelsPreservation(h);
    }

    public static void t5ExportTransientPropsIdBoundsAndSymbolOverflow(GameTestHelper h) {
        CR5Tier5Tests.exportTransientPropsIdBoundsAndSymbolOverflow(h);
    }

    public static void t5KubejsBuilderValidationJsonLifecycleAndHooks(GameTestHelper h) {
        CR5Tier5Tests.kubejsBuilderValidationJsonLifecycleAndHooks(h);
    }

    public static void t5NetworkRotateOffhandMinIntEmptyAndRejectionMarkersCodec(GameTestHelper h) {
        CR5Tier5Tests.networkRotateOffhandMinIntEmptyAndRejectionMarkersCodec(h);
    }

    public static void t5PresetBlueprintHydrationTooltipDuplicationAndSeal(GameTestHelper h) {
        CR5Tier5Tests.presetBlueprintHydrationTooltipDuplicationAndSeal(h);
    }

    public static void t5JadeControllerPresetLockCorruptNbtAndLongMissingBom(GameTestHelper h) {
        CR5Tier5Tests.jadeControllerPresetLockCorruptNbtAndLongMissingBom(h);
    }
}
