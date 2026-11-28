package dev.jackmeds.freezefactory.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.compat.jade.FFJadePlugin;
import dev.jackmeds.freezefactory.core.AssemblerBlock;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.network.RotatePreviewPayload;
import dev.jackmeds.freezefactory.profiling.MultiRecipeExecutorImpl;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintExporter;
import dev.jackmeds.freezefactory.server.PackagedFactoryService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import snownee.jade.api.BlockAccessor;

/**
 * CR-5 Tier 2 GameTests: Boundary & Corner Cases across RF1–RF9 (45 headless server GameTests).
 */
public final class CR5Tier2Tests {
    private CR5Tier2Tests() {
    }

    // ------------------------------------------------------------------ RF1 (6)

    public static void bvaBlueprintMinSize1x1x3(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null && data.size().equals(new BlockPos(1, 1, 3)),
                    "Expected 1x1x3 size, got " + (data != null ? data.size() : null));

            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);

            SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "1x1x3 manual match must seal cleanly, got " + sealed);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void bvaBlueprintMaxSize16x16x16(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        ServerLevel level = helper.getLevel();
        BoundingBox testBounds = helper.testInfo.getTestInstanceBlockEntity().getTestBoundingBox();
        ChunkPos chunk = CR5TestSupport.findFullChunkInsideBounds(helper, testBounds);

        int minY = Math.max(Math.max(testBounds.minY(), level.getMinY() + 1),
                Math.min(testBounds.maxY() - 15, helper.absolutePos(BlockPos.ZERO).getY() - 4));
        minY = Math.min(minY, level.getMaxY() - 16);
        helper.assertTrue(testBounds.minY() <= minY && minY + 15 <= testBounds.maxY(),
                "16-high column must fit inside testBounds " + testBounds + " (minY=" + minY + ")");

        level.setChunkForced(chunk.x(), chunk.z(), true);
        CR5TestSupport.clearChunkColumn(level, chunk, minY, minY + 15);
        SealDataAccess.write(level.getChunk(chunk.x(), chunk.z()), dev.jackmeds.freezefactory.api.ChunkSealData.EMPTY);

        BlockPos ctrlPos = new BlockPos(chunk.getMinBlockX(), minY, chunk.getMinBlockZ());
        BlockPos inPos = new BlockPos(chunk.getMaxBlockX(), minY + 15, chunk.getMinBlockZ());
        BlockPos outPos = new BlockPos(chunk.getMaxBlockX(), minY, chunk.getMaxBlockZ());
        try {
            level.setBlock(ctrlPos, FFRegistry.CONTROLLER.get().defaultBlockState(), 3);
            level.setBlock(inPos, FFRegistry.INPUT_PORT.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.DOWN), 3);
            level.setBlock(outPos, FFRegistry.OUTPUT_PORT.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.NORTH), 3);
            level.setBlock(ctrlPos.east(), Blocks.STONE.defaultBlockState(), 3);

            CR5TestSupport.sealController(helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrlPos, player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null && data.size().equals(new BlockPos(16, 16, 16)),
                    "Expected 16x16x16 size, got " + (data != null ? data.size() : null));
            helper.assertTrue(data.volume() == 4096, "Expected volume=4096");

            CR5TestSupport.cleanupBox(level, ctrlPos);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "16x16x16 manual match must seal cleanly, got " + sealed);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            CR5TestSupport.clearChunkColumn(level, chunk, minY, minY + 15);
            SealDataAccess.write(level.getChunk(chunk.x(), chunk.z()), dev.jackmeds.freezefactory.api.ChunkSealData.EMPTY);
            level.setChunkForced(chunk.x(), chunk.z(), false);
        }
    }

    public static void blueprintCaptureOnNonSealedRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        SealControl control = FFServices.control().orElseThrow();
        try {
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);

            // INACTIVE
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()), "INACTIVE must reject");

            // PREWARM, SAMPLING, REJECTED
            for (SealState state : List.of(SealState.PREWARM, SealState.SAMPLING, SealState.REJECTED)) {
                captured.clear();
                if (state == SealState.REJECTED) {
                    control.deisolate(level, minBox.controllerPos());
                    SealDataAccess.upsert(level, minBox.box().withState(SealState.REJECTED));
                } else {
                    control.isolate(level, minBox.box().withState(state));
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
                CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
                helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                        state + " must reject blank blueprint capture");
                helper.assertTrue(
                        CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_NEED_SEALED),
                        "Expected CHAT_BLUEPRINT_NEED_SEALED for state " + state);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void blueprintImprintedOverwritePrevented(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox boxA = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        ChunkPos adj = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        BlockPos ctrlB = new BlockPos(adj.getMinBlockX() + 3, arena.baseY() + 1, adj.getMinBlockZ() + 3);
        BlockPos inB = ctrlB.offset(1, 3, 1);
        BlockPos outB = ctrlB.offset(2, 0, 2);
        try {
            CR5TestSupport.sealController(helper, level, boxA.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack bpA = CR5TestSupport.captureBlueprintInHand(helper, boxA.controllerPos(), player);
            FactoryBlueprintData dataA = BlueprintItem.getBlueprintData(bpA);
            helper.assertTrue(dataA != null, "Missing blueprint A");

            level.setBlock(ctrlB, FFRegistry.CONTROLLER.get().defaultBlockState(), 3);
            level.setBlock(inB, FFRegistry.INPUT_PORT.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.DOWN), 3);
            level.setBlock(outB, FFRegistry.OUTPUT_PORT.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.NORTH), 3);

            // Now right-click SEALED controller B while holding imprinted blueprint A
            CR5TestSupport.sealController(helper, level, ctrlB, CR5TestSupport.IRON_ORE_RECIPE);
            player.setItemInHand(InteractionHand.MAIN_HAND, bpA);
            CR5TestSupport.useBlockAt(helper, ctrlB, player);

            FactoryBlueprintData afterData = BlueprintItem.getBlueprintData(player.getMainHandItem());
            helper.assertTrue(dataA.equals(afterData), "Imprinted blueprint A must NOT be overwritten by controller B");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, boxA.controllerPos());
            CR5TestSupport.cleanupBox(level, ctrlB);
            CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY(), arena.baseY() + 7);
        }
    }

    public static void blueprintManualMatch1BlockMismatchRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            // Swap 1 furnace -> smoker
            arena.setBlock(line.furnacePos(), Blocks.SMOKER);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            helper.assertTrue(SealDataAccess.boxByController(level, line.controllerPos()).isEmpty(),
                    "1-block mismatch must NOT seal");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_MATCH_FAILED),
                    "Expected CHAT_BLUEPRINT_MATCH_FAILED");
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(line.controllerPos());
            helper.assertTrue(ctrl != null && ctrl.getRejectMarkers().contains(line.furnacePos()),
                    "Mismatch highlight must include furnacePos");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void blueprintManualMatchCrossChunkOrOverlap(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        int edgeX = arena.chunkPos().getMaxBlockX();
        int y = arena.baseY() + 1;
        int z = arena.baseZ() + 2;
        BlockPos crossCtrl = new BlockPos(edgeX - 1, y, z);
        BlockPos p1 = new BlockPos(edgeX, y, z);
        BlockPos p2 = new BlockPos(edgeX + 1, y, z);
        BlockPos existingCtrl = null;
        BlockPos overlapCtrl = arena.pos(2, 1, 6);
        BlockPos ovIn = arena.pos(2, 1, 5);
        BlockPos ovOut = arena.pos(2, 1, 4);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            level.setBlock(minBox.controllerPos(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(minBox.inputPortPos(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(minBox.outputPortPos(), Blocks.AIR.defaultBlockState(), 3);

            // Subcase 1: 1x1x3 rotated COUNTERCLOCKWISE_90 across chunk border (edgeX-1 .. edgeX+1)
            // SOUTH.rotate(CCW_90) == EAST, NORTH.rotate(CCW_90) == WEST -> pattern matches, BoxValidation rejects CROSS_CHUNK.
            arena.setBlock(crossCtrl, FFRegistry.CONTROLLER.get());
            arena.placePort(p1, true, Direction.EAST);
            arena.placePort(p2, false, Direction.WEST);

            captured.clear();
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, crossCtrl, player);

            Optional<SealBox> boxOpt = SealDataAccess.boxByController(level, crossCtrl);
            helper.assertTrue(boxOpt.isPresent() && boxOpt.get().state() == SealState.REJECTED,
                    "Cross-chunk manual match must enter REJECTED state, got " + boxOpt);
            helper.assertTrue(boxOpt.get().rejectDiagnostic()
                            .map(d -> d.reason() == RejectReason.CROSS_CHUNK)
                            .orElse(false),
                    "Expected RejectReason.CROSS_CHUNK, got " + boxOpt.get().rejectDiagnostic());
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_REJECTED),
                    "Expected CHAT_REJECTED for CROSS_CHUNK");

            CR5TestSupport.cleanupBox(level, crossCtrl);
            level.setBlock(crossCtrl, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p1, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p2, Blocks.AIR.defaultBlockState(), 3);

            // Subcase 2: OVERLAP against an existing SEALED box (2,1,2)..(4,4,4) where (2,1,4) is air inside its AABB.
            // Place overlapCtrl outside the protected AABB at (2,1,6) with CLOCKWISE_180 orientation reaching into (2,1,4)
            // so ProtectionEvents.onRightClick permits clicking the controller and BoxValidation rejects OVERLAP.
            CR5TestSupport.FurnaceChestLine existingLine = CR5TestSupport.buildFurnaceChestLine(arena);
            existingCtrl = existingLine.controllerPos();
            CR5TestSupport.sealController(helper, level, existingCtrl, CR5TestSupport.IRON_SMELT_RECIPE);

            arena.setBlock(overlapCtrl, FFRegistry.CONTROLLER.get());
            arena.placePort(ovIn, true, Direction.NORTH);
            arena.placePort(ovOut, false, Direction.SOUTH);

            captured.clear();
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, overlapCtrl, player);

            Optional<SealBox> ovOpt = SealDataAccess.boxByController(level, overlapCtrl);
            helper.assertTrue(ovOpt.isPresent() && ovOpt.get().state() == SealState.REJECTED,
                    "Overlapping manual match must enter REJECTED state, got " + ovOpt);
            helper.assertTrue(ovOpt.get().rejectDiagnostic()
                            .map(d -> d.reason() == RejectReason.OVERLAP)
                            .orElse(false),
                    "Expected RejectReason.OVERLAP, got " + ovOpt.get().rejectDiagnostic());
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_REJECTED),
                    "Expected CHAT_REJECTED for OVERLAP");

            Optional<SealBox> existingAfter = SealDataAccess.boxByController(level, existingCtrl);
            helper.assertTrue(existingAfter.isPresent()
                            && existingAfter.get().state() == SealState.SEALED
                            && existingAfter.get().minPos().equals(existingLine.box().minPos())
                            && existingAfter.get().maxPos().equals(existingLine.box().maxPos()),
                    "Existing SEALED box must remain untouched after OVERLAP rejection");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.cleanupBox(level, crossCtrl);
            CR5TestSupport.cleanupBox(level, overlapCtrl);
            if (existingCtrl != null) {
                CR5TestSupport.cleanupBox(level, existingCtrl);
            }
            level.setBlock(crossCtrl, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p1, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p2, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(overlapCtrl, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(ovIn, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(ovOut, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    // ------------------------------------------------------------------ RF2 (5)

    public static void antiexploitEmptyVsStockedInventoryIdentical(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            // Capture Box A (empty)
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack bpEmpty = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            // Stock Box B (every container slot filled)
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.RAW_IRON, 64, Items.COAL, 64);
            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(line.chestPos());
            helper.assertTrue(chest != null, "Missing chest");
            for (int i = 0; i < chest.getContainerSize(); i++) {
                chest.setItem(i, new ItemStack(Items.DIAMOND, 64));
            }
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ItemStack bpStocked = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);

            FactoryBlueprintData dA = BlueprintItem.getBlueprintData(bpEmpty);
            FactoryBlueprintData dB = BlueprintItem.getBlueprintData(bpStocked);
            helper.assertTrue(dA != null && dB != null, "Both blueprints must capture");
            helper.assertTrue(dA.bom().equals(dB.bom()), "BOM must be identical regardless of container contents");
            helper.assertTrue(dA.stateIndices().equals(dB.stateIndices()), "stateIndices must be identical");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitNestedContainerShulkerOrBundle(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
                    List.of(new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.NETHERITE_INGOT, 16))));
            CR5TestSupport.setItemCustomName(shulker, "LootShulker");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, shulker);

            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Tier 1 capture must strip nested shulker box");
            for (ResourceCount rc : data.bom()) {
                helper.assertFalse(rc.resource().is(Items.SHULKER_BOX), "Shulker box leaked into BOM");
                helper.assertFalse(rc.resource().is(Items.DIAMOND), "Diamond leaked into BOM");
                helper.assertFalse(rc.resource().is(Items.NETHERITE_INGOT), "Netherite leaked into BOM");
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitPartialBlacklistAndMultipleViolations(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrl = arena.pos(1, 1, 1);
        BlockPos inPort = arena.pos(1, 2, 1);
        BlockPos outPort = arena.pos(6, 1, 3);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.EAST);
            arena.placePort(outPort, false, Direction.WEST);
            for (int i = 0; i < 10; i++) {
                arena.setBlock(arena.pos(2 + (i % 5), 1, 1 + (i / 5)), Blocks.ENCHANTING_TABLE);
            }
            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, ctrl, player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()), "Must reject 10 violations");
            ControllerBlockEntity ctrlBe = (ControllerBlockEntity) level.getBlockEntity(ctrl);
            helper.assertTrue(ctrlBe != null && ctrlBe.getRejectMarkers().size() == 8,
                    "Reject markers must cap cleanly at 8, got "
                            + (ctrlBe != null ? ctrlBe.getRejectMarkers().size() : -1));
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_BLACKLISTED),
                    "Expected blacklist prompt");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    public static void antiexploitBlacklistOverridesTier1VanillaBlock(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String blacklistJson = """
                {
                  "replace": false,
                  "values": [
                    "minecraft:hopper"
                  ]
                }
                """;
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_bl_hopper",
                Map.of("data/freezefactory/tags/block/blueprint_blacklist.json", blacklistJson))) {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Blacklisted vanilla hopper must reject capture");
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_BLACKLISTED),
                    "Expected CHAT_BLUEPRINT_BLACKLISTED");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitWhitelistVsBlacklistPrecedence(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String bothTagJson = """
                {
                  "replace": false,
                  "values": [
                    "minecraft:chest"
                  ]
                }
                """;
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_precedence",
                Map.of(
                        "data/freezefactory/tags/block/blueprint_blacklist.json", bothTagJson,
                        "data/freezefactory/tags/block/blueprint_whitelist.json", bothTagJson))) {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Blacklist must deterministically win over whitelist");
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_BLACKLISTED),
                    "Expected CHAT_BLUEPRINT_BLACKLISTED");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    // ------------------------------------------------------------------ RF3 (6)

    public static void packagedPackNonSealedRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        SealControl control = FFServices.control().orElseThrow();
        try {
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);

            for (SealState state : List.of(SealState.INACTIVE, SealState.PREWARM, SealState.SAMPLING, SealState.REJECTED)) {
                captured.clear();
                if (state == SealState.INACTIVE) {
                    control.deisolate(level, minBox.controllerPos());
                    SealDataAccess.remove(level, minBox.controllerPos());
                } else if (state == SealState.REJECTED) {
                    control.deisolate(level, minBox.controllerPos());
                    SealDataAccess.upsert(level, minBox.box().withState(SealState.REJECTED));
                } else {
                    control.isolate(level, minBox.box().withState(state));
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.PACKAGED_FACTORY.get()));
                CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
                helper.assertFalse(PackagedFactoryItem.isBoxed(player.getMainHandItem()),
                        "Pack must fail in state " + state);
                helper.assertTrue(level.getBlockState(minBox.controllerPos()).is(FFRegistry.CONTROLLER.get()),
                        "Controller block must remain untouched");
                helper.assertTrue(
                        CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_NEED_SEALED),
                        "Expected CHAT_PACKAGED_NEED_SEALED for " + state);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void packagedDeployCrossChunkRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);

            BlockPos crossOrigin = new BlockPos(arena.chunkPos().getMaxBlockX() - 1, arena.baseY() + 1, arena.baseZ() + 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, crossOrigin, player);

            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem()),
                    "Cross-chunk deploy must NOT consume boxed item");
            helper.assertTrue(level.getBlockState(crossOrigin).isAir(), "Must leave 0 partial blocks");
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_CROSS_CHUNK),
                    "Expected CHAT_PACKAGED_CROSS_CHUNK");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void packagedDeployBlockedBySolidOrEntity(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);

            // (a) Blocked by solid obsidian
            BlockPos origin = arena.pos(2, 1, 2);
            BlockPos obbyPos = arena.pos(3, 2, 3);
            arena.setBlock(obbyPos, Blocks.OBSIDIAN);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, origin, player);

            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem()), "Item must not be consumed");
            helper.assertTrue(level.getBlockState(obbyPos).is(Blocks.OBSIDIAN), "Obsidian must stay intact");
            helper.assertTrue(level.getBlockState(origin).isAir(), "0 partial blocks allowed");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_BLOCKED),
                    "Expected CHAT_PACKAGED_BLOCKED for obsidian");

            // (b) Blocked by Cow entity
            arena.setBlock(obbyPos, Blocks.AIR);
            captured.clear();
            Cow cow = new Cow(EntityTypes.COW, level);
            cow.setPos(obbyPos.getX() + 0.5, obbyPos.getY(), obbyPos.getZ() + 0.5);
            level.addFreshEntity(cow);
            try {
                CR5TestSupport.useBlockTopFace(helper, origin, player);
                helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem()),
                        "Item must not be consumed when entity blocks");
                helper.assertTrue(level.getBlockState(origin).isAir(), "0 partial blocks allowed when entity blocks");
                helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_BLOCKED),
                        "Expected CHAT_PACKAGED_BLOCKED for entity");
            } finally {
                cow.discard();
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void packagedDeployOutOfWorldHeight(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // 1x2x2 box (height 2)
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 2, 2);
        BlockPos outPos = arena.pos(2, 1, 3);
        BlockPos supportPos = new BlockPos(arena.baseX() + 2, level.getMaxY() - 1, arena.baseZ() + 2);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.DOWN);
            arena.placePort(outPos, false, Direction.NORTH);
            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, ctrl, player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null && data.size().getY() == 2, "Expected height=2");

            // Actual item-use deploy at level.getMaxY() (top of world: supportPos at maxY-1 -> origin at maxY, max at maxY+1)
            level.setBlock(supportPos, Blocks.STONE.defaultBlockState(), 3);
            BlockPos maxYOrigin = supportPos.above();
            level.setBlock(maxYOrigin, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(maxYOrigin.south(), Blocks.AIR.defaultBlockState(), 3);
            PackagedFactoryItem.setRotationSteps(boxed, 0);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            captured.clear();
            CR5TestSupport.useBlockTopFace(helper, supportPos, player);

            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem())
                    && player.getMainHandItem().getCount() == 1,
                    "Packaged factory item must NOT be consumed when out of world height");
            helper.assertTrue(level.getBlockState(maxYOrigin).isAir()
                    && level.getBlockState(maxYOrigin.south()).isAir(),
                    "Zero partial blocks may be placed on out-of-world-height deploy");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_BLOCKED),
                    "Expected CHAT_PACKAGED_BLOCKED via item-use at maxY");

            // Also verify below level.getMinY() via both validateDeploy and item-use
            BlockPos minYOrigin = new BlockPos(arena.baseX() + 2, level.getMinY() - 1, arena.baseZ() + 2);
            PackagedFactoryService.DeployPlan minPlan = PackagedFactoryService.planDeploy(minYOrigin, Rotation.NONE, data);
            PackagedFactoryService.DeployValidation minVal =
                    PackagedFactoryService.validateDeploy(level, minPlan, data.palette());
            helper.assertFalse(minVal.valid(), "Below-minY deploy must be rejected");
            helper.assertTrue(FFLang.CHAT_PACKAGED_BLOCKED.equals(minVal.errorKey()),
                    "Expected CHAT_PACKAGED_BLOCKED below minY, got " + minVal.errorKey());

            captured.clear();
            CR5TestSupport.useBlockTopFace(helper, minYOrigin, player);
            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem())
                    && player.getMainHandItem().getCount() == 1,
                    "Packaged factory item must NOT be consumed below minY");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_BLOCKED),
                    "Expected CHAT_PACKAGED_BLOCKED via item-use below minY");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
            level.setBlock(supportPos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    public static void packagedEmptyBoxOnEmptyMinimalSeal(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        BlockPos deployedCtrl = null;
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null && data.blockEntities().isEmpty(),
                    "Minimal 3-block box must have empty blockEntities list");

            BlockPos origin = arena.pos(4, 1, 4);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, origin, player);
            deployedCtrl = origin.offset(data.controllerOffset());
            SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "Minimal box must redeploy cleanly into SEALED");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
        }
    }

    public static void packagedDoublePackPrevention(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox boxA = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        BlockPos ctrlB = arena.pos(4, 1, 4);
        try {
            CR5TestSupport.sealController(helper, level, boxA.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxedA = CR5TestSupport.packFactoryInHand(helper, boxA.controllerPos(), player);
            PackagedFactoryData dataA = PackagedFactoryItem.getFactoryData(boxedA);
            helper.assertTrue(dataA != null, "Missing dataA");

            CR5TestSupport.MinimalBox boxB = CR5TestSupport.buildMinimal1x1x3(arena, 4, 1, 4);
            CR5TestSupport.sealController(helper, level, boxB.controllerPos(), CR5TestSupport.IRON_ORE_RECIPE);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxedA);
            CR5TestSupport.useBlockAt(helper, boxB.controllerPos(), player);

            // Clicking a SEALED controller with an already-filled packaged_factory attempts deploy (fails blocked/overlap)
            // and must NEVER overwrite boxedA or pack boxB!
            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem())
                    && dataA.equals(PackagedFactoryItem.getFactoryData(player.getMainHandItem())),
                    "Already-filled packaged_factory must NOT be overwritten");
            SealBox bState = SealDataAccess.boxByController(level, boxB.controllerPos()).orElse(null);
            helper.assertTrue(bState != null && bState.state() == SealState.SEALED,
                    "Second SEALED box B must remain intact and SEALED");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, boxA.controllerPos());
            CR5TestSupport.cleanupBox(level, ctrlB);
        }
    }

    // ------------------------------------------------------------------ RF4 (6)

    public static void assemblerNoBlueprintRejectsAllItems(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos asmPos = arena.pos(4, 1, 4);
        arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
        helper.assertTrue(cap != null, "Missing assembler cap");
        for (int i = 0; i < cap.size(); i++) {
            helper.assertFalse(cap.isValid(i, ItemResource.of(Items.HOPPER)), "Slot must reject when no blueprint");
        }
        try (Transaction tx = Transaction.openRoot()) {
            helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx) == 0,
                    "Insert without blueprint must return 0");
            tx.commit();
        }
        AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
        helper.assertTrue(asm != null && asm.getBufferedCounts().isEmpty(), "BOM buffer must remain empty");
        helper.succeed();
    }

    public static void assemblerOverfillBeyondBomRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPort = arena.pos(2, 2, 2);
        BlockPos outPort = arena.pos(3, 1, 3);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.EAST);
            arena.placePort(outPort, false, Direction.WEST);
            arena.placeHopper(arena.pos(2, 1, 3), Direction.EAST);
            arena.placeHopper(arena.pos(3, 1, 2), Direction.DOWN);

            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrl, player);
            CR5TestSupport.cleanupBox(level, ctrl);

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx) == 1, "1st hopper must succeed");
                int secondAttempt = cap.insert(ItemResource.of(Items.HOPPER), 64, tx);
                helper.assertTrue(secondAttempt == 1,
                        "Expected exactly 1 remaining hopper accepted (total 2/2), got " + secondAttempt);
                tx.commit();
            }
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null && asm.getBufferedCounts().getOrDefault(ItemResource.of(Items.HOPPER), 0L) == 2L,
                    "Buffered hoppers must equal exactly 2");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    public static void assemblerRollbackOnAbortedTransaction(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPort = arena.pos(2, 2, 2);
        BlockPos outPort = arena.pos(3, 1, 3);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.EAST);
            arena.placePort(outPort, false, Direction.WEST);
            arena.placeHopper(arena.pos(2, 1, 3), Direction.EAST);
            arena.placeHopper(arena.pos(3, 1, 2), Direction.DOWN);

            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrl, player);
            CR5TestSupport.cleanupBox(level, ctrl);

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            try (Transaction tx = Transaction.openRoot()) {
                int inserted = cap.insert(ItemResource.of(Items.HOPPER), 1, tx);
                helper.assertTrue(inserted == 1, "Expected 1 inside open tx");
                // Close WITHOUT commit() -> rollback
            }
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null && asm.getMissingCount(ItemResource.of(Items.HOPPER)) == 2L,
                    "Aborted transaction must revert buffer to 0/2");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    public static void assemblerDeployBlockedOrCrossChunkWaits(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            BlockPos asmPos = arena.pos(5, 1, 8);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            AssemblerBlockEntity.PlacementPlan plan =
                    AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, data);
            BlockPos obstacle = plan.worldMin();
            arena.setBlock(obstacle, Blocks.OBSIDIAN);

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    cap.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }

            helper.startSequence()
                    .thenExecuteAfter(5, () -> {
                        helper.assertTrue(level.getBlockState(obstacle).is(Blocks.OBSIDIAN),
                                "Obsidian obstacle must remain untouched");
                        helper.assertTrue(asm.isBomComplete(),
                                "100% BOM must NOT be deleted while deploy is blocked");
                        helper.assertTrue(SealDataAccess.boxByController(level, plan.candidateBox().controllerPos()).isEmpty(),
                                "Blocked deploy must not seal");
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void assemblerBrokenMidCollectionDropsSafely(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPort = arena.pos(2, 2, 2);
        BlockPos outPort = arena.pos(3, 1, 3);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.EAST);
            arena.placePort(outPort, false, Direction.WEST);
            arena.placeHopper(arena.pos(2, 1, 3), Direction.EAST);
            arena.placeHopper(arena.pos(3, 1, 2), Direction.DOWN);

            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrl, player);
            CR5TestSupport.cleanupBox(level, ctrl);

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            try (Transaction tx = Transaction.openRoot()) {
                cap.insert(ItemResource.of(Items.HOPPER), 1, tx);
                tx.commit();
            }

            level.destroyBlock(asmPos, true);
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(asmPos).inflate(2.0));
            int blueprints = 0;
            int hoppers = 0;
            int assemblers = 0;
            for (ItemEntity ie : drops) {
                ItemStack s = ie.getItem();
                if (s.is(FFRegistry.BLUEPRINT.get()) && BlueprintItem.isImprinted(s)) {
                    blueprints += s.getCount();
                } else if (s.is(Items.HOPPER)) {
                    hoppers += s.getCount();
                } else if (s.is(FFRegistry.ASSEMBLER_ITEM.get())) {
                    assemblers += s.getCount();
                }
                ie.discard();
            }
            helper.assertTrue(blueprints == 1, "Expected 1 dropped blueprint, got " + blueprints);
            helper.assertTrue(hoppers == 1, "Expected 1 dropped hopper, got " + hoppers);
            helper.assertTrue(assemblers == 1, "Expected 1 dropped assembler block item, got " + assemblers);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    public static void assemblerBoxOutputSlotFullHoldsOutput(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            // Feed 1st BOM set
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    cap.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }

            helper.startSequence()
                    .thenExecuteAfter(3, () -> {
                        helper.assertTrue(asm.hasBoxedOutput(), "1st boxed output must be produced");
                        // Feed 2nd BOM set while slot 0 is full
                        try (Transaction tx = Transaction.openRoot()) {
                            for (ResourceCount rc : data.bom()) {
                                cap.insert(rc.resource(), (int) rc.count(), tx);
                            }
                            tx.commit();
                        }
                        helper.assertTrue(asm.isBomComplete(), "2nd BOM must wait while output slot is full");
                    })
                    .thenExecuteAfter(3, () -> {
                        helper.assertTrue(asm.hasBoxedOutput(), "Existing output must remain intact");
                        helper.assertTrue(asm.isBomComplete(),
                                "2nd BOM must NOT be consumed until 1st packaged_factory is extracted");
                        try (Transaction tx = Transaction.openRoot()) {
                            int extracted = cap.extract(0, ItemResource.of(asm.getOutputStack()), 1, tx);
                            helper.assertTrue(extracted == 1, "Must extract 1st packaged_factory");
                            tx.commit();
                        }
                    })
                    .thenExecuteAfter(3, () -> {
                        helper.assertTrue(asm.hasBoxedOutput(),
                                "2nd packaged_factory must produce once slot 0 is emptied");
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    // ------------------------------------------------------------------ RF5 (5)

    public static void datapackMalformedJsonIsolated(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String validJson = """
                {
                  "pattern": [["C", "I", "O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        String badTicksJson = """
                {
                  "pattern": [["C", "I", "O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 0
                  }]
                }
                """;
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_malformed",
                Map.of(
                        "data/testpack/freezefactory/multiblocks/bad_syntax.json", "{ broken json",
                        "data/testpack/freezefactory/multiblocks/bad_ticks.json", badTicksJson,
                        "data/testpack/freezefactory/multiblocks/valid_box.json", validJson))) {
            var ms = FFServices.multiblocks().orElseThrow();
            helper.assertTrue(ms.getDefinition(level.getServer(),
                    Identifier.fromNamespaceAndPath("testpack", "valid_box")).isPresent(),
                    "Valid definition must load alongside malformed files");
            helper.assertTrue(ms.getDefinition(level.getServer(),
                    Identifier.fromNamespaceAndPath("testpack", "bad_syntax")).isEmpty(),
                    "Broken syntax file must be isolated and skipped");
            helper.assertTrue(ms.getDefinition(level.getServer(),
                    Identifier.fromNamespaceAndPath("testpack", "bad_ticks")).isEmpty(),
                    "Invalid ticks=0 file must be isolated and skipped");
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
            SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "Valid definition must seal cleanly");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void datapackKeyCharMismatchOrUnbound(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [["CXO"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(
                RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                JsonParser.parseString(json));
        helper.assertTrue(parsed.error().isPresent(), "Unbound key char 'X' must be rejected by CODEC");
        helper.succeed();
    }

    public static void datapackEmptyTagKey(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [["CT", "IO"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "T": "#c:nonexistent_empty_tag_cr5",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        BlockPos ctrl = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_empty_tag",
                Map.of("data/testpack/freezefactory/multiblocks/empty_tag.json", json))) {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.setBlock(arena.pos(3, 1, 2), Blocks.STONE);
            arena.placePort(arena.pos(2, 1, 3), true, Direction.NORTH);
            arena.placePort(arena.pos(3, 1, 3), false, Direction.NORTH);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrl, player);

            Optional<SealBox> box = SealDataAccess.boxByController(level, ctrl);
            helper.assertTrue(box.isEmpty() || box.get().state() != SealState.SEALED,
                    "Empty tag must never match or seal");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    public static void datapackPatternSize17Rejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String row17 = "C" + "S".repeat(14) + "IO";
        String json = """
                {
                  "pattern": [["%s"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "S": "minecraft:stone",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """.formatted(row17);
        DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(
                RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                JsonParser.parseString(json));
        helper.assertTrue(parsed.error().isPresent(), "Pattern dimension 17 (> MAX_EDGE) must be rejected");
        helper.succeed();
    }

    public static void datapackMissingControllerOrPortsInPattern(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String missingOutputJson = """
                {
                  "pattern": [["CI"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        String missingInputJson = """
                {
                  "pattern": [["CO"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        String missingControllerJson = """
                {
                  "pattern": [["IO"]],
                  "key": {
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        BlockPos ctrl = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_missing_port",
                Map.of(
                        "data/testpack/freezefactory/multiblocks/missing_output_port.json", missingOutputJson,
                        "data/testpack/freezefactory/multiblocks/missing_input_port.json", missingInputJson,
                        "data/testpack/freezefactory/multiblocks/missing_controller.json", missingControllerJson))) {
            var ms = FFServices.multiblocks().orElseThrow();
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(arena.pos(3, 1, 2), true, Direction.WEST);
            arena.placePort(arena.pos(2, 1, 3), false, Direction.NORTH);

            for (String path : List.of("missing_output_port", "missing_input_port", "missing_controller")) {
                Identifier id = Identifier.fromNamespaceAndPath("testpack", path);
                helper.assertTrue(ms.hydrateBlueprint(level.getServer(), id).isEmpty(),
                        "Non-sealable pattern '" + path + "' must not hydrate blueprint");
                helper.assertTrue(ms.matchDefinitionAtController(level, ctrl, id).isEmpty(),
                        "Non-sealable pattern '" + path + "' must never match");
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    // ------------------------------------------------------------------ RF6 (5)

    public static void multirecipeEmptyInputsAndOutputOnlyRecipe(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);

        var entry = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("cobble_gen"),
                List.of(),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.COBBLESTONE), 1L)),
                20L,
                Map.of());
        MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(List.of(entry));

        long gt = 0L;
        for (int i = 0; i < 3; i++) {
            gt += FFConfig.pollTicks();
            exec.tickPoll(level, minBox.box(), gt);
        }

        int cobble = arena.extractCapability(minBox.outputPortPos(), Direction.SOUTH, Items.COBBLESTONE, 64);
        helper.assertTrue(cobble == 3, "Expected 3 cobblestone after 60t, got " + cobble);
        helper.succeed();
    }

    public static void multirecipeMultipleOutputsPartialSpaceRollback(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);

        var entry = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("dual_out"),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 1L)),
                List.of(
                        MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 1L),
                        MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.CHARCOAL), 1L)),
                20L,
                Map.of());
        MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(List.of(entry));

        arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.IRON_ORE, 4);
        // Fill 8 of 9 output_port slots with 64 stone so only 1 slot remains free (enough for iron_ingot, NOT charcoal)
        for (int i = 0; i < 8; i++) {
            arena.insertCapability(minBox.outputPortPos(), Direction.NORTH, Items.STONE, 64);
        }

        boolean committed = exec.tickPoll(level, minBox.box(), FFConfig.pollTicks());
        helper.assertFalse(committed, "Partial output space must roll back entire cycle");

        ResourceHandler<ItemResource> inBuf = level.getCapability(Capabilities.Item.BLOCK, minBox.inputPortPos(), null);
        ResourceHandler<ItemResource> outBuf = level.getCapability(Capabilities.Item.BLOCK, minBox.outputPortPos(), null);
        helper.assertTrue(inBuf != null && SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE) == 4L,
                "All 4 iron_ore must remain unconsumed after rollback");
        helper.assertTrue(outBuf != null && SingleChunkArena.countHandlerItem(outBuf, Items.IRON_INGOT) == 0L,
                "0 iron_ingot may remain after atomic rollback");
        helper.succeed();
    }

    public static void multirecipeZeroOrEmptyTableRejected(GameTestHelper helper) {
        SingleChunkArena.prepare(helper);
        boolean emptyRejected = false;
        try {
            new MultiRecipeExecutorImpl(List.of());
        } catch (IllegalArgumentException ex) {
            emptyRejected = true;
        }
        helper.assertTrue(emptyRejected, "Empty recipe table must throw IllegalArgumentException");

        boolean zeroTicksRejected = false;
        try {
            new MultiblockDefinition.MultiRecipeEntry(
                    Optional.empty(),
                    List.of(),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.STONE), 1L)),
                    0L,
                    Map.of());
        } catch (IllegalArgumentException ex) {
            zeroTicksRejected = true;
        }
        helper.assertTrue(zeroTicksRejected, "ticks <= 0 must throw IllegalArgumentException");
        helper.succeed();
    }

    public static void multirecipeFractionalRateLongRunAccuracy(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);

        var entry = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("batch_smelt"),
                List.of(
                        MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.COAL), 1L),
                        MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 8L)),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 8L)),
                160L,
                Map.of());
        MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(List.of(entry));

        arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.COAL, 16);
        arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.IRON_ORE, 128);

        long gt = 0L;
        int totalIngots = 0;
        for (int i = 0; i < 80; i++) {
            gt += FFConfig.pollTicks(); // 80 * 20 = 1600 ticks
            exec.tickPoll(level, minBox.box(), gt);
            totalIngots += arena.extractCapability(minBox.outputPortPos(), Direction.SOUTH, Items.IRON_INGOT, 64);
        }

        helper.assertTrue(totalIngots == 80, "Expected exact 80 iron_ingot over 1600t, got " + totalIngots);
        helper.assertTrue(exec.consumedTotals().getOrDefault(ItemResource.of(Items.COAL), 0L) == 10L
                        && exec.consumedTotals().getOrDefault(ItemResource.of(Items.IRON_ORE), 0L) == 80L,
                "Expected exact 10 coal + 80 iron_ore consumed");
        helper.succeed();
    }

    public static void channelRegistryUnknownChannelTypeRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [["C", "I", "O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"type": "mod:unknown_channel", "count": 5}],
                    "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(
                RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                JsonParser.parseString(json));
        helper.assertTrue(parsed.error().isPresent(), "Unknown channel type must fail CODEC validation");

        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_unknown_ch",
                Map.of("data/testpack/freezefactory/multiblocks/bad_channel.json", json))) {
            helper.assertTrue(FFServices.multiblocks().orElseThrow()
                    .getDefinition(level.getServer(), Identifier.fromNamespaceAndPath("testpack", "bad_channel"))
                    .isEmpty(),
                    "Invalid unknown channel definition must not load");
            helper.succeed();
        }
    }

    // ------------------------------------------------------------------ RF7 (5)

    public static void exportHoldingBlankBlueprintOrEmptyHand(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String exportId = "invalid_export_t2";
        try {
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());

            // Empty hand
            CR5TestSupport.CommandOutcome emptyOut =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);
            helper.assertFalse(emptyOut.success(), "Empty hand export must fail");
            helper.assertTrue(emptyOut.returnValue() == 0, "Expected returnValue=0");

            // Blank blueprint
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.CommandOutcome blankOut =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);
            helper.assertFalse(blankOut.success(), "Blank blueprint export must fail");
            helper.assertFalse(Files.exists(BlueprintExporter.resolveExportFile(exportId)),
                    "No corrupt file may be written on failed export");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void exportPathTraversalIdRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());

            CR5TestSupport.CommandOutcome traversal =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export ../../evil_t2");
            helper.assertFalse(traversal.success(), "Path traversal ID must be rejected");
            helper.assertTrue(BlueprintExporter.sanitizeExportId("../../evil").isEmpty(),
                    "sanitizeExportId must reject ..");
            helper.assertFalse(Files.exists(BlueprintExporter.exportDirectory().getParent().resolve("evil_t2.json")),
                    "No file may be written outside exported_blueprints/");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void exportOverwriteExistingId(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox boxA = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        BlockPos ctrlB = arena.pos(2, 1, 2);
        String exportId = "overwrite_plant_t2";
        try {
            CR5TestSupport.sealController(helper, level, boxA.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack bpA = CR5TestSupport.captureBlueprintInHand(helper, boxA.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, boxA.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            CR5TestSupport.FurnaceChestLine boxB = CR5TestSupport.buildFurnaceChestLine(arena);
            ctrlB = boxB.controllerPos();
            CR5TestSupport.sealController(helper, level, boxB.controllerPos(), CR5TestSupport.IRON_ORE_RECIPE);
            ItemStack bpB = CR5TestSupport.captureBlueprintInHand(helper, boxB.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, boxB.controllerPos());

            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());

            player.setItemInHand(InteractionHand.MAIN_HAND, bpA);
            helper.assertTrue(CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId).success(),
                    "First export must succeed");

            player.setItemInHand(InteractionHand.MAIN_HAND, bpB);
            helper.assertTrue(CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId).success(),
                    "Overwrite export must succeed");

            String content = Files.readString(BlueprintExporter.resolveExportFile(exportId));
            DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(
                    RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                    JsonParser.parseString(content));
            helper.assertTrue(parsed.result().isPresent(), "Overwritten JSON must parse cleanly without trailing garbage");
            helper.assertTrue(parsed.result().get().size().equals(new BlockPos(3, 4, 3)),
                    "Overwritten JSON must reflect 2nd blueprint size 3x4x3");
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, boxA.controllerPos());
            CR5TestSupport.cleanupBox(level, ctrlB);
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void exportNonOpPermissionDenied(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String exportId = "non_op_denied_t2";
        try {
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            CommandSourceStack nonOp = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position())
                    .withPermission(PermissionSet.NO_PERMISSIONS);
            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), nonOp, "biu blueprint export " + exportId);
            helper.assertFalse(out.success(), "Non-op player must be denied /biu blueprint export");
            helper.assertFalse(Files.exists(BlueprintExporter.resolveExportFile(exportId)),
                    "Denied export must not write any file");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void exportCreatesMissingParentDirs(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        String exportId = "fresh_dir_t2";
        Path exportDir = BlueprintExporter.exportDirectory();
        try {
            CR5TestSupport.deleteDirectoryRecursively(exportDir);
            helper.assertFalse(Files.exists(exportDir), "Export dir must be deleted before test");

            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());
            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);
            helper.assertTrue(out.success(), "Export must recreate missing parent directories");
            helper.assertTrue(Files.isRegularFile(BlueprintExporter.resolveExportFile(exportId)),
                    "Exported JSON file must exist");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    // ------------------------------------------------------------------ RF8 (5)

    public static void clientRotatePayloadInvalidDeltaClamped(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            var ctx = CR5TestSupport.createPayloadContext(player);

            // 1) Non-blueprint / non-packaged item must ignore rotation payload
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, 99), ctx);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, -99), ctx);
            helper.assertFalse(player.getMainHandItem().has(FFRegistry.PREVIEW_ROTATION.get()),
                    "RotatePreviewPayload must NOT attach PREVIEW_ROTATION to non-blueprint/non-packaged items");

            // 2) Imprinted blueprint clamps delta = 99, -99, 0 to single steps in 0..3
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ItemStack bp = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            for (int delta : List.of(99, -99, 0)) {
                int before = PackagedFactoryItem.getRotationSteps(bp);
                RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, delta), ctx);
                int after = PackagedFactoryItem.getRotationSteps(bp);
                int expected = Math.floorMod(before + (delta < 0 ? -1 : 1), 4);
                helper.assertTrue(after >= 0 && after <= 3 && after == expected,
                        "Blueprint delta=" + delta + " must clamp to step in 0..3: expected=" + expected + " got=" + after);
            }

            // 3) Boxed packaged_factory clamps delta = 99, -99, 0 to single steps in 0..3
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            for (int delta : List.of(99, -99, 0)) {
                int before = PackagedFactoryItem.getRotationSteps(boxed);
                RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, delta), ctx);
                int after = PackagedFactoryItem.getRotationSteps(boxed);
                int expected = Math.floorMod(before + (delta < 0 ? -1 : 1), 4);
                helper.assertTrue(after >= 0 && after <= 3 && after == expected,
                        "PackagedFactory delta=" + delta + " must clamp to step in 0..3: expected=" + expected + " got=" + after);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void clientTooltipEmptyBomAndLongBom(GameTestHelper helper) {
        SingleChunkArena.prepare(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        FactoryBlueprintData emptyBom = new FactoryBlueprintData(
                Optional.empty(),
                Optional.of("EmptyBom"),
                new BlockPos(1, 1, 1),
                BlockPos.ZERO,
                BlockPos.ZERO,
                Direction.NORTH,
                BlockPos.ZERO,
                Direction.NORTH,
                List.of(Blocks.AIR.defaultBlockState()),
                List.of(0),
                List.of(),
                CR5TestSupport.IRON_SMELT_RECIPE,
                SealDisplayStyle.MONOCHROME);

        List<Item> distinctItems = List.of(
                Items.STONE, Items.GRANITE, Items.DIORITE, Items.ANDESITE,
                Items.DEEPSLATE, Items.COBBLESTONE, Items.OAK_PLANKS, Items.BIRCH_PLANKS,
                Items.IRON_BLOCK, Items.GOLD_BLOCK, Items.REDSTONE_BLOCK, Items.GLASS);
        List<ResourceCount> longBomList = distinctItems.stream()
                .map(it -> new ResourceCount(ItemResource.of(it), 2L))
                .toList();
        FactoryBlueprintData longBom = new FactoryBlueprintData(
                Optional.empty(),
                Optional.of("LongBom"),
                new BlockPos(1, 1, 1),
                BlockPos.ZERO,
                BlockPos.ZERO,
                Direction.NORTH,
                BlockPos.ZERO,
                Direction.NORTH,
                List.of(Blocks.STONE.defaultBlockState()),
                List.of(0),
                longBomList,
                CR5TestSupport.IRON_SMELT_RECIPE,
                SealDisplayStyle.MONOCHROME);

        TooltipFlag shiftFlag = new TooltipFlag() {
            @Override
            public boolean isAdvanced() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public boolean hasShiftDown() {
                return true;
            }
        };

        List<Component> emptyLines = BlueprintItem.createImprinted(emptyBom)
                .getTooltipLines(Item.TooltipContext.EMPTY, player, shiftFlag);
        helper.assertFalse(CR5TestSupport.containsTranslatableKey(emptyLines, FFLang.TOOLTIP_MORE_ENTRIES),
                "0-BOM tooltip must not emit TOOLTIP_MORE_ENTRIES");

        List<Component> longLines = BlueprintItem.createImprinted(longBom)
                .getTooltipLines(Item.TooltipContext.EMPTY, player, shiftFlag);
        helper.assertTrue(CR5TestSupport.containsTranslatableKey(longLines, FFLang.TOOLTIP_MORE_ENTRIES),
                "12-BOM tooltip with shift must cap at 8 and emit TOOLTIP_MORE_ENTRIES");
        helper.assertTrue(longLines.size() < 20, "Tooltip lines must remain cleanly bounded");
        helper.succeed();
    }

    public static void jadeAssemblerEmptyAndCompleteStates(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            // (a) No blueprint
            CompoundTag tagEmpty = new CompoundTag();
            BlockAccessor accEmpty = CR5TestSupport.createJadeBlockAccessor(
                    level, player, asmPos, level.getBlockState(asmPos), asm, null, false);
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(tagEmpty, accEmpty);
            var decEmpty = CR5TestSupport.decodeAssemblerJade(level.registryAccess(), tagEmpty.get("ff_assembler"));
            helper.assertFalse(decEmpty.hasBlueprint(), "State (a) must report hasBlueprint=false");

            // Toggle to BOX_OUTPUT and insert blueprint -> (b) 0% BOM
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            CompoundTag tagZero = new CompoundTag();
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(tagZero, accEmpty);
            var decZero = CR5TestSupport.decodeAssemblerJade(level.registryAccess(), tagZero.get("ff_assembler"));
            helper.assertTrue(decZero.hasBlueprint() && decZero.suppliedCount() == 0L && !decZero.bomReady(),
                    "State (b) must report 0 supplied");

            // (c) 100% BOM -> produces boxed output in BOX_OUTPUT
            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing cap");
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    cap.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }
            helper.startSequence()
                    .thenExecuteAfter(3, () -> {
                        CompoundTag tagDone = new CompoundTag();
                        FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(tagDone, accEmpty);
                        var decDone = CR5TestSupport.decodeAssemblerJade(
                                level.registryAccess(), tagDone.get("ff_assembler"));
                        helper.assertTrue(decDone.hasBoxedOutput(),
                                "State (c) must distinguish completed boxed output");
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void clientGhostCrossChunkAndBlockedMarkers(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            // Cross-chunk validation (rotated 90° so length 3 along X crosses edgeX)
            BlockPos crossMin = new BlockPos(arena.chunkPos().getMaxBlockX() - 1, arena.baseY() + 1, arena.baseZ() + 2);
            var crossPlan = PackagedFactoryService.planDeploy(crossMin, Rotation.CLOCKWISE_90, data);
            var crossVal = PackagedFactoryService.validateDeploy(level, crossPlan, data.palette());
            helper.assertFalse(crossVal.valid(), "Cross-chunk ghost plan must flag invalid");
            helper.assertTrue(FFLang.CHAT_PACKAGED_CROSS_CHUNK.equals(crossVal.errorKey()),
                    "Expected cross-chunk error key, got " + crossVal.errorKey());

            // Solid block marker validation
            BlockPos clearMin = arena.pos(2, 1, 2);
            BlockPos blocker = clearMin.offset(0, 0, 1);
            arena.setBlock(blocker, Blocks.OBSIDIAN);
            var blockedPlan = PackagedFactoryService.planDeploy(clearMin, Rotation.NONE, data);
            var blockedVal = PackagedFactoryService.validateDeploy(level, blockedPlan, data.palette());
            helper.assertFalse(blockedVal.valid(), "Solid block must flag invalid");
            helper.assertTrue(blocker.equals(blockedVal.errorPos()),
                    "Validation must flag exact blocking BlockPos for red highlight, got " + blockedVal.errorPos());
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void clientSyncReloadUpdatesClientState(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [["C", "I", "O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }]
                }
                """;
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_sync",
                Map.of("data/testpack/freezefactory/multiblocks/sync_plant.json", json))) {
            Identifier id = Identifier.fromNamespaceAndPath("testpack", "sync_plant");
            Optional<FactoryBlueprintData> hydrated =
                    FFServices.multiblocks().orElseThrow().hydrateBlueprint(level.getServer(), id);
            helper.assertTrue(hydrated.isPresent(), "Reloaded definition must hydrate cleanly for sync");

            // Round-trip through STREAM_CODEC used by SyncMultiblocksPayload
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(
                    io.netty.buffer.Unpooled.buffer(), level.registryAccess());
            try {
                dev.jackmeds.freezefactory.network.SyncMultiblocksPayload payload =
                        new dev.jackmeds.freezefactory.network.SyncMultiblocksPayload(Map.of(id, hydrated.get()));
                dev.jackmeds.freezefactory.network.SyncMultiblocksPayload.STREAM_CODEC.encode(buf, payload);
                var decoded = dev.jackmeds.freezefactory.network.SyncMultiblocksPayload.STREAM_CODEC.decode(buf);
                helper.assertTrue(decoded.presets().containsKey(id), "SyncMultiblocksPayload must round-trip cleanly");
            } finally {
                buf.release();
            }
            helper.succeed();
        }
    }

    // ------------------------------------------------------------------ RF9 (2)

    public static void langNoUnsubstitutedKeyStrings(GameTestHelper helper) {
        SingleChunkArena.prepare(helper);
        Language lang = Language.getInstance();
        List<String> keysToCheck = List.of(
                FFLang.ITEM_BLUEPRINT, FFLang.ITEM_BLUEPRINT_IMPRINTED,
                FFLang.ITEM_PACKAGED_FACTORY, FFLang.ITEM_PACKAGED_FACTORY_BOXED,
                FFLang.BLOCK_ASSEMBLER,
                FFLang.TOOLTIP_BLUEPRINT_BLANK_1, FFLang.TOOLTIP_BLUEPRINT_IMPRINTED_1,
                FFLang.TOOLTIP_PACKAGED_FACTORY_EMPTY_1, FFLang.TOOLTIP_PACKAGED_FACTORY_FILLED_1,
                FFLang.TOOLTIP_ASSEMBLER_1,
                FFLang.CHAT_BLUEPRINT_IMPRINTED, FFLang.CHAT_BLUEPRINT_TIER2_REJECTED,
                FFLang.CHAT_BLUEPRINT_BLACKLISTED, FFLang.CHAT_PACKAGED_PACKED,
                FFLang.CHAT_PACKAGED_DEPLOYED, FFLang.CHAT_ASSEMBLER_BUILT_SEALED,
                FFLang.CMD_EXPORT_SUCCESS, FFLang.CMD_EXPORT_NOT_FOUND);
        for (String key : keysToCheck) {
            helper.assertTrue(lang.has(key), "Missing key in Language: " + key);
            String resolved = Component.translatable(key, "1", "2", "3", "4").getString();
            helper.assertFalse(resolved.startsWith("freezefactory.") || resolved.startsWith("tooltip.")
                            || resolved.startsWith("item.freezefactory.") || resolved.startsWith("block.freezefactory."),
                    "Raw key leaked for " + key + " -> " + resolved);
        }
        helper.succeed();
    }

    public static void langAllEnumConstantsLocalized(GameTestHelper helper) {
        SingleChunkArena.prepare(helper);
        Language lang = Language.getInstance();
        for (SealState state : SealState.values()) {
            helper.assertTrue(lang.has(state.translationKey()),
                    "Missing translation for SealState." + state + ": " + state.translationKey());
        }
        for (RejectReason reason : RejectReason.values()) {
            helper.assertTrue(lang.has(reason.translationKey()),
                    "Missing translation for RejectReason." + reason + ": " + reason.translationKey());
        }
        for (SealDisplayStyle style : SealDisplayStyle.values()) {
            helper.assertTrue(lang.has(style.translationKey()),
                    "Missing translation for SealDisplayStyle." + style + ": " + style.translationKey());
        }
        for (AssemblerBlockEntity.Mode mode : AssemblerBlockEntity.Mode.values()) {
            helper.assertTrue(lang.has(mode.translationKey()),
                    "Missing translation for AssemblerBlockEntity.Mode." + mode + ": " + mode.translationKey());
        }
        helper.succeed();
    }
}
