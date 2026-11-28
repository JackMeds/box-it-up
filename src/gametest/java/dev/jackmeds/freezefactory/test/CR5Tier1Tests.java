package dev.jackmeds.freezefactory.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
import dev.jackmeds.freezefactory.api.ResourceChannelRegistry;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.compat.jade.FFJadePlugin;
import dev.jackmeds.freezefactory.compat.kubejs.KubeJSBridge;
import dev.jackmeds.freezefactory.core.AssemblerBlock;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.network.RotatePreviewPayload;
import dev.jackmeds.freezefactory.profiling.MultiRecipeExecutorImpl;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintExporter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import snownee.jade.api.BlockAccessor;

/**
 * CR-5 Tier 1 GameTests: Feature Coverage across RF1–RF9 (41 headless server GameTests).
 */
public final class CR5Tier1Tests {
    private CR5Tier1Tests() {
    }

    // ------------------------------------------------------------------ RF1 (5)

    public static void blueprintCaptureBasic(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);

            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Imprinted blueprint must hold FactoryBlueprintData");
            helper.assertTrue(data.size().equals(new BlockPos(3, 4, 3)),
                    "Expected 3x4x3 size, got " + data.size());
            helper.assertTrue(!data.palette().isEmpty() && data.stateIndices().size() == data.volume(),
                    "Palette and stateIndices must match volume");
            helper.assertTrue(!data.bom().isEmpty() && data.totalBomItems() >= 7L,
                    "BOM must contain all non-air blocks, got " + data.totalBomItems());
            helper.assertTrue(data.recipe().equals(CR5TestSupport.IRON_SMELT_RECIPE),
                    "Blueprint recipe mismatch: " + data.recipe());
            helper.assertTrue(data.displayStyle() == SealDisplayStyle.MONOCHROME,
                    "Blueprint displayStyle mismatch: " + data.displayStyle());

            SealBox after = SealDataAccess.boxByController(level, line.controllerPos()).orElseThrow();
            helper.assertTrue(after.state() == SealState.SEALED, "Controller must remain SEALED after capture");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void blueprintStripInventories(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.OAK_LOG, 64, Items.COAL, 64);
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.OAK_LOG, 64));
            CR5TestSupport.stockChest(level, line.chestPos(), 1, new ItemStack(Items.COAL, 64));
            HopperBlockEntity hopper = (HopperBlockEntity) level.getBlockEntity(line.inHopperPos());
            helper.assertTrue(hopper != null, "Missing hopper");
            hopper.setItem(0, new ItemStack(Items.OAK_LOG, 32));

            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);

            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            for (ResourceCount rc : data.bom()) {
                helper.assertFalse(rc.resource().is(Items.OAK_LOG), "BOM leaked oak_log inventory");
                helper.assertFalse(rc.resource().is(Items.COAL), "BOM leaked coal inventory");
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void blueprintCraftingDuplication(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            ItemStack blank = new ItemStack(FFRegistry.BLUEPRINT.get());

            List<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
            grid.set(0, imprinted.copy());
            grid.set(1, blank);
            CraftingInput input = CraftingInput.of(3, 3, grid);

            Optional<RecipeHolder<CraftingRecipe>> found = level.getServer().getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, level);
            helper.assertTrue(found.isPresent(), "Expected blueprint_duplicate recipe to match");
            CraftingRecipe recipe = found.get().value();
            ItemStack output = recipe.assemble(input);
            helper.assertTrue(output.getCount() == 2, "Expected 2 duplicated blueprints, got " + output.getCount());
            helper.assertTrue(BlueprintItem.isImprinted(output), "Duplicated output must be imprinted");
            helper.assertTrue(
                    BlueprintItem.getBlueprintData(imprinted).equals(BlueprintItem.getBlueprintData(output)),
                    "Duplicated FactoryBlueprintData must equal original");
            for (ItemStack rem : recipe.getRemainingItems(input)) {
                helper.assertTrue(rem.isEmpty(), "Expected empty remaining items after duplication, got " + rem);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void blueprintManualMatchSealNorth(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);

            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(line.controllerPos());
            helper.assertTrue(ctrl != null, "Missing controller");
            ctrl.unsealForBenchmark(level);
            helper.assertTrue(SealDataAccess.boxByController(level, line.controllerPos()).isEmpty(),
                    "Controller must be unsealed before manual match");

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            SealBox sealed = SealDataAccess.boxByController(level, line.controllerPos()).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "Manual match must transition directly to SEALED, got " + sealed);
            helper.assertTrue(sealed.samplingProgressPermille() == 1000,
                    "Direct blueprint seal must set progress=1000");
            helper.assertTrue(sealed.activeRecipe().isPresent(), "SEALED box must carry active recipe");
            helper.assertTrue(FFServices.query().isFrozen(level, line.furnacePos()),
                    "Furnace inside matched box must be frozen");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void blueprintManualMatchRotated90180270(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        BlockPos rotCtrlPos = null;
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            for (Rotation rot : List.of(Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90)) {
                CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);
                BlockPos worldMin = arena.pos(2, 1, 2);
                CR5TestSupport.buildFromBlueprintData(level, data, worldMin, rot);
                rotCtrlPos = worldMin.offset(
                        FactoryBlueprintData.rotateOffset(data.controllerOffset(), data.size(), rot));

                player.setItemInHand(InteractionHand.MAIN_HAND, imprinted.copy());
                CR5TestSupport.useBlockAt(helper, rotCtrlPos, player);

                SealBox sealed = SealDataAccess.boxByController(level, rotCtrlPos).orElse(null);
                helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                        "Rotation " + rot + " failed manual match seal, got " + sealed);
                CR5TestSupport.cleanupBox(level, rotCtrlPos);
                rotCtrlPos = null;
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (rotCtrlPos != null) {
                CR5TestSupport.cleanupBox(level, rotCtrlPos);
            }
        }
    }

    // ------------------------------------------------------------------ RF2 (5)

    public static void antiexploitTier1VanillaMachines(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrlPos = arena.pos(1, 1, 1);
        BlockPos inPos = arena.pos(1, 2, 1);
        BlockPos outPos = arena.pos(4, 1, 3);
        try {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.EAST);
            arena.placePort(outPos, false, Direction.WEST);
            arena.setBlock(arena.pos(2, 1, 1), Blocks.FURNACE);
            arena.setBlock(arena.pos(3, 1, 1), Blocks.BLAST_FURNACE);
            arena.setBlock(arena.pos(2, 1, 2), Blocks.SMOKER);
            arena.placeHopper(arena.pos(3, 1, 2), Direction.DOWN);
            arena.setBlock(arena.pos(2, 1, 3), Blocks.CRAFTER);
            arena.setBlock(arena.pos(3, 1, 3), Blocks.CHEST);
            arena.setBlock(arena.pos(4, 1, 1), Blocks.BARREL);
            arena.setBlock(arena.pos(4, 0, 2), Blocks.STONE);
            arena.setBlock(arena.pos(4, 1, 2), Blocks.REDSTONE_WIRE);

            CR5TestSupport.stockFurnace(level, arena.pos(2, 1, 1), Items.RAW_IRON, 16, Items.COAL, 16);
            CR5TestSupport.stockChest(level, arena.pos(3, 1, 3), 0, new ItemStack(Items.DIAMOND, 32));

            CR5TestSupport.sealController(helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrlPos, player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Tier 1 vanilla machines must capture cleanly");
            for (ResourceCount rc : data.bom()) {
                helper.assertFalse(rc.resource().is(Items.DIAMOND), "Chest contents must be stripped");
                helper.assertFalse(rc.resource().is(Items.RAW_IRON), "Furnace contents must be stripped");
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void antiexploitTier2CustomComponentRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "CustomUpgradedChest");
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack blank = new ItemStack(FFRegistry.BLUEPRINT.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, blank);
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Tier 2 custom BE must reject blueprint imprinting");
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_TIER2_REJECTED),
                    "Expected CHAT_BLUEPRINT_TIER2_REJECTED message with packaged_factory prompt, got " + captured);
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(line.controllerPos());
            helper.assertTrue(ctrl != null && ctrl.getRejectMarkers().contains(line.chestPos()),
                    "Reject markers must highlight offending chest position");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitBlacklistTagRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        BlockPos tablePos = arena.pos(2, 2, 3);
        BlockPos outPos = arena.pos(2, 2, 4);
        try {
            arena.setBlock(outPos, Blocks.AIR);
            arena.setBlock(minBox.outputPortPos(), Blocks.AIR);
            arena.placePort(outPos, false, Direction.NORTH);
            arena.setBlock(tablePos, Blocks.ENCHANTING_TABLE);

            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Blacklisted enchanting_table must reject blueprint capture");
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_BLACKLISTED),
                    "Expected CHAT_BLUEPRINT_BLACKLISTED message, got " + captured);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void antiexploitWhitelistOverrideAllows(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String whitelistTagJson = """
                {
                  "replace": false,
                  "values": [
                    "minecraft:chest"
                  ]
                }
                """;
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_test_whitelist",
                Map.of("data/freezefactory/tags/block/blueprint_whitelist.json", whitelistTagJson))) {
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "WhitelistedCustomChest");
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            helper.assertTrue(BlueprintItem.isImprinted(imprinted),
                    "Whitelist tag override must allow Tier 2 chest capture");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitTier1TransientFurnaceBurnIgnored(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.RAW_IRON, 16, Items.COAL, 16);

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    try {
                        FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
                        helper.assertTrue(furnace != null, "Missing furnace");
                        CompoundTag tag = furnace.saveWithoutMetadata(level.registryAccess());
                        helper.assertTrue(tag.getIntOr("lit_time_remaining", 0) > 0,
                                "Furnace must have active lit_time_remaining transient tag");

                        CR5TestSupport.sealController(helper, level, line.controllerPos(),
                                CR5TestSupport.IRON_SMELT_RECIPE);
                        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                        ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(
                                helper, line.controllerPos(), player);
                        helper.assertTrue(BlueprintItem.isImprinted(imprinted),
                                "Transient burn tags must be normalized and allowed in Tier 1");
                    } finally {
                        CR5TestSupport.cleanupBox(level, line.controllerPos());
                    }
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ RF3 (5)

    public static void packagedPackLossless(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.IRON_ORE, 32, Items.COAL, 8);
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "VaultChest");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.DIAMOND, 10));
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.RAW_IRON, 5);

            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);

            helper.assertTrue(level.getBlockState(line.controllerPos()).isAir(), "Controller must be removed");
            helper.assertTrue(level.getBlockState(line.furnacePos()).isAir(), "Furnace must be removed");
            helper.assertTrue(level.getBlockState(line.chestPos()).isAir(), "Chest must be removed");
            helper.assertTrue(SealDataAccess.boxByController(level, line.controllerPos()).isEmpty(),
                    "SealDataAccess must be removed on pack");

            AABB boxAabb = line.box().toWorldAABB().inflate(1.0);
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, boxAabb);
            helper.assertTrue(drops.isEmpty(), "Packing must produce 0 dropped ItemEntities, got " + drops);

            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Boxed item missing PackagedFactoryData");
            helper.assertTrue(!data.blockEntities().isEmpty(), "Boxed item must preserve BE tags");
            helper.assertTrue(!data.inputPortBuffer().isEmpty(), "Boxed item must preserve input port buffer");
            helper.assertTrue(data.recipe().equals(CR5TestSupport.IRON_SMELT_RECIPE), "Recipe mismatch");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void packagedDeployInPlaceSealed(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        BlockPos deployedCtrl = null;
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");

            BlockPos deployOrigin = arena.pos(2, 1, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, deployOrigin, player);

            helper.assertTrue(player.getMainHandItem().isEmpty(), "Filled packaged_factory must be consumed on deploy");
            deployedCtrl = deployOrigin.offset(data.controllerOffset());
            SealBox deployed = SealDataAccess.boxByController(level, deployedCtrl).orElse(null);
            helper.assertTrue(deployed != null && deployed.state() == SealState.SEALED,
                    "Deployed factory must immediately enter SEALED, got " + deployed);
            ControllerBlockEntity ctrlBe = (ControllerBlockEntity) level.getBlockEntity(deployedCtrl);
            helper.assertTrue(ctrlBe != null && ctrlBe.isOwned(), "Deployed controller must be owned");
            helper.assertTrue(FFServices.query().isFrozen(level, deployOrigin.offset(
                    line.furnacePos().subtract(line.box().minPos()))), "Furnace must be frozen immediately");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
        }
    }

    public static void packagedLosslessBeAndPortBuffers(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        BlockPos deployedCtrl = null;
        try {
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.IRON_ORE, 32, Items.COAL, 8);
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "LosslessVault");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.DIAMOND, 10));
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.RAW_IRON, 12);

            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");

            BlockPos minOff = line.box().minPos();
            BlockPos furnaceRel = line.furnacePos().subtract(minOff);
            BlockPos chestRel = line.chestPos().subtract(minOff);
            BlockPos inPortRel = line.inputPortPos().subtract(minOff);

            BlockPos targetOrigin = arena.pos(3, 1, 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, targetOrigin, player);

            deployedCtrl = targetOrigin.offset(data.controllerOffset());
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, deployedCtrl, player);

            helper.assertTrue(SealDataAccess.boxByController(level, deployedCtrl).isEmpty(),
                    "Sneak+Right-Click should unseal deployed factory");

            FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(targetOrigin.offset(furnaceRel));
            helper.assertTrue(furnace != null, "Missing restored furnace");
            helper.assertTrue(furnace.getItem(0).is(Items.IRON_ORE) && furnace.getItem(0).getCount() == 32,
                    "Furnace iron_ore count mismatch: " + furnace.getItem(0));
            helper.assertTrue(furnace.getItem(1).is(Items.COAL) && furnace.getItem(1).getCount() == 8,
                    "Furnace coal count mismatch: " + furnace.getItem(1));

            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(targetOrigin.offset(chestRel));
            helper.assertTrue(chest != null && chest.getCustomName() != null
                    && "LosslessVault".equals(chest.getCustomName().getString()),
                    "Custom chest name not preserved");
            helper.assertTrue(SingleChunkArena.countItem(chest, Items.DIAMOND) == 10,
                    "Chest diamond count mismatch");

            ResourceHandler<ItemResource> inBuf = level.getCapability(
                    Capabilities.Item.BLOCK, targetOrigin.offset(inPortRel), null);
            helper.assertTrue(inBuf != null && SingleChunkArena.countHandlerItem(inBuf, Items.RAW_IRON) == 12L,
                    "Input port buffer raw_iron count mismatch");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
        }
    }

    public static void packagedRotate4Ways(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // Asymmetric 3x2x2 box: ctrl (0,0,0), inPort (2,0,0) facing WEST, outPort (0,1,1) facing NORTH
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPort = arena.pos(4, 1, 2);
        BlockPos outPort = arena.pos(2, 2, 3);
        BlockPos deployedCtrl = null;
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.WEST);
            arena.placePort(outPort, false, Direction.NORTH);
            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, ctrl, player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");

            for (int step = 0; step < 4; step++) {
                CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);
                ItemStack copy = boxed.copy();
                PackagedFactoryItem.setRotationSteps(copy, step);
                Rotation rot = PackagedFactoryItem.getRotation(copy);

                BlockPos origin = arena.pos(2, 1, 2);
                player.setItemInHand(InteractionHand.MAIN_HAND, copy);
                CR5TestSupport.useBlockTopFace(helper, origin, player);

                deployedCtrl = origin.offset(
                        FactoryBlueprintData.rotateOffset(data.controllerOffset(), data.size(), rot));
                SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl).orElse(null);
                helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                        "Failed deploy at rotation step " + step);

                BlockPos expectedRotSize = FactoryBlueprintData.rotatedSize(data.size(), rot);
                helper.assertTrue(sealed.sizeX() == expectedRotSize.getX()
                                && sealed.sizeY() == expectedRotSize.getY()
                                && sealed.sizeZ() == expectedRotSize.getZ(),
                        "Rotated AABB size mismatch at step " + step);

                BlockState inState = level.getBlockState(sealed.inputPortPos());
                helper.assertTrue(inState.getValue(PortBlock.FACING) == rot.rotate(Direction.WEST),
                        "Input port facing mismatch at step " + step);
                CR5TestSupport.cleanupBox(level, deployedCtrl);
                deployedCtrl = null;
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
        }
    }

    public static void packagedPackBypassesTier2Restriction(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        BlockPos deployedCtrl = null;
        try {
            // Add blueprint-blacklisted enchanting_table + Tier 2 named chest inside box
            arena.setBlock(arena.pos(2, 2, 2), Blocks.ENCHANTING_TABLE);
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "Tier2Protected");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.EMERALD, 16));
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            // Blueprint capture must fail
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);
            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Blueprint capture must reject blacklisted/Tier2 box");

            // Empty packaged_factory packs losslessly and redeploys into SEALED
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");
            BlockPos deployOrigin = arena.pos(2, 1, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, deployOrigin, player);

            deployedCtrl = deployOrigin.offset(data.controllerOffset());
            SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "Redeployed Tier 2 box must be SEALED");
            helper.assertTrue(level.getBlockState(arena.pos(2, 2, 2)).is(Blocks.ENCHANTING_TABLE),
                    "Blacklisted enchanting_table must be restored 1:1");
            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(line.chestPos());
            helper.assertTrue(chest != null && chest.getCustomName() != null
                    && "Tier2Protected".equals(chest.getCustomName().getString())
                    && SingleChunkArena.countItem(chest, Items.EMERALD) == 16,
                    "Custom chest data must be preserved 1:1");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
        }
    }

    // ------------------------------------------------------------------ RF4 (6)

    public static void assemblerInsertAndRetrieveBlueprint(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            BlockPos asmPos = arena.pos(5, 1, 5);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing AssemblerBlockEntity");

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Imprinted blueprint must be consumed from hand");
            helper.assertTrue(asm.hasBlueprint(), "Assembler must hold blueprint");

            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertFalse(asm.hasBlueprint(), "Sneak+RC must remove blueprint from Assembler");
            helper.assertTrue(BlueprintItem.isImprinted(player.getMainHandItem())
                            && BlueprintItem.getBlueprintData(player.getMainHandItem())
                            .equals(BlueprintItem.getBlueprintData(imprinted)),
                    "Retrieved blueprint must equal inserted blueprint");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void assemblerSmartWhitelistPullsOnlyBom(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // 1 controller, 1 input_port, 1 output_port, 1 furnace, 2 hoppers
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPort = arena.pos(2, 2, 2);
        BlockPos outPort = arena.pos(3, 1, 3);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.EAST);
            arena.placePort(outPort, false, Direction.WEST);
            arena.setBlock(arena.pos(3, 1, 2), Blocks.FURNACE);
            arena.placeHopper(arena.pos(2, 1, 3), Direction.EAST);
            arena.placeHopper(arena.pos(3, 2, 2), Direction.DOWN);

            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrl, player);
            CR5TestSupport.cleanupBox(level, ctrl);

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing Assembler item capability");
            for (int slot = 0; slot < cap.size(); slot++) {
                helper.assertFalse(cap.isValid(slot, ItemResource.of(Items.DIRT)),
                        "Dirt must never be valid in Assembler BOM handler");
            }
            try (Transaction tx = Transaction.openRoot()) {
                int dirtInserted = cap.insert(ItemResource.of(Items.DIRT), 1, tx);
                helper.assertTrue(dirtInserted == 0, "Non-BOM dirt insert must return 0");
                int hoppersInserted = cap.insert(ItemResource.of(Items.HOPPER), 2, tx);
                helper.assertTrue(hoppersInserted == 2, "Expected 2 hoppers accepted, got " + hoppersInserted);
                int thirdHopper = cap.insert(ItemResource.of(Items.HOPPER), 1, tx);
                helper.assertTrue(thirdHopper == 0, "3rd hopper beyond BOM must be rejected");
                tx.commit();
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    public static void assemblerDeployInPlaceMode(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        BlockPos builtCtrlPos = null;
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");

            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            BlockPos asmPos = arena.pos(5, 1, 8);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler BE");
            helper.assertTrue(asm.getMode() == AssemblerBlockEntity.Mode.DEPLOY_IN_PLACE,
                    "Default mode must be DEPLOY_IN_PLACE");

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    int ins = cap.insert(rc.resource(), (int) rc.count(), tx);
                    helper.assertTrue(ins == rc.count(), "Expected full BOM insert for " + rc.resource());
                }
                tx.commit();
            }

            AssemblerBlockEntity.PlacementPlan plan =
                    AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, data);
            builtCtrlPos = plan.candidateBox().controllerPos();
            final BlockPos finalBuiltCtrl = builtCtrlPos;

            helper.startSequence()
                    .thenExecuteAfter(3, () -> {
                        try {
                            SealBox built = SealDataAccess.boxByController(level, finalBuiltCtrl).orElse(null);
                            helper.assertTrue(built != null && built.state() == SealState.SEALED,
                                    "Assembler DEPLOY_IN_PLACE must build and SEAL box, got " + built);
                            ControllerBlockEntity ctrlBe = (ControllerBlockEntity) level.getBlockEntity(finalBuiltCtrl);
                            helper.assertTrue(ctrlBe != null && ctrlBe.isOwned(), "Built box must be owned");
                            helper.assertTrue(asm.getBufferedCounts().isEmpty(), "BOM buffer must be empty after deploy");
                        } finally {
                            CR5TestSupport.cleanupBox(level, finalBuiltCtrl);
                        }
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (builtCtrlPos != null) {
                CR5TestSupport.cleanupBox(level, builtCtrlPos);
            }
        }
    }

    public static void assemblerWrenchToggleToBoxOutput(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos asmPos = arena.pos(4, 1, 4);
        arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
        AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
        helper.assertTrue(asm != null, "Missing assembler");

        List<Component> captured = new ArrayList<>();
        ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
        CR5TestSupport.useBlockAt(helper, asmPos, player);

        helper.assertTrue(asm.getMode() == AssemblerBlockEntity.Mode.BOX_OUTPUT,
                "Expected mode toggled to BOX_OUTPUT, got " + asm.getMode());
        helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_ASSEMBLER_MODE_CHANGED),
                "Expected CHAT_ASSEMBLER_MODE_CHANGED overlay message, got " + captured);
        helper.assertFalse(FFServices.silent().isExempt(level, asmPos),
                "Sneak+RC wrench on Assembler must NOT toggle silent exemption");
        helper.succeed();
    }

    public static void assemblerBoxOutputProducesPackagedFactory(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            BlockPos asmPos = arena.pos(5, 1, 8);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            // Toggle to BOX_OUTPUT first
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertTrue(asm.getMode() == AssemblerBlockEntity.Mode.BOX_OUTPUT, "Must be BOX_OUTPUT");

            player.setShiftKeyDown(false);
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
                    .thenExecuteAfter(3, () -> {
                        helper.assertTrue(asm.hasBoxedOutput(), "Assembler BOX_OUTPUT must produce packaged_factory");
                        ItemStack out = asm.getOutputStack();
                        helper.assertTrue(PackagedFactoryItem.isBoxed(out), "Output must be boxed packaged_factory");
                        PackagedFactoryData packed = PackagedFactoryItem.getFactoryData(out);
                        helper.assertTrue(packed != null && packed.size().equals(data.size())
                                && packed.recipe().equals(data.recipe()), "Boxed output data mismatch");

                        AssemblerBlockEntity.PlacementPlan plan =
                                AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, data);
                        helper.assertTrue(level.getBlockState(plan.candidateBox().controllerPos()).isAir(),
                                "BOX_OUTPUT must NOT place blocks in world");

                        try (Transaction tx = Transaction.openRoot()) {
                            int extracted = cap.extract(0, ItemResource.of(out), 1, tx);
                            helper.assertTrue(extracted == 1, "Boxed output must be extractable via slot 0");
                            tx.commit();
                        }
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void assemblerExemptFromSilentOpt(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        CR5TestSupport.enableSilentFast();
        ServerLevel level = arena.level();
        BlockPos asmPos = arena.pos(4, 1, 4);
        arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());

        helper.startSequence()
                .thenExecuteAfter(50, () -> {
                    helper.assertFalse(FFServices.silent().isSilentFrozen(level, asmPos),
                            "Assembler must never be frozen by SilentOptManager");
                    helper.assertTrue(FFServices.silent().inspect(level, asmPos).isEmpty(),
                            "Assembler must not be tracked as a silent node");
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ RF5 (6)

    public static void datapackLoadExactBlockIds(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [
                    ["CF", "IO"]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "F": "minecraft:furnace",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 2}],
                      "ticks": 20
                    }
                  ],
                  "default_display_style": "frost",
                  "allow_unseal_to_blocks": true
                }
                """;
        // Notice: pattern above has 1 layer of 2 strings? Wait: JSON above had [["CF", "IO"]] -> 1 layer, 2 rows of 2 chars!
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_exact",
                Map.of("data/testpack/freezefactory/multiblocks/smelter.json", json))) {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.setBlock(arena.pos(3, 1, 2), Blocks.FURNACE);
            arena.placePort(arena.pos(2, 1, 3), true, Direction.NORTH);
            arena.placePort(arena.pos(3, 1, 3), false, Direction.NORTH);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);

            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "Datapack exact-ID multiblock must immediately enter SEALED, got " + sealed);
            helper.assertTrue(sealed.displayStyle() == SealDisplayStyle.FROST_SHELL,
                    "Expected FROST_SHELL display style, got " + sealed.displayStyle());
            helper.assertTrue(sealed.activeRecipe().isPresent()
                    && sealed.activeRecipe().get().outputs().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L) == 2L,
                    "Expected server recipe output=2 iron_ingot");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void datapackTagAndStatePredicateKey(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String valid3dJson = """
                {
                  "pattern": [
                    ["CP", "IO"],
                    ["PF", "  "]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "P": "#minecraft:planks",
                    "F": {"block": "minecraft:furnace", "properties": {"facing": "south"}},
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [
                    {
                      "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                      "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ],
                  "default_display_style": "monochrome",
                  "allow_unseal_to_blocks": true
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_tag_pred",
                Map.of("data/testpack/freezefactory/multiblocks/tag_smelter.json", valid3dJson))) {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.setBlock(arena.pos(3, 1, 2), Blocks.OAK_PLANKS);
            arena.placePort(arena.pos(2, 1, 3), true, Direction.NORTH);
            arena.placePort(arena.pos(3, 1, 3), false, Direction.NORTH);
            arena.setBlock(arena.pos(2, 2, 2), Blocks.BIRCH_PLANKS);
            arena.setBlock(arena.pos(3, 2, 2), Blocks.FURNACE.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);

            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                    "Tag + StatePropertiesPredicate multiblock must seal immediately, got " + sealed);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void datapack4WayRotationMatching(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [
                    ["CF", "I "],
                    ["O ", "  "]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "F": {"block": "minecraft:furnace", "properties": {"facing": "east"}},
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [
                    {
                      "inputs": [{"resource": {"id": "minecraft:raw_iron"}, "count": 1}],
                      "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(4, 1, 4);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_rot",
                Map.of("data/testpack/freezefactory/multiblocks/rot_smelter.json", json))) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            for (Rotation rot : List.of(Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90)) {
                CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 6);
                BlockPos size = new BlockPos(2, 2, 2);
                // Canonical offsets: C=(0,0,0), F=(1,0,0), I=(0,0,1), O=(0,1,0)
                BlockPos worldMin = ctrlPos.subtract(FactoryBlueprintData.rotateOffset(new BlockPos(0, 0, 0), size, rot));
                arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
                BlockPos fPos = worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(1, 0, 0), size, rot));
                BlockState fState = Blocks.FURNACE.defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                        .rotate(level, fPos, rot);
                arena.setBlock(fPos, fState);
                arena.placePort(worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(0, 0, 1), size, rot)),
                        true, rot.rotate(Direction.NORTH));
                arena.placePort(worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(0, 1, 0), size, rot)),
                        false, rot.rotate(Direction.DOWN));

                CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElse(null);
                helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                        "Datapack rotation " + rot + " failed to match/seal, got " + sealed);
                CR5TestSupport.cleanupBox(level, ctrlPos);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void datapackHotReloadUpdatesDefinitions(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String v1 = """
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
                  }],
                  "default_display_style": "monochrome"
                }
                """;
        String v2 = """
                {
                  "pattern": [["C", "I", "O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [{"resource": {"id": "minecraft:raw_gold"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:gold_ingot"}, "count": 3}],
                    "ticks": 20
                  }],
                  "default_display_style": "frost"
                }
                """;
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try (CR5TestSupport.TempDatapack dp = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_reload",
                Map.of("data/testpack/freezefactory/multiblocks/evolving_v1.json", v1))) {
            var service = FFServices.multiblocks().orElseThrow();
            Identifier v1Id = Identifier.fromNamespaceAndPath("testpack", "evolving_v1");
            Identifier v2Id = Identifier.fromNamespaceAndPath("testpack", "evolving_v2");
            helper.assertTrue(service.getDefinition(level.getServer(), v1Id).isPresent(), "v1 must be loaded");

            dp.updateFilesAndReload(
                    Map.of("data/testpack/freezefactory/multiblocks/evolving_v2.json", v2),
                    List.of("data/testpack/freezefactory/multiblocks/evolving_v1.json"));

            helper.assertTrue(service.getDefinition(level.getServer(), v1Id).isEmpty(), "v1 must be removed after reload");
            helper.assertTrue(service.getDefinition(level.getServer(), v2Id).isPresent(), "v2 must be loaded after reload");

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
            SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED
                    && sealed.displayStyle() == SealDisplayStyle.FROST_SHELL,
                    "Hot-reloaded v2 definition must seal with frost style, got " + sealed);
            helper.assertTrue(sealed.activeRecipe().isPresent()
                    && sealed.activeRecipe().get().outputs().getOrDefault(ItemResource.of(Items.GOLD_INGOT), 0L) == 3L,
                    "Hot-reloaded v2 recipe must be active");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void datapackAllowUnsealFalseBlocksUnseal(GameTestHelper helper) {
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
                  }],
                  "allow_unseal_to_blocks": false
                }
                """;
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_lock",
                Map.of("data/testpack/freezefactory/multiblocks/locked.json", json))) {
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);

            SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED, "Box must be SEALED");

            player.setShiftKeyDown(true);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);

            SealBox stillSealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElse(null);
            helper.assertTrue(stillSealed != null && stillSealed.state() == SealState.SEALED,
                    "Box must stay SEALED when allow_unseal_to_blocks == false");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_UNSEAL_DISALLOWED),
                    "Expected CHAT_UNSEAL_DISALLOWED message, got " + captured);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void datapackTier3OverridesBlueprintTamper(GameTestHelper helper) {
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
                    "inputs": [{"resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                    "ticks": 20
                  }],
                  "default_display_style": "barrier",
                  "allow_unseal_to_blocks": false
                }
                """;
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_tier3",
                Map.of("data/testpack/freezefactory/multiblocks/tier3_plant.json", json))) {
            Identifier presetId = Identifier.fromNamespaceAndPath("testpack", "tier3_plant");
            FactoryBlueprintData hydrated = FFServices.multiblocks().orElseThrow()
                    .hydrateBlueprint(level.getServer(), presetId).orElseThrow();
            Recipe tamperedRecipe = new Recipe(
                    Map.of(ItemResource.of(Items.DIRT), 1L),
                    Map.of(ItemResource.of(Items.DIAMOND_BLOCK), 64L),
                    1L);
            FactoryBlueprintData tampered = new FactoryBlueprintData(
                    Optional.of(presetId),
                    Optional.of("Tampered"),
                    hydrated.size(),
                    hydrated.controllerOffset(),
                    hydrated.inputPortOffset(),
                    hydrated.inputPortFacing(),
                    hydrated.outputPortOffset(),
                    hydrated.outputPortFacing(),
                    hydrated.palette(),
                    hydrated.stateIndices(),
                    hydrated.bom(),
                    tamperedRecipe,
                    SealDisplayStyle.MONOCHROME);
            ItemStack tamperedStack = BlueprintItem.createImprinted(tampered);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, tamperedStack);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);

            SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElse(null);
            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED, "Tier 3 preset must seal");
            Recipe active = sealed.activeRecipe().orElseThrow();
            helper.assertFalse(active.outputs().containsKey(ItemResource.of(Items.DIAMOND_BLOCK)),
                    "Tampered client recipe must be overridden by server datapack");
            helper.assertTrue(active.outputs().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L) == 1L,
                    "Server datapack iron_ingot recipe must be active");
            helper.assertTrue(sealed.displayStyle() == SealDisplayStyle.BARRIER_FORCEFIELD,
                    "Server displayStyle must override tampered blueprint style");
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(minBox.controllerPos());
            helper.assertTrue(ctrl != null && !ctrl.canUnsealToBlocks(level),
                    "Server allow_unseal_to_blocks=false policy must be enforced");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    // ------------------------------------------------------------------ RF6 (5)

    public static void multirecipeSwitchesOnAvailableInput(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);

        var recipeA = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("iron"),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 1L)),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 1L)),
                20L,
                Map.of());
        var recipeB = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("gold"),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.GOLD_ORE), 1L)),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.GOLD_INGOT), 1L)),
                20L,
                Map.of());

        MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(List.of(recipeA, recipeB));
        arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.GOLD_ORE, 4);

        long gt = 0L;
        for (int i = 0; i < 4; i++) {
            gt += FFConfig.pollTicks();
            exec.tickPoll(level, minBox.box(), gt);
        }

        int goldOut = arena.extractCapability(minBox.outputPortPos(), Direction.SOUTH, Items.GOLD_INGOT, 64);
        helper.assertTrue(goldOut == 4, "Expected 4 gold_ingot produced when Recipe A is starved, got " + goldOut);
        helper.assertTrue(exec.completedCycles(0) == 0L && exec.completedCycles(1) == 4L,
                "Expected cycles=(0,4), got (" + exec.completedCycles(0) + "," + exec.completedCycles(1) + ")");
        helper.succeed();
    }

    public static void multirecipePriorityAndDeterministicRoundrobin(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox box1 = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        CR5TestSupport.MinimalBox box2 = CR5TestSupport.buildMinimal1x1x3(arena, 5, 1, 1);

        var recipeA = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("iron"),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 1L)),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 1L)),
                20L,
                Map.of());
        var recipeB = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("gold"),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.GOLD_ORE), 1L)),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.GOLD_INGOT), 1L)),
                20L,
                Map.of());

        MultiRecipeExecutorImpl exec1 = new MultiRecipeExecutorImpl(List.of(recipeA, recipeB));
        MultiRecipeExecutorImpl exec2 = new MultiRecipeExecutorImpl(List.of(recipeA, recipeB));

        arena.insertCapability(box1.inputPortPos(), Direction.UP, Items.IRON_ORE, 10);
        arena.insertCapability(box1.inputPortPos(), Direction.UP, Items.GOLD_ORE, 10);
        arena.insertCapability(box2.inputPortPos(), Direction.UP, Items.IRON_ORE, 10);
        arena.insertCapability(box2.inputPortPos(), Direction.UP, Items.GOLD_ORE, 10);

        long gt = 0L;
        for (int i = 0; i < 6; i++) {
            gt += FFConfig.pollTicks();
            exec1.tickPoll(level, box1.box(), gt);
            exec2.tickPoll(level, box2.box(), gt);
        }

        helper.assertTrue(exec1.completedCycles(0) > 0 && exec1.completedCycles(1) > 0,
                "Both recipes must execute positive cycles, got ("
                        + exec1.completedCycles(0) + "," + exec1.completedCycles(1) + ")");
        helper.assertTrue(exec1.completedCycles(0) == exec2.completedCycles(0)
                        && exec1.completedCycles(1) == exec2.completedCycles(1),
                "Two identical runs must produce identical cycle counts");
        helper.assertTrue(exec1.consumedTotals().equals(exec1.producedTotals()) == false
                && exec1.consumedTotals().getOrDefault(ItemResource.of(Items.IRON_ORE), 0L)
                        .equals(exec1.producedTotals().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L)),
                "Strict 1:1 conservation violated for iron");
        helper.assertTrue(exec1.consumedTotals().getOrDefault(ItemResource.of(Items.GOLD_ORE), 0L)
                .equals(exec1.producedTotals().getOrDefault(ItemResource.of(Items.GOLD_INGOT), 0L)),
                "Strict 1:1 conservation violated for gold");
        helper.succeed();
    }

    public static void multirecipeAtomicTransactionConservation(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);

        var recipe = new MultiblockDefinition.MultiRecipeEntry(
                Optional.of("double_iron"),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 2L)),
                List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 2L)),
                20L,
                Map.of());
        MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(List.of(recipe));
        // Only 1 iron_ore when 2 is required -> atomic rollback
        arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.IRON_ORE, 1);

        long gt = FFConfig.pollTicks();
        boolean committed = exec.tickPoll(level, minBox.box(), gt);
        helper.assertFalse(committed, "Partial input must not commit transaction");

        ResourceHandler<ItemResource> inBuf = level.getCapability(Capabilities.Item.BLOCK, minBox.inputPortPos(), null);
        ResourceHandler<ItemResource> outBuf = level.getCapability(Capabilities.Item.BLOCK, minBox.outputPortPos(), null);
        helper.assertTrue(inBuf != null && SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE) == 1L,
                "Partial input must remain unconsumed after rollback");
        helper.assertTrue(outBuf != null && SingleChunkArena.countHandlerItem(outBuf, Items.IRON_INGOT) == 0L,
                "Zero partial outputs may be created on rollback");
        helper.succeed();
    }

    public static void channelRegistryItemChannelActive(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos portPos = arena.pos(2, 1, 2);
        arena.placePort(portPos, true, Direction.NORTH);

        Optional<ResourceChannelRegistry.ChannelHandler<ItemResource>> opt =
                ResourceChannelRegistry.get(ResourceChannelRegistry.ITEM_CHANNEL_ID, ItemResource.class);
        helper.assertTrue(opt.isPresent() && opt.get().isActive(),
                "freezefactory:item channel must be registered and active");
        var handler = opt.get();

        try (Transaction tx = Transaction.openRoot()) {
            long inserted = handler.insert(level, portPos, Direction.UP, ItemResource.of(Items.IRON_ORE), 4L, tx);
            helper.assertTrue(inserted == 4L, "Expected 4 inserted via ITEM_CHANNEL, got " + inserted);
            long extracted = handler.extract(level, portPos, Direction.UP, ItemResource.of(Items.IRON_ORE), 2L, tx);
            helper.assertTrue(extracted == 2L, "Expected 2 extracted via ITEM_CHANNEL, got " + extracted);
            tx.commit();
        }
        ResourceHandler<ItemResource> buf = level.getCapability(Capabilities.Item.BLOCK, portPos, null);
        helper.assertTrue(buf != null && SingleChunkArena.countHandlerItem(buf, Items.IRON_ORE) == 2L,
                "Expected 2 iron_ore remaining after committed channel IO");
        helper.succeed();
    }

    public static void channelRegistryReservedFluidEnergySchema(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:reserved_channels",
                  "pattern": [["C", "I", "O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [{
                    "inputs": [
                      {"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1},
                      {"type": "freezefactory:fluid", "count": 100},
                      {"type": "freezefactory:energy", "count": 500}
                    ],
                    "outputs": [
                      {"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}
                    ],
                    "ticks": 20
                  }],
                  "extra_channels": {
                    "freezefactory:fluid": {"max_mb_per_tick": 1000},
                    "freezefactory:energy": {"max_fe_per_tick": 4096}
                  }
                }
                """;
        JsonElement el = JsonParser.parseString(json);
        DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(
                RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()), el);
        helper.assertTrue(parsed.result().isPresent(),
                "Reserved fluid/energy schema must parse cleanly: " + parsed.error());
        MultiblockDefinition def = parsed.result().get();
        helper.assertTrue(def.extraChannels().containsKey(ResourceChannelRegistry.FLUID_CHANNEL_ID)
                && def.extraChannels().containsKey(ResourceChannelRegistry.ENERGY_CHANNEL_ID),
                "extra_channels must be preserved");
        List<Recipe> legacy = def.toItemRecipes();
        helper.assertTrue(legacy.size() == 1
                && legacy.getFirst().inputs().getOrDefault(ItemResource.of(Items.IRON_ORE), 0L) == 1L
                && legacy.getFirst().outputs().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L) == 1L,
                "Legacy api/Recipe conversion must remain backward-compatible");

        MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(def.recipes(), def.extraChannels());
        helper.assertTrue(exec.channelSlots().get(ResourceChannelRegistry.ITEM_CHANNEL_ID).active(),
                "Item slot must be active");
        helper.assertFalse(exec.channelSlots().get(ResourceChannelRegistry.FLUID_CHANNEL_ID).active(),
                "Fluid slot must be reserved inactive in CR-5");
        helper.assertFalse(exec.channelSlots().get(ResourceChannelRegistry.ENERGY_CHANNEL_ID).active(),
                "Energy slot must be reserved inactive in CR-5");
        helper.succeed();
    }

    // ------------------------------------------------------------------ RF7 (4)

    public static void commandBiuBlueprintExport(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String exportId = "test_smelter_t1";
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());
            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);

            helper.assertTrue(out.success() && out.returnValue() > 0,
                    "/biu blueprint export must succeed via CommandResultCallback, got " + out);
            Path exported = BlueprintExporter.resolveExportFile(exportId);
            helper.assertTrue(Files.isRegularFile(exported), "Exported JSON missing at " + exported);
            String json = Files.readString(exported, StandardCharsets.UTF_8);
            helper.assertTrue(json.contains("\"pattern\"") && json.contains("\"key\"")
                    && json.contains("\"recipes\""),
                    "Exported JSON missing required schema keys");
            var reparsed = MultiblockDefinition.CODEC.parse(
                    RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                    JsonParser.parseString(json));
            helper.assertTrue(reparsed.result().isPresent(),
                    "Exported JSON must parse cleanly via MultiblockDefinition.CODEC: " + reparsed.error());
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void commandFreezefactoryAliasExport(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String exportId = "alias_smelter_t1";
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());
            CR5TestSupport.CommandOutcome biuOut =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);
            helper.assertTrue(biuOut.success() && biuOut.returnValue() > 0,
                    "/biu blueprint export must succeed, got " + biuOut);
            Path exported = BlueprintExporter.resolveExportFile(exportId);
            helper.assertTrue(Files.isRegularFile(exported), "Exported JSON missing at " + exported);
            String biuJson = Files.readString(exported, StandardCharsets.UTF_8);
            Files.deleteIfExists(exported);

            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), src, "freezefactory blueprint export " + exportId);

            helper.assertTrue(out.success() && out.returnValue() > 0,
                    "/freezefactory blueprint export must succeed, got " + out);
            helper.assertTrue(Files.isRegularFile(exported), "Exported JSON missing at " + exported);
            String aliasJson = Files.readString(exported, StandardCharsets.UTF_8);
            JsonElement biuTree = JsonParser.parseString(biuJson);
            JsonElement aliasTree = JsonParser.parseString(aliasJson);
            helper.assertTrue(aliasTree.isJsonObject(), "Exported JSON must be an object");
            JsonObject obj = aliasTree.getAsJsonObject();
            helper.assertTrue(obj.has("pattern") && obj.has("key") && obj.has("recipes"),
                    "Exported JSON missing pattern/key/recipes");
            helper.assertTrue(aliasTree.equals(biuTree),
                    "/freezefactory blueprint export JSON must match /biu blueprint export");
            var reparsed = MultiblockDefinition.CODEC.parse(
                    RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                    aliasTree);
            helper.assertTrue(reparsed.result().isPresent(),
                    "Exported JSON must parse cleanly via MultiblockDefinition.CODEC: " + reparsed.error());
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void exportedJsonRoundtripsIntoDatapack(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String exportId = "roundtrip_smelter_t1";
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());
            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);
            helper.assertTrue(out.success(), "Export failed");
            String exportedJson = Files.readString(BlueprintExporter.resolveExportFile(exportId), StandardCharsets.UTF_8);

            try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                    level.getServer(),
                    "cr5_dp_roundtrip",
                    Map.of("data/exported/freezefactory/multiblocks/" + exportId + ".json", exportedJson))) {
                CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);
                SealBox sealed = SealDataAccess.boxByController(level, line.controllerPos()).orElse(null);
                helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                        "Re-loaded exported multiblock must match & seal directly, got " + sealed);
            }
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void kubejsAbsentZeroOverheadIsolation(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        helper.assertFalse(KubeJSBridge.isKubeJSAvailable(), "kubejs must not be loaded in standard runtime");
        Map<Identifier, MultiblockDefinition> collected = KubeJSBridge.collectOnReload(level.registryAccess());
        helper.assertTrue(collected.isEmpty(), "collectOnReload must return empty map when kubejs is absent");
        helper.succeed();
    }

    // ------------------------------------------------------------------ RF8 (4)

    public static void clientTooltipBlueprintBomSummary(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack blank = new ItemStack(FFRegistry.BLUEPRINT.get());
            List<Component> blankLines = blank.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(blankLines, FFLang.TOOLTIP_BLUEPRINT_BLANK_1),
                    "Blank blueprint tooltip must contain TOOLTIP_BLUEPRINT_BLANK_1");

            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            List<Component> impLines = imprinted.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(impLines, FFLang.TOOLTIP_BLUEPRINT_IMPRINTED_1),
                    "Imprinted tooltip must contain size/recipe summary");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(impLines, FFLang.TOOLTIP_BLUEPRINT_BOM_COUNT),
                    "Imprinted tooltip must contain BOM count summary");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void clientTooltipPackagedFactoryAndAssembler(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack emptyBox = new ItemStack(FFRegistry.PACKAGED_FACTORY.get());
            List<Component> emptyLines = emptyBox.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(emptyLines, FFLang.TOOLTIP_PACKAGED_FACTORY_EMPTY_1),
                    "Empty packaged_factory tooltip must contain empty hint");

            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            List<Component> filledLines = boxed.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(filledLines, FFLang.TOOLTIP_PACKAGED_FACTORY_FILLED_1)
                            && CR5TestSupport.containsTranslatableKey(filledLines, FFLang.TOOLTIP_PACKAGED_FACTORY_RECIPE)
                            && CR5TestSupport.containsTranslatableKey(filledLines, FFLang.TOOLTIP_PACKAGED_FACTORY_ROTATION),
                    "Filled packaged_factory tooltip must include size, recipe, and rotation");

            // ASSEMBLER_ITEM tooltips are registered on Dist.CLIENT (FFClientEvents); verify item name & lang keys
            ItemStack asmStack = new ItemStack(FFRegistry.ASSEMBLER_ITEM.get());
            List<Component> asmLines = asmStack.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(!asmLines.isEmpty(), "Assembler tooltip must include hover name");
            Language lang = Language.getInstance();
            helper.assertTrue(lang.has(FFLang.TOOLTIP_ASSEMBLER_1)
                            && lang.has(FFLang.TOOLTIP_ASSEMBLER_2)
                            && lang.has(FFLang.TOOLTIP_ASSEMBLER_3),
                    "Assembler tooltip keys must be present in Language");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void serverRotatePreviewPayloadUpdatesItem(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            helper.assertTrue(PackagedFactoryItem.getRotationSteps(boxed) == 0, "Initial rotation must be 0");

            var ctx = CR5TestSupport.createPayloadContext(player);
            for (int expectedStep : new int[]{1, 2, 3, 0}) {
                RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, 1), ctx);
                helper.assertTrue(PackagedFactoryItem.getRotationSteps(player.getMainHandItem()) == expectedStep,
                        "Expected rotation step " + expectedStep);
            }
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PACKAGED_ROTATED),
                    "RotatePreviewPayload must send CHAT_PACKAGED_ROTATED overlay message");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void jadeAssemblerProgressData(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // 1 controller, 1 inPort, 1 outPort, 4 hoppers
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos inPort = arena.pos(2, 2, 2);
        BlockPos outPort = arena.pos(4, 1, 3);
        try {
            arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
            arena.placePort(inPort, true, Direction.EAST);
            arena.placePort(outPort, false, Direction.WEST);
            arena.placeHopper(arena.pos(3, 1, 2), Direction.EAST);
            arena.placeHopper(arena.pos(4, 1, 2), Direction.SOUTH);
            arena.placeHopper(arena.pos(3, 1, 3), Direction.EAST);
            arena.placeHopper(arena.pos(2, 1, 3), Direction.EAST);

            CR5TestSupport.sealController(helper, level, ctrl, CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, ctrl, player);
            CR5TestSupport.cleanupBox(level, ctrl);

            BlockPos asmPos = arena.pos(6, 1, 6);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing assembler cap");
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx) == 1, "Expected 1 hopper inserted");
                tx.commit();
            }

            BlockAccessor accessor = CR5TestSupport.createJadeBlockAccessor(
                    level, player, asmPos, level.getBlockState(asmPos), asm, null, true);
            CompoundTag data = new CompoundTag();
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(data, accessor);
            Tag raw = data.get("ff_assembler");
            helper.assertTrue(raw != null, "Jade server data must populate ff_assembler");

            CR5TestSupport.DecodedAssemblerJade decoded = CR5TestSupport.decodeAssemblerJade(
                    level.registryAccess(), raw);
            helper.assertTrue(decoded.hasBlueprint(), "Jade must report hasBlueprint=true");
            helper.assertTrue(decoded.mode() == AssemblerBlockEntity.Mode.DEPLOY_IN_PLACE, "Jade mode mismatch");
            helper.assertTrue(!decoded.bomReady(), "Jade must report bomReady=false");
            long missingHoppers = decoded.missing().stream()
                    .filter(rc -> rc.resource().is(Items.HOPPER))
                    .mapToLong(ResourceCount::count)
                    .sum();
            helper.assertTrue(missingHoppers == 3L, "Expected 3 missing hoppers in Jade data, got " + missingHoppers);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrl);
        }
    }

    // ------------------------------------------------------------------ RF9 (1)

    public static void commandAndAntiexploitMessagesTranslatable(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        String exportId = "translatable_msg_t1";
        try {
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "NamedForMsg");
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);

            // 1) Tier 2 rejection
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_TIER2_REJECTED),
                    "Tier 2 rejection must emit TranslatableContents");

            // 2) Assembler mode toggle
            BlockPos asmPos = arena.pos(7, 1, 7);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertTrue(
                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_ASSEMBLER_MODE_CHANGED),
                    "Assembler mode toggle must emit TranslatableContents");

            // 3) Export command feedback
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(net.minecraft.world.phys.Vec3.atCenterOf(line.controllerPos()));
            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId);
            helper.assertTrue(out.success(), "Export command should succeed for nearby sealed box");

            List<String> keys = new ArrayList<>();
            for (Component c : captured) {
                CR5TestSupport.collectTranslatableKeys(c, keys);
            }
            Language lang = Language.getInstance();
            helper.assertTrue(!keys.isEmpty(), "Must have captured translatable keys");
            for (String k : keys) {
                helper.assertTrue(lang.has(k), "Missing lang key in Language.getInstance(): " + k);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }
}
