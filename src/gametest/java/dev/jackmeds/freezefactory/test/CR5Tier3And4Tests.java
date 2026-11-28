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
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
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
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintExporter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import snownee.jade.api.BlockAccessor;

/**
 * CR-5 Tier 3 (14 Cross-Feature Pairwise) and Tier 4 (7 Real-World E2E Scenarios) GameTests (21 total).
 */
public final class CR5Tier3And4Tests {
    private CR5Tier3And4Tests() {
    }

    // ------------------------------------------------------------------ Tier 3 (14)

    public static void pairBlueprintXDisplayStyle(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox box = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            ControllerBlockEntity ctrl = CR5TestSupport.sealController(
                    helper, level, box.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ctrl.setDisplayStyle(level, SealDisplayStyle.FROST_SHELL);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, box.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null && data.displayStyle() == SealDisplayStyle.FROST_SHELL,
                    "Captured blueprint must preserve FROST_SHELL");

            CR5TestSupport.cleanupBox(level, box.controllerPos());
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, box.controllerPos(), player);

            SealBox sealed = SealDataAccess.boxByController(level, box.controllerPos()).orElseThrow();
            helper.assertTrue(sealed.displayStyle() == SealDisplayStyle.FROST_SHELL,
                    "Manual-match seal must inherit FROST_SHELL");

            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, box.controllerPos(), player);
            SealBox cycled = SealDataAccess.boxByController(level, box.controllerPos()).orElseThrow();
            helper.assertTrue(cycled.displayStyle() == SealDisplayStyle.FROST_SHELL.next(),
                    "Wrench must cycle style from FROST_SHELL");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, box.controllerPos());
        }
    }

    public static void pairBlueprintXAssemblerDeployXAntiexploit(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        BlockPos builtCtrlPos = null;
        try {
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.RAW_IRON, 64, Items.COAL, 64);
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.DIAMOND, 64));
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint");

            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            BlockPos asmPos = arena.pos(5, 1, 8);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing cap");
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    cap.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }

            var plan = AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, data);
            builtCtrlPos = plan.candidateBox().controllerPos();
            final BlockPos finalBuiltCtrl = builtCtrlPos;
            BlockPos builtChestPos = plan.worldMin().offset(line.chestPos().subtract(line.box().minPos()));

            helper.startSequence()
                    .thenExecuteAfter(3, () -> {
                        try {
                            SealBox built = SealDataAccess.boxByController(level, finalBuiltCtrl).orElse(null);
                            helper.assertTrue(built != null && built.state() == SealState.SEALED,
                                    "Assembled factory must be SEALED");
                            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(builtChestPos);
                            helper.assertTrue(chest != null && SingleChunkArena.countAllItems(chest) == 0,
                                    "Built Tier 1 chest must have empty inventory (no item dupe)");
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

    public static void pairAssemblerBoxOutputXPackagedDeploy(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        ChunkPos adj = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        AtomicReference<BlockPos> deployedCtrl = new AtomicReference<>();
        CR5TestSupport.onTestFinish(helper, () -> {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            if (deployedCtrl.get() != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl.get());
            }
            CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY(), arena.baseY() + 7);
        });
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_ORE_RECIPE);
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
            helper.assertTrue(cap != null, "Missing cap");
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    cap.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }

            helper.startSequence()
                    .thenExecuteAfter(3, () -> {
                        helper.assertTrue(asm.hasBoxedOutput(), "Assembler must produce boxed output");
                        ItemStack boxed = ItemStack.EMPTY;
                        try (Transaction tx = Transaction.openRoot()) {
                            ItemStack template = asm.getOutputStack().copy();
                            if (cap.extract(0, ItemResource.of(template), 1, tx) == 1) {
                                tx.commit();
                                boxed = template;
                            }
                        }
                        helper.assertTrue(PackagedFactoryItem.isBoxed(boxed), "Extracted item must be boxed");
                        PackagedFactoryItem.setRotationSteps(boxed, 1);

                        BlockPos adjOrigin = new BlockPos(adj.getMinBlockX() + 4, arena.baseY() + 1, adj.getMinBlockZ() + 4);
                        player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
                        CR5TestSupport.useBlockTopFace(helper, adjOrigin, player);

                        BlockPos ctrlPos = adjOrigin.offset(FactoryBlueprintData.rotateOffset(
                                data.controllerOffset(), data.size(), Rotation.CLOCKWISE_90));
                        deployedCtrl.set(ctrlPos);
                        SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElse(null);
                        helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                                "Deployed rotated factory in adjacent chunk must be SEALED");
                        arena.insertCapability(sealed.inputPortPos(), Direction.UP, Items.IRON_ORE, 4);
                    })
                    .thenWaitUntil(() -> {
                        SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl.get()).orElseThrow();
                        int ingots = arena.extractCapability(sealed.outputPortPos(), Direction.UP, Items.IRON_INGOT, 64);
                        helper.assertTrue(ingots >= 1,
                                "Deployed factory must execute recipe immediately, got ingots=" + ingots);
                    })
                    .thenExecute(() -> {
                        if (deployedCtrl.get() != null) {
                            CR5TestSupport.cleanupBox(level, deployedCtrl.get());
                        }
                        CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY(), arena.baseY() + 7);
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void pairAntiexploitTier2XPackagedPackXRedeploy(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        ChunkPos adj = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        BlockPos deployedCtrl = null;
        try {
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "PairVault");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.NETHERITE_SCRAP, 7));
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);
            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()), "Blueprint must reject Tier 2");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_TIER2_REJECTED),
                    "Must emit packaged_factory prompt");

            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");

            BlockPos adjOrigin = new BlockPos(adj.getMinBlockX() + 3, arena.baseY() + 1, adj.getMinBlockZ() + 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, adjOrigin, player);

            deployedCtrl = adjOrigin.offset(data.controllerOffset());
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, deployedCtrl, player);

            BlockPos chestPos = adjOrigin.offset(line.chestPos().subtract(line.box().minPos()));
            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
            helper.assertTrue(chest != null && chest.getCustomName() != null
                    && "PairVault".equals(chest.getCustomName().getString())
                    && SingleChunkArena.countItem(chest, Items.NETHERITE_SCRAP) == 7,
                    "Custom chest must relocate losslessly 1:1");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
            CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY(), arena.baseY() + 7);
        }
    }

    public static void pairDatapackXMultirecipeXDisplayStyle(GameTestHelper helper) {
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
                  "recipes": [
                    {
                      "inputs": [{"resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    },
                    {
                      "inputs": [{"resource": {"id": "minecraft:gold_ore"}, "count": 1}],
                      "outputs": [{"resource": {"id": "minecraft:gold_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ],
                  "default_display_style": "armored"
                }
                """;
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        CR5TestSupport.TempDatapack dp = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_pair_multi",
                Map.of("data/testpack/freezefactory/multiblocks/pair_multi.json", json));
        AtomicBoolean dpClosed = new AtomicBoolean(false);
        Runnable closeAndClean = () -> {
            if (dpClosed.compareAndSet(false, true)) {
                dp.close();
            }
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        };
        CR5TestSupport.onTestFinish(helper, closeAndClean);
        try {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
            SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED && sealed.displayStyle() == SealDisplayStyle.ARMORED_CTM,
                    "Must seal with ARMORED_CTM");

            arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.IRON_ORE, 2);
            arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.GOLD_ORE, 2);

            helper.startSequence()
                    .thenExecuteAfter(50, () -> {
                        try {
                            int iron = arena.extractCapability(minBox.outputPortPos(), Direction.SOUTH, Items.IRON_INGOT, 64);
                            int gold = arena.extractCapability(minBox.outputPortPos(), Direction.SOUTH, Items.GOLD_INGOT, 64);
                            helper.assertTrue(iron == 2 && gold == 2,
                                    "MultiRecipeExecutor must produce 2 iron + 2 gold, got " + iron + "/" + gold);
                        } finally {
                            closeAndClean.run();
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            closeAndClean.run();
            throw ex;
        }
    }

    public static void pairDatapackHotReloadXExistingSealedBox(GameTestHelper helper) {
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
                    "inputs": [{"resource": {"id": "minecraft:raw_copper"}, "count": 1}],
                    "outputs": [{"resource": {"id": "minecraft:copper_ingot"}, "count": 2}],
                    "ticks": 20
                  }],
                  "default_display_style": "glint"
                }
                """;
        CR5TestSupport.MinimalBox box1 = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        CR5TestSupport.MinimalBox box2 = CR5TestSupport.buildMinimal1x1x3(arena, 5, 1, 1);
        try (CR5TestSupport.TempDatapack dp = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_live_reload",
                Map.of("data/testpack/freezefactory/multiblocks/live_plant.json", v1))) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, box1.controllerPos(), player);
            helper.assertTrue(SealDataAccess.boxByController(level, box1.controllerPos())
                    .map(b -> b.state() == SealState.SEALED).orElse(false), "Box 1 must seal with v1");

            dp.updateFilesAndReload(
                    Map.of("data/testpack/freezefactory/multiblocks/live_plant.json", v2),
                    List.of());

            SealBox box1After = SealDataAccess.boxByController(level, box1.controllerPos()).orElse(null);
            helper.assertTrue(box1After != null && box1After.state() == SealState.SEALED,
                    "Existing box 1 must remain SEALED across hot reload");

            CR5TestSupport.useBlockAt(helper, box2.controllerPos(), player);
            SealBox box2Sealed = SealDataAccess.boxByController(level, box2.controllerPos()).orElseThrow();
            helper.assertTrue(box2Sealed.displayStyle() == SealDisplayStyle.GLINT_OVERLAY
                    && box2Sealed.activeRecipe().orElseThrow().outputs()
                    .getOrDefault(ItemResource.of(Items.COPPER_INGOT), 0L) == 2L,
                    "New box 2 must use hot-reloaded v2 definition");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, box1.controllerPos());
            CR5TestSupport.cleanupBox(level, box2.controllerPos());
        }
    }

    public static void pairBlueprintExportXDatapackXChannelSpi(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        String exportId = "pair_export_spi_t3";
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());
            helper.assertTrue(CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId).success(),
                    "Export must succeed");

            String json = Files.readString(BlueprintExporter.resolveExportFile(exportId), StandardCharsets.UTF_8);
            var reparsed = MultiblockDefinition.CODEC.parse(
                    RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                    JsonParser.parseString(json));
            helper.assertTrue(reparsed.result().isPresent()
                    && !reparsed.result().get().recipes().isEmpty()
                    && reparsed.result().get().recipes().getFirst().inputs().stream()
                    .allMatch(spec -> spec.type().equals(dev.jackmeds.freezefactory.api.ResourceChannelRegistry.ITEM_CHANNEL_ID)),
                    "Exported JSON must decode with channel type freezefactory:item");

            try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                    level.getServer(),
                    "cr5_dp_pair_export",
                    Map.of("data/exported/freezefactory/multiblocks/" + exportId + ".json", json))) {
                CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
                SealBox sealed = SealDataAccess.boxByController(level, minBox.controllerPos()).orElseThrow();
                helper.assertTrue(sealed.state() == SealState.SEALED,
                        "Reloaded exported JSON must seal directly");
            }
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void pairAssemblerXSilentOptManager(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        CR5TestSupport.enableSilentFast();
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        BlockPos asmPos = arena.pos(5, 1, 8);
        BlockPos idleHopperPos = arena.pos(6, 1, 8);
        BlockPos idleChestPos = arena.pos(7, 1, 8);
        AtomicReference<BlockPos> builtCtrlRef = new AtomicReference<>();
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            arena.placeHopper(idleHopperPos, Direction.DOWN);
            arena.setBlock(idleChestPos, Blocks.CHEST);

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            builtCtrlRef.set(AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, data)
                    .candidateBox().controllerPos());

            helper.startSequence()
                    .thenWaitUntil(() -> {
                        helper.assertFalse(FFServices.silent().isSilentFrozen(level, asmPos),
                                "Assembler must remain exempt from silent freeze");
                        helper.assertTrue(FFServices.silent().isSilentFrozen(level, idleHopperPos),
                                "Adjacent idle hopper should enter silent freeze");
                    })
                    .thenExecute(() -> {
                        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
                        helper.assertTrue(cap != null, "Missing assembler cap");
                        try (Transaction tx = Transaction.openRoot()) {
                            for (ResourceCount rc : data.bom()) {
                                cap.insert(rc.resource(), (int) rc.count(), tx);
                            }
                            tx.commit();
                        }
                    })
                    .thenExecuteAfter(5, () -> {
                        try {
                            SealBox built = SealDataAccess.boxByController(level, builtCtrlRef.get()).orElse(null);
                            helper.assertTrue(built != null && built.state() == SealState.SEALED,
                                    "Assembler must deploy SEALED factory even with SILENT_ENABLED=1");
                        } finally {
                            CR5TestSupport.cleanupBox(level, builtCtrlRef.get());
                            FFServices.silent().wakeAt(level, idleHopperPos, false);
                        }
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void pairPackagedFactoryXSilentOptManager(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        CR5TestSupport.enableSilentFast();
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.IRON_ORE, 16, Items.COAL, 16);
        AtomicReference<BlockPos> deployedCtrlRef = new AtomicReference<>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        FFServices.silent().isSilentFrozen(level, line.furnacePos()),
                        "Furnace cluster should enter silent L2 first"))
                .thenExecute(() -> {
                    // Manual seal overrides silent
                    CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_ORE_RECIPE);
                    helper.assertFalse(FFServices.silent().isSilentFrozen(level, line.furnacePos()),
                            "Manual seal must wake silent freeze");

                    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                    ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
                    PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
                    helper.assertTrue(data != null, "Missing packaged data");

                    BlockPos origin = arena.pos(2, 1, 2);
                    player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
                    CR5TestSupport.useBlockTopFace(helper, origin, player);
                    deployedCtrlRef.set(origin.offset(data.controllerOffset()));
                })
                .thenExecuteAfter(40, () -> {
                    BlockPos deployedCtrl = deployedCtrlRef.get();
                    try {
                        SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl).orElse(null);
                        helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                                "Deployed factory must stay SEALED under SILENT_ENABLED=1");
                        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                        player.setShiftKeyDown(true);
                        CR5TestSupport.useBlockAt(helper, deployedCtrl, player);
                        helper.assertTrue(SealDataAccess.boxByController(level, deployedCtrl).isEmpty(),
                                "Deployed factory must unseal cleanly");
                    } finally {
                        CR5TestSupport.cleanupBox(level, deployedCtrl);
                    }
                })
                .thenSucceed();
    }

    public static void pairAssemblerWrenchXPortRotationXController(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos asmPos = arena.pos(1, 1, 1);
        BlockPos ctrlPos = arena.pos(3, 1, 1);
        BlockPos portPos = arena.pos(5, 1, 1);
        BlockPos furnacePos = arena.pos(7, 1, 1);

        arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
        arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
        arena.placePort(portPos, true, Direction.NORTH);
        arena.setBlock(furnacePos, Blocks.FURNACE);

        List<Component> captured = new ArrayList<>();
        ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
        ItemStack wrench = new ItemStack(FFRegistry.SEAL_WRENCH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);

        // 1) Sneak+RC Assembler -> BOX_OUTPUT (not silent exempt)
        player.setShiftKeyDown(true);
        CR5TestSupport.useBlockAt(helper, asmPos, player);
        AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
        helper.assertTrue(asm != null && asm.getMode() == AssemblerBlockEntity.Mode.BOX_OUTPUT,
                "Wrench must toggle Assembler mode");
        helper.assertFalse(FFServices.silent().isExempt(level, asmPos), "Assembler must not toggle silent exempt");

        // 2) Sneak+RC Controller -> cycles displayStyle
        captured.clear();
        CR5TestSupport.useBlockAt(helper, ctrlPos, player);
        helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.WRENCH_STYLE_CHANGED),
                "Sneak+RC Controller with wrench must emit WRENCH_STYLE_CHANGED");

        // 3) RC Port -> rotates facing
        player.setShiftKeyDown(false);
        Direction beforeFacing = level.getBlockState(portPos).getValue(PortBlock.FACING);
        CR5TestSupport.useBlockAt(helper, portPos, player);
        Direction afterFacing = level.getBlockState(portPos).getValue(PortBlock.FACING);
        helper.assertFalse(beforeFacing == afterFacing, "Wrench must rotate port facing");

        // 4) Sneak+RC Furnace -> toggles silent exempt
        player.setShiftKeyDown(true);
        CR5TestSupport.useBlockAt(helper, furnacePos, player);
        helper.assertTrue(FFServices.silent().isExempt(level, furnacePos),
                "Wrench Sneak+RC on furnace must toggle silent exempt");
        FFServices.silent().toggleExempt(level, furnacePos);
        helper.succeed();
    }

    public static void pairPackagedFactoryXMultiblockAllowUnsealFalse(GameTestHelper helper) {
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
                  "allow_unseal_to_blocks": false
                }
                """;
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        BlockPos deployedCtrl = null;
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_dp_pair_unseal",
                Map.of("data/testpack/freezefactory/multiblocks/locked_pair.json", json))) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), player);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null && data.multiblockId().isPresent(), "Boxed data must retain multiblockId");

            BlockPos origin = arena.pos(4, 1, 4);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, origin, player);
            deployedCtrl = origin.offset(data.controllerOffset());

            // Attempt unseal after redeploy -> still blocked!
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, deployedCtrl, player);

            SealBox stillSealed = SealDataAccess.boxByController(level, deployedCtrl).orElse(null);
            helper.assertTrue(stillSealed != null && stillSealed.state() == SealState.SEALED,
                    "allow_unseal_to_blocks=false policy must survive packaged_factory pack+deploy");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
        }
    }

    public static void pairBlueprintDuplicationXExportXLocalization(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        String exportId = "dup_export_t3";
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());

            List<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
            grid.set(0, imprinted);
            grid.set(1, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CraftingInput input = CraftingInput.of(3, 3, grid);
            RecipeHolder<CraftingRecipe> dupRecipe = level.getServer().getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
            ItemStack dup = dupRecipe.value().assemble(input);
            helper.assertTrue(dup.getCount() == 2, "Must duplicate to 2");

            captured.clear();
            player.setItemInHand(InteractionHand.MAIN_HAND, dup.copyWithCount(1));
            CommandSourceStack src = player.createCommandSourceStack()
                    .withPermission(PermissionSet.ALL_PERMISSIONS);
            CR5TestSupport.CommandOutcome out =
                    CR5TestSupport.runCommand(level.getServer(), src, "freezefactory blueprint export " + exportId);
            helper.assertTrue(out.success(), "Export of duplicated blueprint must succeed");
            helper.assertTrue(Files.isRegularFile(BlueprintExporter.resolveExportFile(exportId)),
                    "Export file must exist");
            helper.assertTrue(CR5TestSupport.hasDirectTranslatableKey(captured, FFLang.CMD_EXPORT_SUCCESS),
                    "Export command output must emit TranslatableContents(CMD_EXPORT_SUCCESS), got " + captured);
            helper.assertTrue(Language.getInstance().has(FFLang.CMD_EXPORT_SUCCESS),
                    "CMD_EXPORT_SUCCESS must be localized");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void pairJadeXAssemblerXLocalization(GameTestHelper helper) {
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

            // Toggle to BOX_OUTPUT so 100% BOM doesn't immediately vanish into blocks
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            BlockAccessor acc = CR5TestSupport.createJadeBlockAccessor(
                    level, player, asmPos, level.getBlockState(asmPos), asm, null, true);

            // 0% BOM
            CompoundTag nbt0 = new CompoundTag();
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(nbt0, acc);
            var dec0 = CR5TestSupport.decodeAssemblerJade(level.registryAccess(), nbt0.get("ff_assembler"));
            helper.assertTrue(dec0.suppliedCount() == 0L && dec0.requiredCount() == 3L, "Expected 0/3 at 0%");

            // Partial BOM (~33%)
            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            helper.assertTrue(cap != null, "Missing cap");
            try (Transaction tx = Transaction.openRoot()) {
                cap.insert(ItemResource.of(FFRegistry.CONTROLLER_ITEM.get()), 1, tx);
                tx.commit();
            }
            CompoundTag nbtPart = new CompoundTag();
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(nbtPart, acc);
            var decPart = CR5TestSupport.decodeAssemblerJade(level.registryAccess(), nbtPart.get("ff_assembler"));
            helper.assertTrue(decPart.suppliedCount() == 1L && decPart.missing().size() == 2,
                    "Expected 1/3 supplied and 2 missing entries");

            // 100% BOM -> output ready
            try (Transaction tx = Transaction.openRoot()) {
                cap.insert(ItemResource.of(FFRegistry.INPUT_PORT_ITEM.get()), 1, tx);
                cap.insert(ItemResource.of(FFRegistry.OUTPUT_PORT_ITEM.get()), 1, tx);
                tx.commit();
            }
            helper.startSequence()
                    .thenExecuteAfter(3, () -> {
                        CompoundTag nbtDone = new CompoundTag();
                        FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(nbtDone, acc);
                        var decDone = CR5TestSupport.decodeAssemblerJade(
                                level.registryAccess(), nbtDone.get("ff_assembler"));
                        helper.assertTrue(decDone.hasBoxedOutput(), "Expected boxed output ready at 100%");
                        Language lang = Language.getInstance();
                        helper.assertTrue(lang.has(FFLang.JADE_ASSEMBLER_MODE)
                                && lang.has(FFLang.JADE_ASSEMBLER_PROGRESS)
                                && lang.has(FFLang.JADE_ASSEMBLER_MISSING)
                                && lang.has(FFLang.JADE_ASSEMBLER_OUTPUT_READY),
                                "All Jade assembler localization keys must exist");
                    })
                    .thenSucceed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void pairKubejsBridgeXMultirecipeXChannelSpi(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrl = arena.pos(2, 1, 2);
        BlockPos goldPos = arena.pos(3, 1, 2);
        BlockPos inPort = arena.pos(2, 1, 3);
        BlockPos outPort = arena.pos(3, 1, 3);
        arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
        arena.setBlock(goldPos, Blocks.GOLD_BLOCK);
        arena.placePort(inPort, true, Direction.NORTH);
        arena.placePort(outPort, false, Direction.NORTH);
        try {
            KubeJSBridge.createBuilder("kubejs_test:dual_plant")
                    .layer(List.of("CG", "IO"))
                    .where("C", "freezefactory:controller")
                    .where("G", "minecraft:gold_block")
                    .where("I", "freezefactory:input_port")
                    .where("O", "freezefactory:output_port")
                    .recipe(Map.of("minecraft:iron_ore", 1), Map.of("minecraft:iron_ingot", 1), 20L)
                    .recipe(Map.of("minecraft:gold_ore", 1), Map.of("minecraft:gold_ingot", 1), 20L)
                    .displayStyle("glint")
                    .buildAndRegister();

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrl, player);
            SealBox sealed = SealDataAccess.boxByController(level, ctrl).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED && sealed.displayStyle() == SealDisplayStyle.GLINT_OVERLAY,
                    "KubeJS bridge registered multiblock must match & seal with glint");

            arena.insertCapability(inPort, Direction.UP, Items.IRON_ORE, 1);
            arena.insertCapability(inPort, Direction.UP, Items.GOLD_ORE, 1);

            helper.startSequence()
                    .thenExecuteAfter(50, () -> {
                        try {
                            int iron = arena.extractCapability(outPort, Direction.UP, Items.IRON_INGOT, 64);
                            int gold = arena.extractCapability(outPort, Direction.UP, Items.GOLD_INGOT, 64);
                            helper.assertTrue(iron == 1 && gold == 1,
                                    "KubeJS bridge multiblock must execute both recipes, got " + iron + "/" + gold);
                        } finally {
                            CR5TestSupport.cleanupBox(level, ctrl);
                            KubeJSBridge.clearPersistentMultiblocks();
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, ctrl);
            KubeJSBridge.clearPersistentMultiblocks();
            throw ex;
        }
    }

    // ------------------------------------------------------------------ Tier 4 (7 E2E Scenarios)

    public static void e2eFactoryCloningViaBlueprintAndAssembler(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        ChunkPos chunkB = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());

        SingleChunkArena.BlastLine line = arena.buildBlastFurnaceLine();
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
        helper.assertTrue(furnace != null, "Missing BlastFurnace");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 32));
        furnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));
        for (int i = 0; i < 6; i++) {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        }

        AtomicBoolean samplingDone = new AtomicBoolean(false);
        AtomicBoolean builtInChunkB = new AtomicBoolean(false);
        AtomicInteger bTicks = new AtomicInteger(0);
        AtomicInteger bIngots = new AtomicInteger(0);
        AtomicReference<BlockPos> ctrlBRef = new AtomicReference<>();
        AtomicReference<SealBox> boxBRef = new AtomicReference<>();
        AtomicReference<BlockPos> asmPosRef = new AtomicReference<>();
        CR5TestSupport.onTestFinish(helper, () -> {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (ctrlBRef.get() != null) {
                CR5TestSupport.cleanupBox(level, ctrlBRef.get());
            }
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY() - 1, arena.baseY() + 8);
        });

        helper.onEachTick(() -> {
            if (!samplingDone.get()) {
                arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
                arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 64);
            } else if (builtInChunkB.get() && bTicks.get() < 200) {
                SealBox boxB = boxBRef.get();
                if (boxB != null) {
                    arena.insertCapability(boxB.inputPortPos(), Direction.UP, Items.IRON_ORE, 64);
                    bIngots.addAndGet(arena.extractCapability(boxB.outputPortPos(), Direction.EAST, Items.IRON_INGOT, 64));
                    bTicks.incrementAndGet();
                }
            }
        });

        helper.startSequence()
                .thenExecuteAfter(5, () -> CR5TestSupport.useBlockAt(
                        helper, line.controllerPos(), helper.makeMockPlayer(GameType.SURVIVAL)))
                .thenWaitUntil(() -> {
                    Optional<SealBox> opt = FFServices.query().boxByController(level, line.controllerPos());
                    helper.assertTrue(opt.isPresent() && opt.get().state() == SealState.SEALED,
                            "Waiting for natural PREWARM -> SAMPLING -> SEALED in Chunk A");
                })
                .thenExecute(() -> {
                    samplingDone.set(true);
                    List<Component> bpCaptured = new ArrayList<>();
                    ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, bpCaptured);
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
                    CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);
                    ItemStack bp = player.getMainHandItem();
                    if (!BlueprintItem.isImprinted(bp)) {
                        var fBe = level.getBlockEntity(line.furnacePos());
                        var hBe = level.getBlockEntity(line.inHopperPos());
                        String fTag = fBe != null ? fBe.saveCustomOnly(level.registryAccess()).toString() : "null";
                        String hTag = hBe != null ? hBe.saveCustomOnly(level.registryAccess()).toString() : "null";
                        helper.fail("Expected held blueprint to become imprinted, msgs=" + bpCaptured
                                + " furnacePos=" + line.furnacePos() + " fTag=" + fTag
                                + " inHopperPos=" + line.inHopperPos() + " hTag=" + hTag);
                    }
                    FactoryBlueprintData bpData = BlueprintItem.getBlueprintData(bp);
                    helper.assertTrue(bpData != null, "Captured blueprint missing data");

                    // Duplicate 1 + 1 -> 2
                    List<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
                    grid.set(0, bp);
                    grid.set(1, new ItemStack(FFRegistry.BLUEPRINT.get()));
                    CraftingInput craftIn = CraftingInput.of(3, 3, grid);
                    CraftingRecipe dupRecipe = level.getServer().getRecipeManager()
                            .getRecipeFor(RecipeType.CRAFTING, craftIn, level).orElseThrow().value();
                    ItemStack dup = dupRecipe.assemble(craftIn);
                    helper.assertTrue(dup.getCount() == 2, "Duplication must yield 2 blueprints");

                    // Place Assembler in Chunk B
                    BlockPos asmPos = new BlockPos(chunkB.getMinBlockX() + 7, arena.baseY() + 1, chunkB.getMinBlockZ() + 10);
                    asmPosRef.set(asmPos);
                    level.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                            .setValue(AssemblerBlock.FACING, Direction.SOUTH), 3);
                    player.setItemInHand(InteractionHand.MAIN_HAND, dup.copyWithCount(1));
                    CR5TestSupport.useBlockAt(helper, asmPos, player);

                    ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
                    helper.assertTrue(cap != null, "Missing Chunk B assembler cap");
                    try (Transaction tx = Transaction.openRoot()) {
                        helper.assertTrue(cap.insert(ItemResource.of(Items.COBBLESTONE), 64, tx) == 0,
                                "Assembler must reject non-BOM cobblestone");
                        for (ResourceCount rc : bpData.bom()) {
                            helper.assertTrue(cap.insert(rc.resource(), (int) rc.count(), tx) == rc.count(),
                                    "Failed BOM insert for " + rc.resource());
                        }
                        tx.commit();
                    }
                    ctrlBRef.set(AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, bpData)
                            .candidateBox().controllerPos());
                })
                .thenExecuteAfter(4, () -> {
                    SealBox boxB = SealDataAccess.boxByController(level, ctrlBRef.get()).orElse(null);
                    helper.assertTrue(boxB != null && boxB.state() == SealState.SEALED,
                            "Chunk B factory must assemble directly into SEALED, got " + boxB);
                    boxBRef.set(boxB);
                    for (int i = 0; i < 4; i++) {
                        arena.insertCapability(boxB.inputPortPos(), Direction.UP, Items.IRON_ORE, 64);
                    }
                    builtInChunkB.set(true);
                })
                .thenWaitUntil(() -> helper.assertTrue(bTicks.get() >= 200, "Waiting 200 ticks of Chunk B production"))
                .thenExecute(() -> {
                    try {
                        SealBox boxB = boxBRef.get();
                        int remaining = arena.extractCapability(boxB.outputPortPos(), Direction.EAST, Items.IRON_INGOT, 576);
                        int total = bIngots.addAndGet(remaining);
                        Recipe r = boxB.activeRecipe().orElseThrow();
                        long rOut = r.outputs().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L);
                        double expected = rOut * 200.0 / r.ticks();
                        double allowed = 1.0 + FFConfig.tolerance();
                        helper.assertTrue(Math.abs(total - expected) <= allowed + 1e-6,
                                "Chunk B cloned factory rate mismatch: total=" + total + ", expected=" + expected);
                    } finally {
                        CR5TestSupport.cleanupBox(level, line.controllerPos());
                        if (ctrlBRef.get() != null) {
                            CR5TestSupport.cleanupBox(level, ctrlBRef.get());
                        }
                        CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY() - 1, arena.baseY() + 8);
                    }
                })
                .thenSucceed();
    }

    public static void e2eCrossChunkFactoryRelocationViaPackaged(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        ChunkPos chunkB = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        AtomicReference<BlockPos> deployedCtrl = new AtomicReference<>();
        AtomicReference<BlockPos> deployedChest = new AtomicReference<>();
        AtomicReference<BlockPos> deployedInPort = new AtomicReference<>();
        AtomicReference<BlockPos> deployedOutPort = new AtomicReference<>();
        CR5TestSupport.onTestFinish(helper, () -> {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl.get() != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl.get());
            }
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
        });

        try {
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.IRON_ORE, 24, Items.COAL, 12);
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "RelocVault");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.EMERALD, 15));
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.RAW_IRON, 10);

            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");

            // Rotate 180 via RotatePreviewPayload twice
            var ctx = CR5TestSupport.createPayloadContext(player);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, 1), ctx);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, 1), ctx);
            helper.assertTrue(PackagedFactoryItem.getRotation(player.getMainHandItem()) == Rotation.CLOCKWISE_180,
                    "Expected 180 deg rotation");

            // Verify border rejection on Chunk B west edge
            BlockPos borderOrigin = new BlockPos(chunkB.getMaxBlockX() - 1, arena.baseY() + 1, chunkB.getMinBlockZ() + 4);
            CR5TestSupport.useBlockTopFace(helper, borderOrigin, player);
            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem()),
                    "Border deploy must be rejected");

            // Shift inward into Chunk B and deploy
            BlockPos safeOrigin = new BlockPos(chunkB.getMinBlockX() + 4, arena.baseY() + 1, chunkB.getMinBlockZ() + 4);
            CR5TestSupport.useBlockTopFace(helper, safeOrigin, player);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Safe deploy must consume boxed item");

            BlockPos ctrlPos = safeOrigin.offset(FactoryBlueprintData.rotateOffset(
                    data.controllerOffset(), data.size(), Rotation.CLOCKWISE_180));
            deployedCtrl.set(ctrlPos);
            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED, "Relocated box must immediately be SEALED");
            deployedInPort.set(sealed.inputPortPos());
            deployedOutPort.set(sealed.outputPortPos());
            deployedChest.set(safeOrigin.offset(FactoryBlueprintData.rotateOffset(
                    line.chestPos().subtract(line.box().minPos()), data.size(), Rotation.CLOCKWISE_180)));

            helper.startSequence()
                    .thenWaitUntil(() -> {
                        int ingots = arena.extractCapability(deployedOutPort.get(), Direction.NORTH, Items.IRON_INGOT, 64);
                        helper.assertTrue(ingots >= 1, "Waiting for relocated factory to produce >= 1 ingot");
                    })
                    .thenExecute(() -> {
                        try {
                            // Unseal and verify 1:1 chest custom name & items
                            player.setShiftKeyDown(true);
                            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                            CR5TestSupport.useBlockAt(helper, deployedCtrl.get(), player);
                            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(deployedChest.get());
                            helper.assertTrue(chest != null && chest.getCustomName() != null
                                    && "RelocVault".equals(chest.getCustomName().getString())
                                    && SingleChunkArena.countItem(chest, Items.EMERALD) == 15,
                                    "Relocated chest custom data mismatch");
                        } finally {
                            CR5TestSupport.cleanupBox(level, deployedCtrl.get());
                            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl.get() != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl.get());
            }
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
            throw ex;
        }
    }

    public static void e2eModpackDatapackHotReloadPlant(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "pattern": [
                    ["CB", "I "],
                    ["FO", "  "]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "B": "#minecraft:stone_bricks",
                    "F": {"block": "minecraft:furnace", "properties": {"facing": "north"}},
                    "I": "freezefactory:input_port",
                    "O": "freezefactory:output_port"
                  },
                  "recipes": [
                    {
                      "inputs": [{"resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    },
                    {
                      "inputs": [{"resource": {"id": "minecraft:copper_ore"}, "count": 1}],
                      "outputs": [{"resource": {"id": "minecraft:copper_ingot"}, "count": 2}],
                      "ticks": 20
                    }
                  ],
                  "default_display_style": "barrier",
                  "allow_unseal_to_blocks": false
                }
                """;
        BlockPos ctrlPos = arena.pos(4, 1, 4);
        CR5TestSupport.TempDatapack dp = CR5TestSupport.TempDatapack.install(
                level.getServer(),
                "cr5_e2e_modpack_plant",
                Map.of("data/modpack/freezefactory/multiblocks/alloy_plant.json", json));
        AtomicBoolean dpClosed = new AtomicBoolean(false);
        Runnable closeAndClean = () -> {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            if (dpClosed.compareAndSet(false, true)) {
                dp.close();
            }
        };
        CR5TestSupport.onTestFinish(helper, closeAndClean);
        try {
            // Build rotated 90 deg CW around ctrlPos=(4,1,4)
            Rotation rot = Rotation.CLOCKWISE_90;
            BlockPos size = new BlockPos(2, 2, 2);
            BlockPos worldMin = ctrlPos.subtract(FactoryBlueprintData.rotateOffset(new BlockPos(0, 0, 0), size, rot));
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.setBlock(worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(1, 0, 0), size, rot)),
                    Blocks.STONE_BRICKS);
            BlockPos fPos = worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(0, 1, 0), size, rot));
            arena.setBlock(fPos, Blocks.FURNACE.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    .rotate(level, fPos, rot));
            BlockPos inPos = worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(0, 0, 1), size, rot));
            BlockPos outPos = worldMin.offset(FactoryBlueprintData.rotateOffset(new BlockPos(1, 1, 0), size, rot));
            arena.placePort(inPos, true, rot.rotate(Direction.NORTH));
            arena.placePort(outPos, false, rot.rotate(Direction.WEST));

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);

            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED
                    && sealed.displayStyle() == SealDisplayStyle.BARRIER_FORCEFIELD,
                    "Rotated modpack plant must seal directly with BARRIER_FORCEFIELD");

            arena.insertCapability(inPos, Direction.UP, Items.IRON_ORE, 2);
            arena.insertCapability(inPos, Direction.UP, Items.COPPER_ORE, 2);

            helper.startSequence()
                    .thenExecuteAfter(50, () -> {
                        try {
                            int iron = arena.extractCapability(outPos, Direction.UP, Items.IRON_INGOT, 64);
                            int copper = arena.extractCapability(outPos, Direction.UP, Items.COPPER_INGOT, 64);
                            helper.assertTrue(iron == 2 && copper == 4,
                                    "Expected 2 iron_ingot + 4 copper_ingot, got " + iron + "/" + copper);

                            captured.clear();
                            player.setShiftKeyDown(true);
                            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                            helper.assertTrue(SealDataAccess.boxByController(level, ctrlPos)
                                    .map(b -> b.state() == SealState.SEALED).orElse(false),
                                    "allow_unseal_to_blocks=false must block sneak-unseal");
                            helper.assertTrue(
                                    CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_UNSEAL_DISALLOWED),
                                    "Must emit CHAT_UNSEAL_DISALLOWED");
                        } finally {
                            closeAndClean.run();
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            closeAndClean.run();
            throw ex;
        }
    }

    public static void e2eAssemblerPipeFedMassBoxingPipeline(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        ChunkPos chunkB = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        AtomicReference<BlockPos> deployedCtrl = new AtomicReference<>();
        CR5TestSupport.onTestFinish(helper, () -> {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            if (deployedCtrl.get() != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl.get());
            }
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
        });
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_ORE_RECIPE);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            BlockPos outChestPos = arena.pos(5, 1, 5);
            BlockPos outHopperPos = arena.pos(5, 2, 5);
            BlockPos asmPos = arena.pos(5, 3, 5);
            BlockPos inHopperPos = arena.pos(5, 4, 5);
            BlockPos inChestPos = arena.pos(5, 5, 5);

            arena.setBlock(outChestPos, Blocks.CHEST);
            arena.placeHopper(outHopperPos, Direction.DOWN);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            arena.placeHopper(inHopperPos, Direction.DOWN);
            arena.setBlock(inChestPos, Blocks.CHEST);

            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            // Stock mixed chest: BOM items + gravel (gravel must remain untouched!)
            CR5TestSupport.stockChest(level, inChestPos, 0, new ItemStack(Items.GRAVEL, 16));
            CR5TestSupport.stockChest(level, inChestPos, 1, new ItemStack(FFRegistry.CONTROLLER_ITEM.get(), 1));
            CR5TestSupport.stockChest(level, inChestPos, 2, new ItemStack(FFRegistry.INPUT_PORT_ITEM.get(), 1));
            CR5TestSupport.stockChest(level, inChestPos, 3, new ItemStack(FFRegistry.OUTPUT_PORT_ITEM.get(), 1));

            helper.startSequence()
                    .thenWaitUntil(() -> {
                        ChestBlockEntity outChest = (ChestBlockEntity) level.getBlockEntity(outChestPos);
                        if (outChest == null || SingleChunkArena.countItem(outChest, FFRegistry.PACKAGED_FACTORY.get()) < 1) {
                            var asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
                            var inHop = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(inHopperPos);
                            var outHop = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(outHopperPos);
                            var inCh = (ChestBlockEntity) level.getBlockEntity(inChestPos);
                            helper.fail("Waiting for hopper pipeline: outChest=" + (outChest != null ? SingleChunkArena.countAllItems(outChest) : -1)
                                    + " outHop=" + (outHop != null ? SingleChunkArena.countAllItems(outHop) : -1)
                                    + " asmMode=" + (asm != null ? asm.getMode() : null)
                                    + " asmHasOut=" + (asm != null && asm.hasBoxedOutput())
                                    + " asmBuf=" + (asm != null ? asm.getBufferedCounts() : null)
                                    + " asmMissing=" + (asm != null ? asm.getMissingBom() : null)
                                    + " inHop=" + (inHop != null ? SingleChunkArena.countAllItems(inHop) : -1)
                                    + " inChest=" + (inCh != null ? SingleChunkArena.countAllItems(inCh) : -1));
                        }
                    })
                    .thenExecute(() -> {
                        ChestBlockEntity inChest = (ChestBlockEntity) level.getBlockEntity(inChestPos);
                        var inHopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(inHopperPos);
                        int gravelRemaining = (inChest != null ? SingleChunkArena.countItem(inChest, Items.GRAVEL) : 0)
                                + (inHopper != null ? SingleChunkArena.countItem(inHopper, Items.GRAVEL) : 0);
                        helper.assertTrue(gravelRemaining == 16,
                                "Non-BOM gravel must remain untouched across input chest/hopper, got " + gravelRemaining);
                        ChestBlockEntity outChest = (ChestBlockEntity) level.getBlockEntity(outChestPos);
                        ItemStack boxed = outChest.getItem(0).copy();
                        helper.assertTrue(PackagedFactoryItem.isBoxed(boxed), "Extracted chest item must be boxed");

                        BlockPos adjOrigin = new BlockPos(chunkB.getMinBlockX() + 4, arena.baseY() + 1, chunkB.getMinBlockZ() + 4);
                        player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
                        CR5TestSupport.useBlockTopFace(helper, adjOrigin, player);

                        BlockPos ctrlPos = adjOrigin.offset(data.controllerOffset());
                        deployedCtrl.set(ctrlPos);
                        SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
                        helper.assertTrue(sealed.state() == SealState.SEALED, "Deployed boxed factory must be SEALED");
                        arena.insertCapability(sealed.inputPortPos(), Direction.UP, Items.IRON_ORE, 2);
                    })
                    .thenWaitUntil(() -> {
                        SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl.get()).orElseThrow();
                        int ingots = arena.extractCapability(sealed.outputPortPos(), Direction.UP, Items.IRON_INGOT, 64);
                        helper.assertTrue(ingots >= 1, "Deployed factory must produce ingots immediately");
                    })
                    .thenExecute(() -> {
                        CR5TestSupport.cleanupBox(level, deployedCtrl.get());
                        CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            if (deployedCtrl.get() != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl.get());
            }
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
            throw ex;
        }
    }

    public static void e2eTier2ExploitRejectionAndRecovery(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        ChunkPos chunkB = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        BlockPos deployedCtrl = null;
        try {
            arena.setBlock(arena.pos(2, 2, 2), Blocks.ENCHANTING_TABLE);
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "SecureConfigVault");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.DIAMOND_BLOCK, 4));
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Blueprint capture must reject Tier 2/blacklist box");
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(line.controllerPos());
            helper.assertTrue(ctrl != null && !ctrl.getRejectMarkers().isEmpty(),
                    "Offending coordinates must be recorded");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_BLACKLISTED),
                    "Must emit packaged_factory prompt");

            // Recover via empty packaged_factory
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            helper.assertTrue(data != null, "Missing packaged data");

            BlockPos adjOrigin = new BlockPos(chunkB.getMinBlockX() + 3, arena.baseY() + 1, chunkB.getMinBlockZ() + 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, adjOrigin, player);

            deployedCtrl = adjOrigin.offset(data.controllerOffset());
            SealBox sealed = SealDataAccess.boxByController(level, deployedCtrl).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED, "Recovered factory must be SEALED in Chunk B");

            BlockPos relChest = line.chestPos().subtract(line.box().minPos());
            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(adjOrigin.offset(relChest));
            helper.assertTrue(chest != null && chest.getCustomName() != null
                    && "SecureConfigVault".equals(chest.getCustomName().getString())
                    && SingleChunkArena.countItem(chest, Items.DIAMOND_BLOCK) == 4,
                    "Custom chest configuration must survive recovery intact");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            if (deployedCtrl != null) {
                CR5TestSupport.cleanupBox(level, deployedCtrl);
            }
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
        }
    }

    public static void e2eExportDatapackReloadManualSealLoop(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        ChunkPos chunkB = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        String exportId = "my_smelter_e2e";
        BlockPos ctrlB = new BlockPos(chunkB.getMinBlockX() + 3, arena.baseY() + 1, chunkB.getMinBlockZ() + 3);
        try {
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, line.controllerPos(), player);
            FactoryBlueprintData bpData = BlueprintItem.getBlueprintData(imprinted);
            helper.assertTrue(bpData != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, line.controllerPos());

            player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
            CommandSourceStack src = level.getServer().createCommandSourceStack()
                    .withEntity(player)
                    .withPosition(player.position());
            helper.assertTrue(CR5TestSupport.runCommand(level.getServer(), src, "biu blueprint export " + exportId).success(),
                    "Export command must succeed");
            String exportedJson = Files.readString(BlueprintExporter.resolveExportFile(exportId), StandardCharsets.UTF_8);

            try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                    level.getServer(),
                    "cr5_e2e_serverpack",
                    Map.of("data/serverpack/freezefactory/multiblocks/" + exportId + ".json", exportedJson))) {
                BlockPos originB = ctrlB.subtract(bpData.controllerOffset());
                CR5TestSupport.buildFromBlueprintData(level, bpData, originB, Rotation.NONE);
                // Empty hand activation -> matches server datapack directly!
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                CR5TestSupport.useBlockAt(helper, ctrlB, player);

                SealBox sealedB = SealDataAccess.boxByController(level, ctrlB).orElse(null);
                helper.assertTrue(sealedB != null && sealedB.state() == SealState.SEALED,
                        "Empty-hand activation in Chunk B must seal directly via exported datapack, got " + sealedB);
            }
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.cleanupBox(level, ctrlB);
            CR5TestSupport.cleanupAdjacentChunk(level, chunkB, arena.baseY(), arena.baseY() + 7);
            CR5TestSupport.cleanupExports(exportId);
        }
    }

    public static void e2eSilentPlusManualBlueprintCoexistence(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        CR5TestSupport.enableSilentFast();
        ServerLevel level = arena.level();

        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 1, 1, 1);
        BlockPos silentFurnace = arena.pos(2, 1, 2);
        AtomicReference<BlockPos> builtCtrlRef = new AtomicReference<>();
        CR5TestSupport.onTestFinish(helper, () -> {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            if (builtCtrlRef.get() != null) {
                CR5TestSupport.cleanupBox(level, builtCtrlRef.get());
            }
            FFServices.silent().wakeAt(level, silentFurnace, false);
        });
        CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack imprinted = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
        FactoryBlueprintData data = BlueprintItem.getBlueprintData(imprinted);
        helper.assertTrue(data != null, "Missing blueprint data");
        CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

        // Unsealed silent furnace cluster
        arena.setBlock(silentFurnace, Blocks.FURNACE);
        CR5TestSupport.stockFurnace(level, silentFurnace, Items.RAW_IRON, 16, Items.COAL, 16);

        // Nearby Assembler
        BlockPos asmPos = arena.pos(6, 1, 8);
        arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                .setValue(AssemblerBlock.FACING, Direction.SOUTH));
        player.setItemInHand(InteractionHand.MAIN_HAND, imprinted);
        CR5TestSupport.useBlockAt(helper, asmPos, player);
        BlockPos builtCtrl = AssemblerBlockEntity.computePlacement(asmPos, Direction.SOUTH, data)
                .candidateBox().controllerPos();
        builtCtrlRef.set(builtCtrl);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(FFServices.silent().isSilentFrozen(level, silentFurnace),
                            "Unsealed active furnace should enter silent L2");
                    helper.assertFalse(FFServices.silent().isSilentFrozen(level, asmPos),
                            "Nearby Assembler must remain exempt");
                })
                .thenExecute(() -> {
                    ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
                    helper.assertTrue(cap != null, "Missing assembler cap");
                    try (Transaction tx = Transaction.openRoot()) {
                        for (ResourceCount rc : data.bom()) {
                            cap.insert(rc.resource(), (int) rc.count(), tx);
                        }
                        tx.commit();
                    }
                })
                .thenExecuteAfter(5, () -> {
                    try {
                        SealBox built = SealDataAccess.boxByController(level, builtCtrl).orElse(null);
                        helper.assertTrue(built != null && built.state() == SealState.SEALED,
                                "Assembler-deployed factory must coexist in SEALED state alongside silent furnace");
                        helper.assertTrue(FFServices.silent().isSilentFrozen(level, silentFurnace),
                                "Silent furnace must remain silently frozen with zero interference");
                        CR5TestSupport.CommandOutcome statusOut = CR5TestSupport.runCommand(
                                level.getServer(), level.getServer().createCommandSourceStack(), "biu silent status");
                        helper.assertTrue(statusOut.success() && statusOut.returnValue() >= 1,
                                "/biu silent status must report active silent nodes");
                    } finally {
                        CR5TestSupport.cleanupBox(level, builtCtrl);
                        FFServices.silent().wakeAt(level, silentFurnace, false);
                    }
                })
                .thenSucceed();
    }
}
