package dev.jackmeds.freezefactory.test;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.jackmeds.freezefactory.api.ChunkSealData;
import dev.jackmeds.freezefactory.api.ClientMultiblockCache;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.MultiblockService;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.ResourceChannelRegistry;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.compat.jade.FFJadePlugin;
import dev.jackmeds.freezefactory.compat.kubejs.KubeJSBridge;
import dev.jackmeds.freezefactory.compat.kubejs.KubeJSMultiblockEvent;
import dev.jackmeds.freezefactory.core.AssemblerBlock;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.network.RejectionMarkersPayload;
import dev.jackmeds.freezefactory.network.RotatePreviewPayload;
import dev.jackmeds.freezefactory.network.SyncMultiblocksPayload;
import dev.jackmeds.freezefactory.profiling.MultiRecipeExecutorImpl;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintExporter;
import dev.jackmeds.freezefactory.server.PackagedFactoryService;
import dev.jackmeds.freezefactory.server.TieredAntiExploit;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import snownee.jade.api.BlockAccessor;

/**
 * Tier 5 white-box adversarial hardening &amp; regression tests for CR-5 (M5 Phase 2).
 */
public final class CR5Tier5Tests {
    private CR5Tier5Tests() {
    }

    // ------------------------------------------------------------------ Challenger #1 Specs (10)

    public static void antiexploitScopedTransientKeysRejectsCustomSpeedMultiplier(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            BlockState chestState = level.getBlockState(line.chestPos());
            ChestBlockEntity customChest = new ChestBlockEntity(line.chestPos(), chestState) {
                @Override
                protected void saveAdditional(ValueOutput output) {
                    super.saveAdditional(output);
                    output.putFloat("speed_multiplier", 2.0F);
                }
            };
            level.setBlockEntity(customChest);

            ControllerBlockEntity ctrl = CR5TestSupport.sealController(
                    helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Custom non-furnace BE with speed_multiplier must NOT pass Tier 2");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_TIER2_REJECTED),
                    "Expected CHAT_BLUEPRINT_TIER2_REJECTED");
            helper.assertTrue(ctrl.getRejectMarkers().contains(line.chestPos()),
                    "Reject markers must highlight chestPos");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitTier2LockLootTableCustomDataRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        try {
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);

            for (int subcase = 0; subcase < 4; subcase++) {
                CR5TestSupport.cleanupBox(level, line.controllerPos());
                arena.setBlock(line.chestPos(), Blocks.CHEST);
                ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(line.chestPos());
                helper.assertTrue(chest != null, "Missing chest BE for subcase " + subcase);

                ItemStack stack = new ItemStack(Items.CHEST);
                switch (subcase) {
                    case 0 -> stack.set(DataComponents.LOCK, new LockCode(
                            ItemPredicate.Builder.item().of(level.holderLookup(Registries.ITEM), Items.TRIPWIRE_HOOK).build()));
                    case 1 -> stack.set(DataComponents.CONTAINER_LOOT,
                            new SeededContainerLoot(BuiltInLootTables.SIMPLE_DUNGEON, 42L));
                    case 2 -> {
                        CompoundTag tag = new CompoundTag();
                        tag.putInt("tier2_upgrade", 1);
                        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                    }
                    default -> chest.getPersistentData().putBoolean("mod_upgrade", true);
                }
                if (subcase < 3) {
                    chest.applyComponentsFromItemStack(stack);
                    chest.setChanged();
                }

                ControllerBlockEntity ctrl = CR5TestSupport.sealController(
                        helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
                captured.clear();
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
                CR5TestSupport.useBlockAt(helper, line.controllerPos(), player);

                helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                        "Subcase " + subcase + " must reject blueprint capture");
                helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_TIER2_REJECTED),
                        "Subcase " + subcase + " expected CHAT_BLUEPRINT_TIER2_REJECTED");
                helper.assertTrue(ctrl.getRejectMarkers().contains(line.chestPos()),
                        "Subcase " + subcase + " must mark chestPos");
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
        }
    }

    public static void antiexploitCrafterDisabledSlotsVsActiveSmokerBrewingCampShelf(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // Box covering (2,1,2)..(5,2,5)
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 2, 2);
        BlockPos outPos = arena.pos(5, 1, 5);
        try {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.EAST);
            arena.placePort(outPos, false, Direction.WEST);

            BlockPos smokerPos = arena.pos(3, 1, 2);
            BlockPos brewPos = arena.pos(4, 1, 2);
            BlockPos shelfPos = arena.pos(3, 1, 3);
            BlockPos campPos = arena.pos(4, 1, 3);
            BlockPos potPos = arena.pos(3, 1, 4);
            BlockPos crafterPos = arena.pos(4, 1, 4);
            BlockPos chestPos = arena.pos(3, 1, 5);

            arena.setBlock(smokerPos, Blocks.SMOKER);
            SmokerBlockEntity smoker = (SmokerBlockEntity) level.getBlockEntity(smokerPos);
            helper.assertTrue(smoker != null, "Missing smoker");
            smoker.setItem(0, new ItemStack(Items.BEEF, 4));
            smoker.setItem(1, new ItemStack(Items.COAL_BLOCK, 1));

            arena.setBlock(brewPos, Blocks.BREWING_STAND);
            BrewingStandBlockEntity brew = (BrewingStandBlockEntity) level.getBlockEntity(brewPos);
            helper.assertTrue(brew != null, "Missing brewing stand");
            brew.setItem(0, PotionContents.createItemStack(Items.POTION, Potions.WATER));
            brew.setItem(1, PotionContents.createItemStack(Items.POTION, Potions.WATER));
            brew.setItem(2, PotionContents.createItemStack(Items.POTION, Potions.WATER));
            brew.setItem(3, new ItemStack(Items.NETHER_WART, 1));
            brew.setItem(4, new ItemStack(Items.BLAZE_POWDER, 1));

            arena.setBlock(shelfPos, Blocks.CHISELED_BOOKSHELF);
            ChiseledBookShelfBlockEntity shelf = (ChiseledBookShelfBlockEntity) level.getBlockEntity(shelfPos);
            helper.assertTrue(shelf != null, "Missing shelf");
            shelf.setItem(0, new ItemStack(Items.BOOK));

            arena.setBlock(campPos, Blocks.CAMPFIRE);
            CampfireBlockEntity campfire = (CampfireBlockEntity) level.getBlockEntity(campPos);
            helper.assertTrue(campfire != null, "Missing campfire");
            campfire.placeFood(level, null, new ItemStack(Items.BEEF));

            arena.setBlock(potPos, Blocks.DECORATED_POT);
            DecoratedPotBlockEntity pot = (DecoratedPotBlockEntity) level.getBlockEntity(potPos);
            helper.assertTrue(pot != null, "Missing pot");
            pot.setTheItem(new ItemStack(Items.DIAMOND));

            arena.setBlock(crafterPos, Blocks.CRAFTER);
            CrafterBlockEntity crafter = (CrafterBlockEntity) level.getBlockEntity(crafterPos);
            helper.assertTrue(crafter != null, "Missing crafter");
            crafter.setItem(0, new ItemStack(Items.OAK_PLANKS));
            crafter.setCraftingTicksRemaining(4);
            crafter.setTriggered(true);

            arena.setBlock(chestPos, Blocks.CHEST);
            ItemStack bundle = new ItemStack(Items.BUNDLE);
            bundle.set(DataComponents.BUNDLE_CONTENTS,
                    new BundleContents(List.of(new ItemStackTemplate(Items.DIAMOND, 32))));
            CR5TestSupport.stockChest(level, chestPos, 0, bundle);

            helper.startSequence()
                    .thenExecuteAfter(10, () -> {
                        try {
                            // Subcase A: active vanilla BEs + bundle inside chest -> Tier 1 allowed
                            CR5TestSupport.sealController(helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
                            List<Component> captured = new ArrayList<>();
                            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(
                                    helper, GameType.SURVIVAL, captured);
                            ItemStack bp = CR5TestSupport.captureBlueprintInHand(helper, ctrlPos, player);
                            List<String> bomNames = CR5TestSupport.recipeOutputNames(bp);
                            for (Item forbidden : List.of(Items.BEEF, Items.COAL_BLOCK, Items.BLAZE_POWDER,
                                    Items.NETHER_WART, Items.POTION, Items.BOOK, Items.DIAMOND, Items.BUNDLE)) {
                                helper.assertFalse(bomNames.contains(forbidden.toString()),
                                        "BOM must strip contained item " + forbidden);
                            }

                            // Subcase B1: Crafter disabled_slots -> Tier 2 rejected (slot 1 is empty so slotCanBeDisabled is true)
                            CR5TestSupport.cleanupBox(level, ctrlPos);
                            CrafterBlockEntity c2 = (CrafterBlockEntity) level.getBlockEntity(crafterPos);
                            helper.assertTrue(c2 != null, "Missing crafter after unseal");
                            c2.setSlotState(1, false);
                            ControllerBlockEntity ctrl = CR5TestSupport.sealController(
                                    helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
                            captured.clear();
                            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
                            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                                    "Crafter disabled_slots must reject Tier 2");
                            helper.assertTrue(ctrl.getRejectMarkers().contains(crafterPos),
                                    "Expected reject marker at crafterPos");

                            // Subcase B2: Lectern with WRITTEN_BOOK -> Tier 2 rejected (clear pot item before replacing block so no ItemEntity drops)
                            CR5TestSupport.cleanupBox(level, ctrlPos);
                            c2.setSlotState(1, true);
                            if (level.getBlockEntity(potPos) instanceof DecoratedPotBlockEntity prevPot) {
                                prevPot.setTheItem(ItemStack.EMPTY);
                            }
                            arena.setBlock(potPos, Blocks.LECTERN);
                            LecternBlockEntity lectern = (LecternBlockEntity) level.getBlockEntity(potPos);
                            helper.assertTrue(lectern != null, "Missing lectern");
                            ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
                            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                                    Filterable.passThrough("Manual"), "Test", 0,
                                    List.of(Filterable.passThrough(Component.literal("Content"))), true));
                            lectern.setBook(book);
                            ctrl = CR5TestSupport.sealController(
                                    helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
                            captured.clear();
                            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
                            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                                    "Lectern with written book must reject Tier 2");
                            helper.assertTrue(ctrl.getRejectMarkers().contains(potPos),
                                    "Expected reject marker at lectern");

                            // Subcase B3: DecoratedPot with sherds -> Tier 2 rejected
                            CR5TestSupport.cleanupBox(level, ctrlPos);
                            arena.setBlock(potPos, Blocks.DECORATED_POT);
                            DecoratedPotBlockEntity sherdPot = (DecoratedPotBlockEntity) level.getBlockEntity(potPos);
                            helper.assertTrue(sherdPot != null, "Missing decorated pot");
                            sherdPot.setComponents(net.minecraft.core.component.DataComponentMap.builder()
                                    .set(DataComponents.POT_DECORATIONS,
                                            PotDecorations.allBrick(level.holderLookup(Registries.ITEM)))
                                    .build());
                            sherdPot.setChanged();
                            ctrl = CR5TestSupport.sealController(
                                    helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
                            captured.clear();
                            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
                            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                                    "Decorated pot with sherds must reject Tier 2");
                            helper.assertTrue(ctrl.getRejectMarkers().contains(potPos),
                                    "Expected reject marker at decorated pot");
                        } finally {
                            CR5TestSupport.cleanupBox(level, ctrlPos);
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            throw ex;
        }
    }

    public static void antiexploitUnbuildableFluidAndItemlessBlockRejected(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 3, 2);
        BlockPos outPos = arena.pos(4, 1, 4);
        BlockPos waterPos = arena.pos(3, 2, 3);
        try {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.EAST);
            arena.placePort(outPos, false, Direction.WEST);
            for (int x = 2; x <= 4; x++) {
                for (int z = 2; z <= 4; z++) {
                    arena.setBlock(arena.pos(x, 1, z), Blocks.STONE);
                }
            }
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(outPos, false, Direction.WEST);
            arena.setBlock(arena.pos(2, 2, 3), Blocks.STONE);
            arena.setBlock(arena.pos(4, 2, 3), Blocks.STONE);
            arena.setBlock(arena.pos(3, 2, 2), Blocks.STONE);
            arena.setBlock(arena.pos(3, 2, 4), Blocks.STONE);
            arena.setBlock(waterPos, Blocks.WATER);

            ControllerBlockEntity ctrl = CR5TestSupport.sealController(
                    helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get()));
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);

            helper.assertFalse(BlueprintItem.isImprinted(player.getMainHandItem()),
                    "Fluid/itemless block must reject blueprint capture");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_BLACKLISTED),
                    "Expected CHAT_BLUEPRINT_BLACKLISTED");
            helper.assertTrue(ctrl.getRejectMarkers().contains(waterPos),
                    "Expected reject marker at waterPos");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            level.setBlock(waterPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    public static void blueprintCraftDupEdgesAndPresetHydration(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:hyd_plant",
                  "pattern": [
                    ["CI ", " O "]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_dup_hyd",
                Map.of("data/testpack/freezefactory/multiblocks/hyd_plant.json", json))) {
            var rm = level.getServer().getRecipeManager();
            FactoryBlueprintData hydrated = FFServices.multiblocks()
                    .flatMap(ms -> ms.hydrateBlueprint(level.getServer(), Identifier.parse("testpack:hyd_plant")))
                    .orElseThrow();
            ItemStack imprintedA = BlueprintItem.createImprinted(hydrated);
            ItemStack blank = new ItemStack(FFRegistry.BLUEPRINT.get());
            ItemStack presetOnly = BlueprintItem.createPreset(Identifier.parse("testpack:hyd_plant"));
            helper.assertTrue(BlueprintItem.getBlueprintData(presetOnly) == null,
                    "Preset-only item must start unhydrated");

            helper.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,
                            CraftingInput.of(2, 1, List.of(imprintedA.copy(), imprintedA.copy())), level).isEmpty(),
                    "imprinted + imprinted must NOT match");
            helper.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,
                            CraftingInput.of(2, 1, List.of(blank.copy(), blank.copy())), level).isEmpty(),
                    "blank + blank must NOT match");
            helper.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,
                            CraftingInput.of(3, 1, List.of(imprintedA.copy(), blank.copy(), new ItemStack(Items.DIRT))), level)
                    .isEmpty(),
                    "imprinted + blank + extra dirt must NOT match");

            CraftingInput stackedIn = CraftingInput.of(2, 1, List.of(imprintedA.copyWithCount(4), blank.copyWithCount(4)));
            Optional<RecipeHolder<CraftingRecipe>> stackedMatch = rm.getRecipeFor(RecipeType.CRAFTING, stackedIn, level);
            helper.assertTrue(stackedMatch.isPresent(), "Stacked imprinted + blank must match");
            ItemStack stackedOut = stackedMatch.get().value().assemble(stackedIn);
            helper.assertTrue(stackedOut.getCount() == 2, "Stacked craft output must be count 2, got " + stackedOut.getCount());
            for (ItemStack rem : stackedMatch.get().value().getRemainingItems(stackedIn)) {
                helper.assertTrue(rem.isEmpty(), "Expected empty remaining items, got " + rem);
            }

            CraftingInput presetIn = CraftingInput.of(2, 1, List.of(presetOnly.copy(), blank.copy()));
            Optional<RecipeHolder<CraftingRecipe>> presetMatch = rm.getRecipeFor(RecipeType.CRAFTING, presetIn, level);
            helper.assertTrue(presetMatch.isPresent(), "Preset-only + blank must match");
            ItemStack presetOut = presetMatch.get().value().assemble(presetIn);
            helper.assertTrue(presetOut.getCount() == 2 && BlueprintItem.getBlueprintData(presetOut) != null,
                    "Duplicating unhydrated preset must hydrate FACTORY_BLUEPRINT on output");
            helper.succeed();
        }
    }

    public static void blueprintStackCreativeFullInvAndStateGuards(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer surv = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);

            // 1. Stacked blank (count 4) + full inventory -> drops 1 imprinted ItemEntity, 3 blank remain
            for (int i = 0; i < 36; i++) {
                surv.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            }
            surv.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get(), 4));
            surv.setPos(minBox.controllerPos().getX() + 0.5, minBox.controllerPos().getY() + 1.0,
                    minBox.controllerPos().getZ() + 0.5);
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), surv);

            helper.assertTrue(surv.getMainHandItem().getCount() == 3 && !BlueprintItem.isImprinted(surv.getMainHandItem()),
                    "Expected 3 blank blueprints left in main hand");
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(minBox.controllerPos()).inflate(3),
                    e -> BlueprintItem.isImprinted(e.getItem()));
            helper.assertTrue(drops.size() == 1, "Expected 1 dropped imprinted blueprint when inventory full");
            ItemStack imprinted = drops.getFirst().getItem().copy();
            drops.forEach(Entity::discard);

            // 2. Creative capture preserves blank in hand and adds imprinted to inventory
            ServerPlayer creative = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.CREATIVE, captured);
            creative.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.BLUEPRINT.get(), 1));
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), creative);
            helper.assertTrue(!BlueprintItem.isImprinted(creative.getMainHandItem())
                            && creative.getMainHandItem().getCount() == 1,
                    "Creative capture must leave blank blueprint in hand");
            boolean invHasImprinted = false;
            for (int i = 0; i < creative.getInventory().getContainerSize(); i++) {
                if (BlueprintItem.isImprinted(creative.getInventory().getItem(i))) {
                    invHasImprinted = true;
                    break;
                }
            }
            helper.assertTrue(invHasImprinted, "Creative capture must add imprinted blueprint to inventory");

            // 3. Imprinted on SEALED/isolated controller -> CHAT_BLUEPRINT_ALREADY_IMPRINTED
            captured.clear();
            surv.getInventory().clearContent();
            surv.setItemInHand(InteractionHand.MAIN_HAND, imprinted.copy());
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), surv);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_ALREADY_IMPRINTED),
                    "Expected CHAT_BLUEPRINT_ALREADY_IMPRINTED on SEALED controller");

            // 4. Unknown preset -> CHAT_MULTIBLOCK_UNKNOWN
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            captured.clear();
            surv.setItemInHand(InteractionHand.MAIN_HAND, BlueprintItem.createPreset(Identifier.parse("testpack:missing")));
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), surv);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_MULTIBLOCK_UNKNOWN),
                    "Expected CHAT_MULTIBLOCK_UNKNOWN for missing preset");

            // 5. Port facing mismatch + REJECTED recovery
            arena.placePort(minBox.inputPortPos(), true, Direction.EAST); // wrong facing
            captured.clear();
            surv.setItemInHand(InteractionHand.MAIN_HAND, imprinted.copy());
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), surv);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_BLUEPRINT_MATCH_FAILED),
                    "Expected CHAT_BLUEPRINT_MATCH_FAILED for wrong port facing");
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(minBox.controllerPos());
            helper.assertTrue(ctrl != null && ctrl.getRejectMarkers().contains(minBox.inputPortPos()),
                    "Expected reject marker on inputPortPos");

            // Restore facing, force REJECTED via SealDataAccess, then verify imprinted blueprint recovers to SEALED
            arena.placePort(minBox.inputPortPos(), true, Direction.SOUTH);
            SealDataAccess.upsert(level, minBox.box().withState(SealState.REJECTED));
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), surv);
            SealBox recovered = SealDataAccess.boxByController(level, minBox.controllerPos()).orElseThrow();
            helper.assertTrue(recovered.state() == SealState.SEALED,
                    "Imprinted blueprint must recover REJECTED controller directly to SEALED");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void packagedDeployBoundaryLeakRollbackLossless(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.FurnaceChestLine line = CR5TestSupport.buildFurnaceChestLine(arena);
        ChunkPos adj = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        try {
            CR5TestSupport.stockFurnace(level, line.furnacePos(), Items.IRON_ORE, 32, Items.COAL, 8);
            CR5TestSupport.setBlockEntityCustomName(level, line.chestPos(), Items.CHEST, "LosslessNamedChest");
            CR5TestSupport.stockChest(level, line.chestPos(), 0, new ItemStack(Items.DIAMOND, 16));
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.RAW_IRON, 12);
            CR5TestSupport.sealController(helper, level, line.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, line.controllerPos(), player);

            // Target origin in adj chunk: chest lands at targetMin + (2,0,1), so place hopper at (3,0,1) pointing WEST
            BlockPos targetMin = new BlockPos(adj.getMinBlockX() + 2, arena.baseY() + 1, adj.getMinBlockZ() + 2);
            BlockPos leakHopperPos = targetMin.offset(3, 0, 1);
            arena.placeHopper(leakHopperPos, Direction.WEST);
            // Also place replaceable grass at targetMin to verify terrain restoration on rollback
            level.setBlock(targetMin.offset(1, 0, 0), Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_ALL);

            PackagedFactoryItem.setRotationSteps(boxed, 0);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            BlockPos supportPos = targetMin.below();
            level.setBlock(supportPos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            captured.clear();
            CR5TestSupport.useBlockTopFace(helper, supportPos, player);

            helper.assertTrue(PackagedFactoryItem.isBoxed(player.getMainHandItem()),
                    "Boxed item must NOT be consumed on BoundaryAudit rollback");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_REJECTED),
                    "Expected CHAT_REJECTED on BoundaryAudit failure");
            helper.assertTrue(level.getBlockState(targetMin).isAir(),
                    "Target controller block must be rolled back to AIR");
            helper.assertTrue(level.getBlockState(targetMin.offset(1, 0, 0)).is(Blocks.SHORT_GRASS),
                    "Replaceable SHORT_GRASS in footprint must be restored on rollback");
            helper.assertTrue(level.getBlockState(leakHopperPos).is(Blocks.HOPPER),
                    "External hopper must remain intact");
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(targetMin).inflate(5));
            helper.assertTrue(drops.isEmpty(), "Rollback must produce 0 item drops, got " + drops);
            BlockPos targetCtrlPos = targetMin.offset(PackagedFactoryItem.getFactoryData(boxed).controllerOffset());
            helper.assertTrue(SealDataAccess.boxByController(level, targetCtrlPos).isEmpty(),
                    "No dangling SealBox entry allowed after deploy rollback");

            // Remove external hopper and deploy cleanly
            level.setBlock(leakHopperPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            CR5TestSupport.useBlockTopFace(helper, supportPos, player);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Successful deploy must consume boxed item");
            SealBox deployed = SealDataAccess.boxByController(level, targetCtrlPos).orElseThrow();
            helper.assertTrue(deployed.state() == SealState.SEALED, "Deployed box must be SEALED");

            var furnace = (net.minecraft.world.level.block.entity.FurnaceBlockEntity)
                    level.getBlockEntity(targetMin.offset(1, 1, 1));
            var chest = (ChestBlockEntity) level.getBlockEntity(targetMin.offset(2, 0, 1));
            helper.assertTrue(furnace != null
                            && furnace.getItem(0).is(Items.IRON_ORE) && furnace.getItem(0).getCount() == 32
                            && furnace.getItem(1).is(Items.COAL) && furnace.getItem(1).getCount() == 8,
                    "Furnace contents must restore 1:1 after rollback retry");
            helper.assertTrue(chest != null
                            && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 16
                            && chest.getCustomName() != null
                            && "LosslessNamedChest".equals(chest.getCustomName().getString()),
                    "Chest contents and custom name must restore 1:1");
            ResourceHandler<ItemResource> inBuf = level.getCapability(Capabilities.Item.BLOCK, deployed.inputPortPos(), null);
            long restoredRawIron = inBuf != null ? SingleChunkArena.countHandlerItem(inBuf, Items.RAW_IRON) : 0L;
            helper.assertTrue(restoredRawIron == 12L, "Input port buffer must restore 12 RAW_IRON, got " + restoredRawIron);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, line.controllerPos());
            CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY() - 1, arena.baseY() + 8);
        }
    }

    public static void packagedCreativeOffhandAndSealBlacklistDeploy(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        ChunkPos adj = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer creative = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.CREATIVE, captured);

            // 1. Creative pack keeps empty box in hand, adds boxed to inventory
            creative.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.PACKAGED_FACTORY.get()));
            CR5TestSupport.useBlockAt(helper, minBox.controllerPos(), creative);
            helper.assertTrue(!PackagedFactoryItem.isBoxed(creative.getMainHandItem())
                            && creative.getMainHandItem().getCount() == 1,
                    "Creative pack must preserve empty box in main hand");
            ItemStack boxed = ItemStack.EMPTY;
            for (int i = 0; i < creative.getInventory().getContainerSize(); i++) {
                ItemStack s = creative.getInventory().getItem(i);
                if (PackagedFactoryItem.isBoxed(s)) {
                    boxed = s.copy();
                    break;
                }
            }
            helper.assertTrue(!boxed.isEmpty(), "Creative pack must put boxed item into inventory");

            // Creative deploy preserves boxed item in hand
            BlockPos creativeSupport = new BlockPos(adj.getMinBlockX() + 2, arena.baseY(), adj.getMinBlockZ() + 2);
            level.setBlock(creativeSupport, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            creative.setItemInHand(InteractionHand.MAIN_HAND, boxed.copy());
            CR5TestSupport.useBlockTopFace(helper, creativeSupport, creative);
            helper.assertTrue(PackagedFactoryItem.isBoxed(creative.getMainHandItem())
                            && creative.getMainHandItem().getCount() == 1,
                    "Creative deploy must NOT consume boxed item");
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);
            BlockPos creativeCtrl = creativeSupport.above().offset(data.controllerOffset());
            helper.assertTrue(SealDataAccess.boxByController(level, creativeCtrl)
                            .map(b -> b.state() == SealState.SEALED).orElse(false),
                    "Creative deploy must enter SEALED");

            // 2. OFF_HAND deploy via onItemUseFirst
            ServerPlayer surv = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            surv.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            surv.setItemInHand(InteractionHand.OFF_HAND, boxed.copy());
            BlockPos offhandSupport = new BlockPos(adj.getMinBlockX() + 7, arena.baseY(), adj.getMinBlockZ() + 2);
            level.setBlock(offhandSupport, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            CR5TestSupport.useBlockTopFace(helper, offhandSupport, surv, InteractionHand.OFF_HAND);
            helper.assertTrue(surv.getOffhandItem().isEmpty(), "OFF_HAND deploy must consume boxed item");
            helper.assertTrue(surv.getMainHandItem().is(Items.STICK), "MAIN_HAND stick must stay untouched");
            BlockPos offhandCtrl = offhandSupport.above().offset(data.controllerOffset());
            helper.assertTrue(SealDataAccess.boxByController(level, offhandCtrl)
                            .map(b -> b.state() == SealState.SEALED).orElse(false),
                    "OFF_HAND deploy must enter SEALED");

            // 3. SEAL_BLACKLIST palette rejection (Blocks.BEACON)
            PackagedFactoryData badData = new PackagedFactoryData(
                    data.size(), data.controllerOffset(), data.inputPortOffset(), data.inputPortFacing(),
                    data.outputPortOffset(), data.outputPortFacing(),
                    List.of(Blocks.BEACON.defaultBlockState()),
                    List.of(0, 0, 0), List.of(), List.of(), List.of(),
                    data.recipe(), data.displayStyle(), data.multiblockId());
            BlockPos badOrigin = new BlockPos(adj.getMinBlockX() + 11, arena.baseY() + 1, adj.getMinBlockZ() + 2);
            PackagedFactoryService.DeployPlan badPlan = PackagedFactoryService.planDeploy(badOrigin, Rotation.NONE, badData);
            PackagedFactoryService.DeployValidation badVal =
                    PackagedFactoryService.validateDeploy(level, badPlan, badData.palette());
            helper.assertFalse(badVal.valid(), "SEAL_BLACKLIST palette block must be rejected by validateDeploy");
            helper.assertTrue(FFLang.CHAT_PACKAGED_BLOCKED.equals(badVal.errorKey()),
                    "Expected CHAT_PACKAGED_BLOCKED for SEAL_BLACKLIST");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY() - 1, arena.baseY() + 8);
        }
    }

    public static void protectionEventsRightclickBreakPlaceAndRedstoneUnsealGuard(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:prot_plant",
                  "allow_unseal_to_blocks": false,
                  "pattern": [
                    ["CK", "I "],
                    [" O", "  "]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "K": "minecraft:chest",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos chestPos = arena.pos(3, 1, 2);
        BlockPos inPos = arena.pos(2, 1, 3);
        BlockPos airPos = arena.pos(3, 1, 3);
        BlockPos outPos = arena.pos(3, 2, 2);
        BlockPos redstonePos = ctrlPos.west();
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_prot",
                Map.of("data/testpack/freezefactory/multiblocks/prot_plant.json", json))) {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.setBlock(chestPos, Blocks.CHEST);
            arena.placePort(inPos, true, Direction.SOUTH);
            arena.placePort(outPos, false, Direction.NORTH);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED, "Expected SEALED datapack box");

            // 1. Right-click protected chest -> cancelled + CHAT_PROTECTED
            captured.clear();
            CR5TestSupport.useBlockAt(helper, chestPos, player);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PROTECTED),
                    "RightClickBlock on protected member must emit CHAT_PROTECTED");

            // 2. BreakBlockEvent on chest -> cancelled + CHAT_PROTECTED
            captured.clear();
            BreakBlockEvent breakEvt = new BreakBlockEvent(level, chestPos, level.getBlockState(chestPos), player);
            NeoForge.EVENT_BUS.post(breakEvt);
            helper.assertTrue(breakEvt.isCanceled(), "BreakBlockEvent on protected member must be cancelled");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_PROTECTED),
                    "BreakBlockEvent cancellation must emit CHAT_PROTECTED");

            // 3. EntityPlaceEvent into in-box air cell -> cancelled
            BlockSnapshot snap = BlockSnapshot.create(level.dimension(), level, airPos);
            BlockEvent.EntityPlaceEvent placeEvt = new BlockEvent.EntityPlaceEvent(
                    snap, Blocks.STONE.defaultBlockState(), player);
            NeoForge.EVENT_BUS.post(placeEvt);
            helper.assertTrue(placeEvt.isCanceled(), "EntityPlaceEvent inside protected box must be cancelled");

            // 4. Redstone rising edge with allow_unseal_to_blocks=false -> stays SEALED
            arena.setBlock(redstonePos, Blocks.REDSTONE_BLOCK);
            SealBox afterRedstone = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(afterRedstone.state() == SealState.SEALED,
                    "Redstone rising edge must NOT unseal when allow_unseal_to_blocks=false");

            // 5. Empty-hand inspect overlay on SEALED, plus PREWARM & SAMPLING overlays
            captured.clear();
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.JADE_THROUGHPUT),
                    "Empty-hand inspect on SEALED must emit JADE_THROUGHPUT");

            CR5TestSupport.cleanupBox(level, ctrlPos);
            SealControl control = FFServices.control().orElseThrow();
            control.isolate(level, sealed.withState(SealState.PREWARM).withSamplingProgress(250));
            captured.clear();
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.JADE_STATUS_PREWARM),
                    "Empty-hand inspect on PREWARM must emit JADE_STATUS_PREWARM");

            control.isolate(level, sealed.withState(SealState.SAMPLING).withSamplingProgress(500));
            captured.clear();
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.JADE_STATUS_SAMPLING),
                    "Empty-hand inspect on SAMPLING must emit JADE_STATUS_SAMPLING");
            helper.succeed();
        } finally {
            level.setBlock(redstonePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void packagedDeployedBeNbtReloadPersistence(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:persist_plant",
                  "allow_unseal_to_blocks": false,
                  "pattern": [
                    ["CI", " O"]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    },
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:gold_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:gold_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(3, 1, 2);
        BlockPos outPos = arena.pos(3, 1, 3);
        ChunkPos adj = CR5TestSupport.allocateAdjacentSingleChunk(helper, level, arena.chunkPos());
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_persist",
                Map.of("data/testpack/freezefactory/multiblocks/persist_plant.json", json))) {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.SOUTH);
            arena.placePort(outPos, false, Direction.NORTH);

            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, ctrlPos, player);
            PackagedFactoryData data = PackagedFactoryItem.getFactoryData(boxed);

            BlockPos support = new BlockPos(adj.getMinBlockX() + 3, arena.baseY(), adj.getMinBlockZ() + 3);
            level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            player.setItemInHand(InteractionHand.MAIN_HAND, boxed);
            CR5TestSupport.useBlockTopFace(helper, support, player);

            BlockPos deployedCtrlPos = support.above().offset(data.controllerOffset());
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(deployedCtrlPos);
            helper.assertTrue(ctrl != null, "Missing deployed ControllerBlockEntity");
            CompoundTag saved = ctrl.saveCustomOnly(level.registryAccess());

            ControllerBlockEntity reloaded = new ControllerBlockEntity(deployedCtrlPos, FFRegistry.CONTROLLER.get().defaultBlockState());
            try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(
                    () -> "cr5_t5_ctrl_reload", LogUtils.getLogger())) {
                reloaded.loadCustomOnly(TagValueInput.create(reporter, level.registryAccess(), saved));
            }
            helper.assertTrue(reloaded.isOwned(), "Reloaded controller must preserve owned=true");
            helper.assertTrue(Identifier.parse("testpack:persist_plant").equals(reloaded.getMultiblockId().orElse(null)),
                    "Reloaded controller must preserve multiblockId");
            helper.assertFalse(reloaded.isAllowUnsealToBlocks(), "Reloaded controller must preserve allowUnsealToBlocks=false");
            helper.assertTrue(reloaded.getActiveMultiRecipes().size() == 2, "Reloaded controller must preserve 2 multi-recipes");
            helper.assertTrue(reloaded.getLastState() == SealState.SEALED, "Reloaded controller must preserve SEALED");

            ChunkSealData chunkData = SealDataAccess.get(level.getChunk(adj.x(), adj.z()));
            DataResult<Tag> encoded = ChunkSealData.MAP_CODEC.codec().encodeStart(
                    level.registryAccess().createSerializationContext(NbtOps.INSTANCE), chunkData);
            ChunkSealData decoded = ChunkSealData.MAP_CODEC.codec().parse(
                    level.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                    encoded.result().orElseThrow()).result().orElseThrow();
            helper.assertTrue(decoded.equals(chunkData), "ChunkSealData MAP_CODEC roundtrip must be lossless");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            CR5TestSupport.cleanupAdjacentChunk(level, adj, arena.baseY() - 1, arena.baseY() + 8);
        }
    }

    // ------------------------------------------------------------------ Challenger #2 Specs (13)

    public static void assemblerNestedTxAndBlueprintSwapRefund(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // Blueprint A: 2 hoppers + 1 furnace (+ ctrl, inPort, outPort)
        BlockPos ctrlA = arena.pos(2, 1, 2);
        BlockPos inA = arena.pos(2, 2, 2);
        BlockPos outA = arena.pos(4, 1, 3);
        BlockPos minCtrl = arena.pos(7, 1, 2);
        try {
            arena.setBlock(ctrlA, FFRegistry.CONTROLLER.get());
            arena.placePort(inA, true, Direction.EAST);
            arena.placePort(outA, false, Direction.WEST);
            arena.placeHopper(arena.pos(3, 1, 2), Direction.EAST);
            arena.placeHopper(arena.pos(4, 1, 2), Direction.DOWN);
            arena.setBlock(arena.pos(3, 1, 3), Blocks.FURNACE);
            CR5TestSupport.sealController(helper, level, ctrlA, CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack bpA = CR5TestSupport.captureBlueprintInHand(helper, ctrlA, player).copy();
            CR5TestSupport.cleanupBox(level, ctrlA);
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 7, 1, 2);
            CR5TestSupport.sealController(helper, level, minCtrl, CR5TestSupport.IRON_SMELT_RECIPE);
            ItemStack bpMin = CR5TestSupport.captureBlueprintInHand(helper, minCtrl, player).copy();
            CR5TestSupport.cleanupBox(level, minCtrl);
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            BlockPos asmPos = arena.pos(7, 1, 8);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            player.setItemInHand(InteractionHand.MAIN_HAND, bpA.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            ResourceHandler<ItemResource> readOnly = level.getCapability(Capabilities.Item.BLOCK, asmPos, null);
            helper.assertTrue(cap != null && readOnly != null, "Missing capabilities");

            // SidedHandler boundary checks: negative index, OOB index, read-only null side
            boolean negThrew = false;
            try {
                cap.getResource(-1);
            } catch (IndexOutOfBoundsException ex) {
                negThrew = true;
            }
            helper.assertTrue(negThrew, "Negative slot index must throw IndexOutOfBoundsException");
            helper.assertTrue(cap.getResource(cap.size() + 5).isEmpty() && cap.getAmountAsLong(cap.size() + 5) == 0L,
                    "OOB slot index must return EMPTY / 0");
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(readOnly.insert(ItemResource.of(Items.HOPPER), 1, tx) == 0,
                        "Null-side readOnlyHandler must reject insert");
            }
            helper.assertTrue(cap.getCapacityAsLong(1, ItemResource.EMPTY) > 0L,
                    "getCapacityAsLong(slot, EMPTY) must return positive capacity for missing BOM");

            // Nested transaction: outer commits 1 hopper, inner aborts 1 furnace
            try (Transaction tx1 = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx1) == 1, "Expected 1 hopper in tx1");
                try (Transaction tx2 = Transaction.open(tx1)) {
                    helper.assertTrue(cap.insert(ItemResource.of(Items.FURNACE), 1, tx2) == 1, "Expected 1 furnace in tx2");
                    // abort tx2 without commit
                }
                tx1.commit();
            }
            helper.assertTrue(asm.getBufferedCounts().getOrDefault(ItemResource.of(Items.HOPPER), 0L) == 1L
                            && asm.getBufferedCounts().getOrDefault(ItemResource.of(Items.FURNACE), 0L) == 0L,
                    "Nested aborted tx2 must roll back furnace while outer tx1 commits hopper");

            // Insert 1 more hopper -> 2 hoppers buffered
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx) == 1, "Expected 2nd hopper");
                tx.commit();
            }

            // Remove blueprint with space in player inventory -> hoppers refunded, bomBuffer cleared!
            player.getInventory().clearContent();
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertTrue(!asm.hasBlueprint() && asm.getBufferedCounts().isEmpty(),
                    "tryRemoveBlueprint must clear bomBuffer");
            int refundedHoppers = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(Items.HOPPER)) {
                    refundedHoppers += s.getCount();
                }
            }
            helper.assertTrue(refundedHoppers == 2, "Expected 2 refunded hoppers in inventory, got " + refundedHoppers);

            // Also verify drop when inventory fills up on swap removal (1 hopper fills empty hand slot, 1 furnace + bp drop)
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, bpA.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx) == 1, "Expected 1 hopper");
                helper.assertTrue(cap.insert(ItemResource.of(Items.FURNACE), 1, tx) == 1, "Expected 1 furnace");
                tx.commit();
            }
            for (int i = 0; i < 36; i++) {
                player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            }
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            List<ItemEntity> allDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(asmPos).inflate(5));
            List<ItemEntity> furnaceDrops = allDrops.stream().filter(e -> e.getItem().is(Items.FURNACE)).toList();
            helper.assertTrue(furnaceDrops.size() == 1 && furnaceDrops.getFirst().getItem().getCount() == 1,
                    "Full inventory removal must drop overflow 1 furnace; allDrops="
                            + allDrops.stream().map(e -> e.getItem().toString()).toList()
                            + " hasBp=" + asm.hasBlueprint() + " bom=" + asm.getBufferedCounts());
            allDrops.forEach(Entity::discard);

            // Partial-stack overflow refund: 1 slot with 63 Items.STONE + remaining slots filled with Items.DIRT,
            // refunding 64 Items.STONE -> partial slot reaches 64 and remaining 63 Items.STONE drop (zero voided)
            FactoryBlueprintData partialBpData = new FactoryBlueprintData(
                    Optional.empty(), Optional.empty(), new BlockPos(1, 1, 3),
                    BlockPos.ZERO, new BlockPos(0, 0, 1), Direction.SOUTH, new BlockPos(0, 0, 2), Direction.NORTH,
                    List.of(FFRegistry.CONTROLLER.get().defaultBlockState(),
                            FFRegistry.INPUT_PORT.get().defaultBlockState(),
                            FFRegistry.OUTPUT_PORT.get().defaultBlockState()),
                    List.of(0, 1, 2),
                    List.of(new ResourceCount(ItemResource.of(Items.HOPPER), 1L),
                            new ResourceCount(ItemResource.of(Items.STONE), 65L)),
                    CR5TestSupport.IRON_SMELT_RECIPE, SealDisplayStyle.MONOCHROME);
            ItemStack partialBp = BlueprintItem.createImprinted(partialBpData);

            // Subcase A: Sneak+RC empty hand (34 Dirt + 1x63 Stone + empty hand slot 0; bomBuffer = 1 Hopper + 64 Stone)
            player.getInventory().clearContent();
            player.getInventory().setSelectedSlot(0);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, partialBp.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.HOPPER), 1, tx) == 1,
                        "Expected 1 hopper in bomBuffer for partial-stack Sneak+RC subcase");
                helper.assertTrue(cap.insert(ItemResource.of(Items.STONE), 64, tx) == 64,
                        "Expected 64 stone in bomBuffer for partial-stack Sneak+RC subcase");
                tx.commit();
            }
            for (int i = 1; i < 35; i++) {
                player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            }
            player.getInventory().setItem(35, new ItemStack(Items.STONE, 63));
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertTrue(!asm.hasBlueprint() && asm.getBufferedCounts().isEmpty(),
                    "Partial-stack Sneak+RC removal must clear blueprint and bomBuffer");
            helper.assertTrue(player.getInventory().getItem(35).is(Items.STONE)
                            && player.getInventory().getItem(35).getCount() == 64,
                    "Partial slot 35 must reach 64 stone on Sneak+RC removal, got "
                            + player.getInventory().getItem(35));
            List<ItemEntity> partialDropsA = level.getEntitiesOfClass(ItemEntity.class, new AABB(asmPos).inflate(5));
            int droppedStoneA = partialDropsA.stream()
                    .filter(e -> e.getItem().is(Items.STONE))
                    .mapToInt(e -> e.getItem().getCount())
                    .sum();
            helper.assertTrue(droppedStoneA == 63,
                    "Expected 63 remaining stone dropped on Sneak+RC removal, got " + droppedStoneA);
            partialDropsA.forEach(Entity::discard);

            // Subcase B: Exact 35 Dirt slots + 1 slot with 63 Stone + 64 Stone in bomBuffer via tryRemoveBlueprint
            player.getInventory().clearContent();
            player.getInventory().setSelectedSlot(0);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, partialBp.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            try (Transaction tx = Transaction.openRoot()) {
                helper.assertTrue(cap.insert(ItemResource.of(Items.STONE), 64, tx) == 64,
                        "Expected 64 stone in bomBuffer for partial-stack tryRemoveBlueprint subcase");
                tx.commit();
            }
            for (int i = 0; i < 35; i++) {
                player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            }
            player.getInventory().setItem(35, new ItemStack(Items.STONE, 63));
            InteractionResult removeRes = asm.tryRemoveBlueprint(level, player);
            helper.assertTrue(removeRes == InteractionResult.SUCCESS_SERVER
                            && !asm.hasBlueprint() && asm.getBufferedCounts().isEmpty(),
                    "tryRemoveBlueprint must succeed and clear bomBuffer");
            helper.assertTrue(player.getInventory().getItem(35).is(Items.STONE)
                            && player.getInventory().getItem(35).getCount() == 64,
                    "Partial slot 35 must reach 64 stone, got " + player.getInventory().getItem(35));
            List<ItemEntity> partialDropsB = level.getEntitiesOfClass(ItemEntity.class, new AABB(asmPos).inflate(5));
            int droppedStoneB = partialDropsB.stream()
                    .filter(e -> e.getItem().is(Items.STONE))
                    .mapToInt(e -> e.getItem().getCount())
                    .sum();
            helper.assertTrue(droppedStoneB == 63,
                    "Expected 63 remaining stone dropped as ItemEntity, got " + droppedStoneB);
            partialDropsB.forEach(Entity::discard);

            // Insert minimal blueprint and confirm 0 leftover hoppers & clean deploy
            player.getInventory().clearContent();
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, bpMin.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : BlueprintItem.getBlueprintData(bpMin).bom()) {
                    cap.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }
            helper.startSequence()
                    .thenExecuteAfter(5, () -> {
                        try {
                            AssemblerBlockEntity.PlacementPlan plan = AssemblerBlockEntity.computePlacement(
                                    asmPos, Direction.SOUTH, BlueprintItem.getBlueprintData(bpMin));
                            SealBox sealed = SealDataAccess.boxByController(level, plan.candidateBox().controllerPos())
                                    .orElse(null);
                            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                                    "Minimal blueprint must deploy cleanly after swap");
                            helper.assertTrue(asm.getBufferedCounts().isEmpty(),
                                    "bomBuffer must be empty after deploy");
                        } finally {
                            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, ctrlA);
            CR5TestSupport.cleanupBox(level, minCtrl);
            throw ex;
        }
    }

    public static void assembler4WayRotationAndHandInsertExtract(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // Asymmetric 3x2x2: ctrl=(2,1,2), inPort=(4,1,2) WEST, outPort=(2,2,3) NORTH
        BlockPos srcCtrl = arena.pos(2, 1, 2);
        BlockPos srcIn = arena.pos(4, 1, 2);
        BlockPos srcOut = arena.pos(2, 2, 3);
        try {
            arena.setBlock(srcCtrl, FFRegistry.CONTROLLER.get());
            arena.placePort(srcIn, true, Direction.WEST);
            arena.placePort(srcOut, false, Direction.NORTH);
            CR5TestSupport.sealController(helper, level, srcCtrl, CR5TestSupport.IRON_SMELT_RECIPE);

            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            ItemStack bp = CR5TestSupport.captureBlueprintInHand(helper, srcCtrl, player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(bp);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, srcCtrl);

            for (Direction facing : List.of(Direction.NORTH, Direction.EAST, Direction.WEST, Direction.SOUTH)) {
                CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);
                BlockPos asmPos = arena.pos(7, 1, 7);
                arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                        .setValue(AssemblerBlock.FACING, facing));
                AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
                helper.assertTrue(asm != null, "Missing assembler for " + facing);

                player.setShiftKeyDown(false);
                player.setItemInHand(InteractionHand.MAIN_HAND, bp.copy());
                CR5TestSupport.useBlockAt(helper, asmPos, player);

                // Empty-hand status overlay while missing BOM
                captured.clear();
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                CR5TestSupport.useBlockAt(helper, asmPos, player);
                helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_ASSEMBLER_STATUS),
                        "Empty-hand click must emit CHAT_ASSEMBLER_STATUS for " + facing);

                // Insert BOM directly from player hand (tryInsertFromHand)
                for (ResourceCount rc : data.bom()) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, rc.resource().toStack((int) rc.count()));
                    CR5TestSupport.useBlockAt(helper, asmPos, player);
                    helper.assertTrue(player.getMainHandItem().isEmpty(),
                            "tryInsertFromHand must consume BOM stack for " + rc.resource());
                }

                AssemblerBlockEntity.PlacementPlan plan =
                        AssemblerBlockEntity.computePlacement(asmPos, facing, data);
                SealBox sealed = SealDataAccess.boxByController(level, plan.candidateBox().controllerPos()).orElse(null);
                helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                        "Hand-fed assembler facing " + facing + " must deploy into SEALED");
                Direction expectedIn = plan.rotation().rotate(data.inputPortFacing());
                Direction expectedOut = plan.rotation().rotate(data.outputPortFacing());
                helper.assertTrue(level.getBlockState(plan.candidateBox().inputPortPos()).getValue(PortBlock.FACING) == expectedIn,
                        "Rotated input port facing mismatch for " + facing);
                helper.assertTrue(level.getBlockState(plan.candidateBox().outputPortPos()).getValue(PortBlock.FACING) == expectedOut,
                        "Rotated output port facing mismatch for " + facing);
                CR5TestSupport.cleanupBox(level, plan.candidateBox().controllerPos());
            }

            // Toggle to BOX_OUTPUT, feed via hand, and extract output via empty-hand right-click
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);
            BlockPos asmPos = arena.pos(7, 1, 7);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.NORTH));
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, bp.copy());
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            for (ResourceCount rc : data.bom()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, rc.resource().toStack((int) rc.count()));
                CR5TestSupport.useBlockAt(helper, asmPos, player);
            }
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            captured.clear();
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(captured, FFLang.CHAT_ASSEMBLER_OUTPUT_TAKEN),
                    "Empty-hand click on finished BOX_OUTPUT must emit CHAT_ASSEMBLER_OUTPUT_TAKEN");
            boolean hasBoxed = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (PackagedFactoryItem.isBoxed(player.getInventory().getItem(i))) {
                    hasBoxed = true;
                    break;
                }
            }
            helper.assertTrue(hasBoxed, "tryExtractOutput must give boxed packaged_factory to player");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, srcCtrl);
        }
    }

    public static void assemblerBoundaryLeakRollbackAndFullBreakDrops(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        // Blueprint with a Chest on the surface (3x1x3) so an adjacent Hopper triggers BoundaryAudit failure
        BlockPos srcCtrl = arena.pos(2, 1, 2);
        BlockPos srcIn = arena.pos(2, 1, 3);
        BlockPos srcOut = arena.pos(3, 1, 4);
        BlockPos srcChest = arena.pos(3, 1, 2);
        try {
            arena.setBlock(srcCtrl, FFRegistry.CONTROLLER.get());
            arena.placePort(srcIn, true, Direction.SOUTH);
            arena.placePort(srcOut, false, Direction.NORTH);
            arena.setBlock(srcChest, Blocks.CHEST);
            CR5TestSupport.sealController(helper, level, srcCtrl, CR5TestSupport.IRON_SMELT_RECIPE);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack bp = CR5TestSupport.captureBlueprintInHand(helper, srcCtrl, player);
            FactoryBlueprintData data = BlueprintItem.getBlueprintData(bp);
            helper.assertTrue(data != null, "Missing blueprint data");
            CR5TestSupport.cleanupBox(level, srcCtrl);
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            // Part 1: Assembler DEPLOY_IN_PLACE with external hopper next to surface chest
            BlockPos asm1Pos = arena.pos(6, 1, 10);
            arena.setBlock(asm1Pos, FFRegistry.ASSEMBLER.get().defaultBlockState()
                    .setValue(AssemblerBlock.FACING, Direction.SOUTH));
            AssemblerBlockEntity asm1 = (AssemblerBlockEntity) level.getBlockEntity(asm1Pos);
            helper.assertTrue(asm1 != null, "Missing asm1");
            AssemblerBlockEntity.PlacementPlan plan1 =
                    AssemblerBlockEntity.computePlacement(asm1Pos, Direction.SOUTH, data);
            // Chest is at (1,0,0) in canonical NORTH -> worldMin + (1,0,0), so place hopper north of it
            BlockPos chestLanding = plan1.worldMin().offset(1, 0, 0);
            BlockPos leakHopper = chestLanding.north();
            arena.placeHopper(leakHopper, Direction.SOUTH);
            // Put replaceable grass inside footprint
            level.setBlock(plan1.worldMin(), Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_ALL);

            player.setItemInHand(InteractionHand.MAIN_HAND, bp.copy());
            CR5TestSupport.useBlockAt(helper, asm1Pos, player);
            ResourceHandler<ItemResource> cap1 = level.getCapability(Capabilities.Item.BLOCK, asm1Pos, Direction.UP);
            try (Transaction tx = Transaction.openRoot()) {
                for (ResourceCount rc : data.bom()) {
                    cap1.insert(rc.resource(), (int) rc.count(), tx);
                }
                tx.commit();
            }

            // Part 2: Second Assembler in BOX_OUTPUT holding blueprint + boxed output + 100 stone (2 stacks)
            BlockPos asm2Pos = arena.pos(12, 1, 12);
            arena.setBlock(asm2Pos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm2 = (AssemblerBlockEntity) level.getBlockEntity(asm2Pos);
            helper.assertTrue(asm2 != null, "Missing asm2");
            // Create a dummy 100-stone blueprint to test >64 stack splitting on break
            FactoryBlueprintData stoneBpData = new FactoryBlueprintData(
                    Optional.empty(), Optional.empty(), new BlockPos(1, 1, 3),
                    BlockPos.ZERO, new BlockPos(0, 0, 1), Direction.SOUTH, new BlockPos(0, 0, 2), Direction.NORTH,
                    List.of(FFRegistry.CONTROLLER.get().defaultBlockState(),
                            FFRegistry.INPUT_PORT.get().defaultBlockState(),
                            FFRegistry.OUTPUT_PORT.get().defaultBlockState()),
                    List.of(0, 1, 2),
                    List.of(new ResourceCount(ItemResource.of(Items.STONE), 101L)),
                    CR5TestSupport.IRON_SMELT_RECIPE, SealDisplayStyle.MONOCHROME);
            ItemStack stoneBp = BlueprintItem.createImprinted(stoneBpData);
            player.setItemInHand(InteractionHand.MAIN_HAND, stoneBp);
            CR5TestSupport.useBlockAt(helper, asm2Pos, player);
            ResourceHandler<ItemResource> cap2 = level.getCapability(Capabilities.Item.BLOCK, asm2Pos, Direction.UP);
            try (Transaction tx = Transaction.openRoot()) {
                cap2.insert(ItemResource.of(Items.STONE), 100, tx);
                tx.commit();
            }
            // Inject boxed output via NBT load to also test outputStack + blueprint + >64 BOM simultaneously
            CompoundTag asm2Tag = asm2.saveWithoutMetadata(level.registryAccess());
            ItemStack boxedSample = PackagedFactoryItem.createBoxed(new PackagedFactoryData(
                    data.size(), data.controllerOffset(), data.inputPortOffset(), data.inputPortFacing(),
                    data.outputPortOffset(), data.outputPortFacing(), data.palette(), data.stateIndices(),
                    List.of(), List.of(), List.of(), data.recipe(), data.displayStyle(), Optional.empty()));
            asm2Tag.store("output_stack", ItemStack.CODEC, level.registryAccess().createSerializationContext(NbtOps.INSTANCE), boxedSample);
            try (ProblemReporter.ScopedCollector rep = new ProblemReporter.ScopedCollector(() -> "asm2", LogUtils.getLogger())) {
                asm2.loadWithComponents(TagValueInput.create(rep, level.registryAccess(), asm2Tag));
            }
            level.destroyBlock(asm2Pos, true);

            List<ItemEntity> asm2Drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(asm2Pos).inflate(2));
            int droppedBp = 0;
            int droppedBoxed = 0;
            int droppedStone = 0;
            int droppedAsm = 0;
            for (ItemEntity ie : asm2Drops) {
                ItemStack s = ie.getItem();
                if (s.is(FFRegistry.BLUEPRINT.get())) droppedBp += s.getCount();
                else if (s.is(FFRegistry.PACKAGED_FACTORY.get())) droppedBoxed += s.getCount();
                else if (s.is(Items.STONE)) droppedStone += s.getCount();
                else if (s.is(FFRegistry.ASSEMBLER_ITEM.get())) droppedAsm += s.getCount();
            }
            helper.assertTrue(droppedAsm == 1 && droppedBp == 1 && droppedBoxed == 1 && droppedStone == 100,
                    "Expected 1 asm + 1 bp + 1 boxed + 100 stone, got asm=" + droppedAsm
                            + " bp=" + droppedBp + " boxed=" + droppedBoxed + " stone=" + droppedStone);

            helper.startSequence()
                    .thenExecuteAfter(45, () -> {
                        try {
                            helper.assertTrue(level.getBlockState(plan1.worldMin()).is(Blocks.SHORT_GRASS),
                                    "Replaceable grass must be restored and NOT wiped across 45 ticks");
                            helper.assertTrue(asm1.isBomComplete(),
                                    "BOM must NOT be consumed on BoundaryAudit rollback");
                            helper.assertTrue(SealDataAccess.boxByController(level, plan1.candidateBox().controllerPos()).isEmpty(),
                                    "No stale REJECTED SealBox allowed after BoundaryAudit rollback");

                            // Remove hopper and pulse redstone -> deploys cleanly!
                            level.setBlock(leakHopper, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                            asm1.onRedstone(level, true);
                            SealBox sealed = SealDataAccess.boxByController(level, plan1.candidateBox().controllerPos())
                                    .orElse(null);
                            helper.assertTrue(sealed != null && sealed.state() == SealState.SEALED,
                                    "Redstone pulse after removing leak must deploy into SEALED");
                        } finally {
                            CR5TestSupport.cleanupBox(level, plan1.candidateBox().controllerPos());
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, srcCtrl);
            throw ex;
        }
    }

    public static void assemblerAndControllerNbtPersistenceRoundtrip(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:nbt_roundtrip",
                  "allow_unseal_to_blocks": false,
                  "pattern": [
                    ["CI", " O"]
                  ],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    },
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:gold_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:gold_ingot"}, "count": 1}],
                      "ticks": 100
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(3, 1, 2);
        BlockPos outPos = arena.pos(3, 1, 3);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_nbt_rt",
                Map.of("data/testpack/freezefactory/multiblocks/nbt_roundtrip.json", json))) {
            FFConfig.setOverride(FFConfig.Key.POLL_TICKS, 10);
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.SOUTH);
            arena.placePort(outPos, false, Direction.NORTH);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            arena.insertCapability(inPos, Direction.UP, Items.IRON_ORE, 2);
            arena.insertCapability(inPos, Direction.UP, Items.GOLD_ORE, 1);

            // Also prepare Assembler in BOX_OUTPUT with blueprint + partial bomBuffer + outputStack
            BlockPos asmPos = arena.pos(7, 1, 7);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");
            asm.cycleMode(level, null); // BOX_OUTPUT
            ItemStack presetBp = BlueprintItem.createPreset(Identifier.parse("testpack:nbt_roundtrip"));
            player.setItemInHand(InteractionHand.MAIN_HAND, presetBp);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            ResourceHandler<ItemResource> asmCap = level.getCapability(Capabilities.Item.BLOCK, asmPos, Direction.UP);
            try (Transaction tx = Transaction.openRoot()) {
                asmCap.insert(ItemResource.of(FFRegistry.CONTROLLER_ITEM.get()), 1, tx);
                tx.commit();
            }

            helper.startSequence()
                    .thenExecuteAfter(45, () -> {
                        try {
                            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
                            helper.assertTrue(ctrl != null, "Missing controller");
                            CompoundTag ctrlTag = ctrl.saveWithoutMetadata(level.registryAccess());
                            ControllerBlockEntity restoredCtrl = new ControllerBlockEntity(
                                    ctrlPos, FFRegistry.CONTROLLER.get().defaultBlockState());
                            try (ProblemReporter.ScopedCollector rep = new ProblemReporter.ScopedCollector(
                                    () -> "ctrl_rt", LogUtils.getLogger())) {
                                restoredCtrl.loadWithComponents(TagValueInput.create(rep, level.registryAccess(), ctrlTag));
                            }
                            helper.assertTrue(Identifier.parse("testpack:nbt_roundtrip")
                                            .equals(restoredCtrl.getMultiblockId().orElse(null)),
                                    "Controller NBT roundtrip must preserve multiblockId");
                            helper.assertFalse(restoredCtrl.isAllowUnsealToBlocks(),
                                    "Controller NBT roundtrip must preserve allowUnsealToBlocks=false");
                            helper.assertTrue(restoredCtrl.getActiveMultiRecipes().size() == 2,
                                    "Controller NBT roundtrip must preserve 2 recipes");
                            var exec = (dev.jackmeds.freezefactory.api.MultiRecipeExecutor) restoredCtrl.getActiveExecutor();
                            helper.assertTrue(exec != null && exec.completedCycles(0) >= 1 && exec.progressTicks(1) > 0,
                                    "Restored MultiRecipeExecutor must preserve completedCycles(0) and partial progressTicks(1)");

                            CompoundTag asmTag = asm.saveWithoutMetadata(level.registryAccess());
                            AssemblerBlockEntity restoredAsm = new AssemblerBlockEntity(
                                    asmPos, FFRegistry.ASSEMBLER.get().defaultBlockState());
                            try (ProblemReporter.ScopedCollector rep = new ProblemReporter.ScopedCollector(
                                    () -> "asm_rt", LogUtils.getLogger())) {
                                restoredAsm.loadWithComponents(TagValueInput.create(rep, level.registryAccess(), asmTag));
                            }
                            helper.assertTrue(restoredAsm.getMode() == AssemblerBlockEntity.Mode.BOX_OUTPUT
                                            && restoredAsm.hasBlueprint()
                                            && restoredAsm.getBufferedCounts()
                                            .getOrDefault(ItemResource.of(FFRegistry.CONTROLLER_ITEM.get()), 0L) == 1L,
                                    "Assembler NBT roundtrip must preserve mode, blueprint, and bomBuffer");
                        } finally {
                            CR5TestSupport.cleanupBox(level, ctrlPos);
                        }
                    })
                    .thenSucceed();
        } catch (RuntimeException ex) {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            throw ex;
        }
    }

    public static void tier2LockLootCrafterActiveBeAndModdedTransientExploit(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 2, 2);
        BlockPos outPos = arena.pos(4, 1, 4);
        BlockPos asmPos = arena.pos(3, 1, 3);
        try {
            // Capture a minimal blueprint first at (8,1,2), then clear chunk before placing box ports
            CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 8, 1, 2);
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, new ArrayList<>());
            ItemStack bp = CR5TestSupport.captureBlueprintInHand(helper, minBox.controllerPos(), player);
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
            CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);

            // Assembler holding blueprint inside sealed box must be rejected by Tier 2
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(inPos, true, Direction.EAST);
            arena.placePort(outPos, false, Direction.WEST);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");

            player.setItemInHand(InteractionHand.MAIN_HAND, bp);
            CR5TestSupport.useBlockAt(helper, asmPos, player);
            SealBox box = SealBox.fromThreePoints(ctrlPos, inPos, outPos);
            TieredAntiExploit.AuditOutcome asmOutcome = TieredAntiExploit.inspectBox(level, box);
            helper.assertFalse(asmOutcome.allowed(),
                    "AssemblerBlockEntity holding a blueprint inside box must be rejected by Tier 2");
            helper.assertTrue(asmOutcome.offendingPositions().contains(asmPos),
                    "Offending positions must contain assembler");

            // Also verify Chest with "Fuel": 100 via save/load roundtrip is rejected (BrewingStand key scoped!)
            arena.setBlock(asmPos, Blocks.CHEST);
            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(chest != null, "Missing chest");
            ChestBlockEntity fuelChest = new ChestBlockEntity(asmPos, level.getBlockState(asmPos)) {
                @Override
                protected void saveAdditional(ValueOutput output) {
                    super.saveAdditional(output);
                    output.putInt("Fuel", 100);
                }
            };
            level.setBlockEntity(fuelChest);
            TieredAntiExploit.AuditOutcome fuelOutcome = TieredAntiExploit.inspectBox(level, box);
            helper.assertFalse(fuelOutcome.allowed(),
                    "Non-BrewingStand BE with 'Fuel' key must fail Tier 2 after key scoping");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            CR5TestSupport.cleanupBox(level, arena.pos(8, 1, 2));
        }
    }

    public static void datapackDuplicateIdEmptyRecipesAndAsymmetricTagRotation(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String dupA = """
                {
                  "id": "testpack:dup_target",
                  "pattern": [["CI ", " O "]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [{"inputs": [], "outputs": [], "ticks": 20}]
                }
                """;
        String dupZ = """
                {
                  "id": "testpack:dup_target",
                  "default_display_style": "glint",
                  "pattern": [["CI ", " O "]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [{"inputs": [], "outputs": [], "ticks": 40}]
                }
                """;
        String emptyRecipes = """
                {
                  "id": "testpack:empty_recipes",
                  "pattern": [["CI", " O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": []
                }
                """;
        // Asymmetric 3x2x2 with explicit space key (" ": glass) + #minecraft:logs[axis=x] + Furnace[facing=north]
        String asym = """
                {
                  "id": "testpack:asym_tag",
                  "pattern": [
                    ["CLF", "I  "],
                    [" O ", "   "]
                  ],
                  "key": {
                    " ": "minecraft:glass",
                    "C": "freezefactory:controller",
                    "L": {"tag": "#minecraft:logs", "properties": {"axis": "x"}},
                    "F": {"block": "minecraft:furnace", "properties": {"facing": "north"}},
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(6, 1, 6);
        try (CR5TestSupport.TempDatapack dp = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_dp_edges",
                Map.of(
                        "data/testpack/freezefactory/multiblocks/a_first.json", dupA,
                        "data/testpack/freezefactory/multiblocks/z_second.json", dupZ,
                        "data/testpack/freezefactory/multiblocks/bad_empty.json", emptyRecipes,
                        "data/testpack/freezefactory/multiblocks/asym_tag.json", asym))) {
            MultiblockService ms = FFServices.multiblocks().orElseThrow();
            MultiblockDefinition win1 = ms.getDefinition(level.getServer(), Identifier.parse("testpack:dup_target"))
                    .orElseThrow();
            helper.assertTrue(win1.defaultDisplayStyle() == SealDisplayStyle.GLINT_OVERLAY
                            && win1.recipes().getFirst().ticks() == 40L,
                    "Sorted filename order must deterministically pick z_second.json");
            helper.assertTrue(ms.getDefinition(level.getServer(), Identifier.parse("testpack:empty_recipes")).isEmpty(),
                    "Empty recipes array must be rejected and isolated");

            // Reload again to verify deterministic winner stability
            dp.updateFilesAndReload(Map.of(), List.of());
            MultiblockDefinition win2 = ms.getDefinition(level.getServer(), Identifier.parse("testpack:dup_target"))
                    .orElseThrow();
            helper.assertTrue(win2.equals(win1), "Duplicate ID resolution must be deterministic across reloads");

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            // Build asym_tag in CLOCKWISE_90 and COUNTERCLOCKWISE_90
            for (Rotation rot : List.of(Rotation.CLOCKWISE_90, Rotation.COUNTERCLOCKWISE_90)) {
                CR5TestSupport.clearChunkColumn(level, arena.chunkPos(), arena.baseY(), arena.baseY() + 7);
                BlockPos size = new BlockPos(3, 2, 2);
                BlockPos rotCtrl = FactoryBlueprintData.rotateOffset(BlockPos.ZERO, size, rot);
                BlockPos worldMin = ctrlPos.subtract(rotCtrl);
                for (int y = 0; y < 2; y++) {
                    for (int z = 0; z < 2; z++) {
                        for (int x = 0; x < 3; x++) {
                            char ch = switch (y) {
                                case 0 -> z == 0 ? "CLF".charAt(x) : "I  ".charAt(x);
                                default -> z == 0 ? " O ".charAt(x) : "   ".charAt(x);
                            };
                            BlockState canonical = switch (ch) {
                                case 'C' -> FFRegistry.CONTROLLER.get().defaultBlockState();
                                case 'L' -> Blocks.OAK_LOG.defaultBlockState()
                                        .setValue(BlockStateProperties.AXIS, Direction.Axis.X);
                                case 'F' -> Blocks.FURNACE.defaultBlockState()
                                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
                                case 'I' -> FFRegistry.INPUT_PORT.get().defaultBlockState()
                                        .setValue(PortBlock.FACING, Direction.SOUTH);
                                case 'O' -> FFRegistry.OUTPUT_PORT.get().defaultBlockState()
                                        .setValue(PortBlock.FACING, Direction.NORTH);
                                default -> Blocks.GLASS.defaultBlockState();
                            };
                            BlockPos target = worldMin.offset(
                                    FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rot));
                            level.setBlock(target, canonical.rotate(level, target, rot), Block.UPDATE_ALL);
                        }
                    }
                }
                // Break one explicit ' ' glass cell -> must NOT match
                BlockPos glassCell = worldMin.offset(
                        FactoryBlueprintData.rotateOffset(new BlockPos(2, 0, 1), size, rot));
                level.setBlock(glassCell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                helper.assertTrue(ms.matchDefinitionAtController(
                                level, ctrlPos, Identifier.parse("testpack:asym_tag")).isEmpty(),
                        "Air at explicit ' ' glass cell must fail match for " + rot);

                // Restore glass -> seals cleanly!
                level.setBlock(glassCell, Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
                CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
                helper.assertTrue(sealed.state() == SealState.SEALED,
                        "Asymmetric #tag + state predicate must match & seal in " + rot);
                CR5TestSupport.cleanupBox(level, ctrlPos);
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void multirecipeTimeJumpLcmOverflowAndStalledConservation(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            // 1. LCM > 72_000L fallback: 1001 * 1003 = 1_004_003 > 72_000
            var r0 = new MultiblockDefinition.MultiRecipeEntry(Optional.empty(),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 1L)),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 1L)),
                    1001L, Map.of());
            var r1 = new MultiblockDefinition.MultiRecipeEntry(Optional.empty(),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.GOLD_ORE), 1L)),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.GOLD_INGOT), 1L)),
                    1003L, Map.of());
            Recipe summary = MultiRecipeExecutorImpl.summarizeItemRecipe(List.of(r0, r1));
            helper.assertTrue(summary.ticks() == 1001L && summary.inputs().containsKey(ItemResource.of(Items.IRON_ORE)),
                    "LCM > 72000 fallback must return first non-empty entry without throwing");

            // 2. Multi-input / multi-output with stalled recipe 0 and active recipe 1 + backward/jump gameTime
            var stalledMulti = new MultiblockDefinition.MultiRecipeEntry(Optional.empty(),
                    List.of(
                            MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 2L),
                            MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.COAL), 1L)),
                    List.of(
                            MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_INGOT), 2L),
                            MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.CHARCOAL), 1L)),
                    20L, Map.of());
            var activeCopper = new MultiblockDefinition.MultiRecipeEntry(Optional.empty(),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.COPPER_ORE), 1L)),
                    List.of(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.COPPER_INGOT), 2L)),
                    20L, Map.of());
            MultiRecipeExecutorImpl exec = new MultiRecipeExecutorImpl(List.of(stalledMulti, activeCopper));

            arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.IRON_ORE, 2); // missing 1 coal!
            arena.insertCapability(minBox.inputPortPos(), Direction.UP, Items.COPPER_ORE, 50);

            FFConfig.setOverride(FFConfig.Key.POLL_TICKS, 10);
            FFConfig.setOverride(FFConfig.Key.BACKLOG_POLLS, 3); // maxStep = 30 ticks = 1 cycle

            helper.assertTrue(!exec.tickPoll(level, minBox.box(), 100L), "First 10-tick poll only accumulates 10/20");
            helper.assertTrue(!exec.tickPoll(level, minBox.box(), 50L), "Backward gameTime jump (100->50) must return false");
            helper.assertTrue(exec.completedCycles(0) == 0L && exec.completedCycles(1) == 0L,
                    "Backward gameTime must commit 0 cycles");

            // Large forward jump: 50 -> 5000 clamped to maxStep=30 ticks (+10 prior progress = 40 ticks -> 2 cycles of copper, not 247)
            helper.assertTrue(exec.tickPoll(level, minBox.box(), 5000L), "Clamped jump must execute 2 copper cycles");
            helper.assertTrue(exec.completedCycles(1) == 2L && exec.completedCycles(0) == 0L,
                    "backlogPolls=3 must cap jump to 2 cycles of copper (10+30=40 ticks), got " + exec.completedCycles(1));
            ResourceHandler<ItemResource> inBuf = level.getCapability(Capabilities.Item.BLOCK, minBox.inputPortPos(), null);
            long remainingIron = inBuf != null ? SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE) : 0L;
            int producedCopper = arena.extractCapability(minBox.outputPortPos(), Direction.UP, Items.COPPER_INGOT, 64);
            helper.assertTrue(remainingIron == 2L && producedCopper == 4,
                    "Stalled multi-input must conserve 2 iron_ore while active recipe outputs 4 copper_ingot, got iron="
                            + remainingIron + " copper=" + producedCopper);
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void channelRegistryAndExtraChannelsPreservation(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();

        // 1. Missing "resource" on freezefactory:item -> codec error
        String missingResJson = """
                {"type": "freezefactory:item", "count": 1}
                """;
        var missingRes = MultiblockDefinition.ChannelResourceSpec.CODEC.parse(
                JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(missingResJson));
        helper.assertTrue(missingRes.error().isPresent(), "freezefactory:item missing resource must fail codec");

        // 2. count <= 0 -> codec error & constructor error
        String zeroCountJson = """
                {"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 0}
                """;
        var zeroRes = MultiblockDefinition.ChannelResourceSpec.CODEC.parse(
                JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(zeroCountJson));
        helper.assertTrue(zeroRes.error().isPresent(), "ChannelResourceSpec count=0 must fail codec");
        boolean threwCount = false;
        try {
            MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(Items.IRON_ORE), 0L);
        } catch (IllegalArgumentException ex) {
            threwCount = true;
        }
        helper.assertTrue(threwCount, "ChannelResourceSpec count<=0 constructor must throw");

        // 3. Datapack with top-level & recipe-level extra_channels preserved through ControllerBlockEntity + reload
        String dpJson = """
                {
                  "id": "testpack:extra_chan_plant",
                  "extra_channels": {
                    "freezefactory:energy": {"rf_per_tick": 100}
                  },
                  "pattern": [["CI", " O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20,
                      "extra_channels": {
                        "freezefactory:fluid": {"mb": 50}
                      }
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_extra_chan",
                Map.of("data/testpack/freezefactory/multiblocks/extra_chan_plant.json", dpJson))) {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(arena.pos(3, 1, 2), true, Direction.SOUTH);
            arena.placePort(arena.pos(3, 1, 3), false, Direction.NORTH);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
            helper.assertTrue(ctrl != null, "Missing controller");
            var exec = (dev.jackmeds.freezefactory.api.MultiRecipeExecutor) ctrl.getActiveExecutor();
            helper.assertTrue(exec != null
                            && exec.channelSlots().containsKey(ResourceChannelRegistry.ENERGY_CHANNEL_ID)
                            && exec.channelSlots().containsKey(ResourceChannelRegistry.FLUID_CHANNEL_ID)
                            && ctrl.getExtraChannels().containsKey(ResourceChannelRegistry.ENERGY_CHANNEL_ID),
                    "Live sealed ControllerBlockEntity must preserve top-level and recipe-level extra_channels");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void exportTransientPropsIdBoundsAndSymbolOverflow(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos barrelPos = arena.pos(3, 1, 2);
        BlockPos dropperPos = arena.pos(4, 1, 2);
        BlockPos crafterPos = arena.pos(4, 1, 3);
        BlockPos inPos = arena.pos(2, 1, 3);
        BlockPos outPos = arena.pos(4, 2, 3);
        String normId = "t5_transient_norm";
        String upperRaw = "Upper_Case.01";
        String upperNorm = "upper_case.01";
        try {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.setBlock(barrelPos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.OPEN, true));
            arena.setBlock(dropperPos, Blocks.DROPPER.defaultBlockState().setValue(DropperBlock.TRIGGERED, true));
            arena.setBlock(crafterPos, Blocks.CRAFTER.defaultBlockState().setValue(CrafterBlock.CRAFTING, true));
            arena.placePort(inPos, true, Direction.SOUTH);
            arena.placePort(outPos, false, Direction.NORTH);
            CR5TestSupport.sealController(helper, level, ctrlPos, CR5TestSupport.IRON_SMELT_RECIPE);

            CommandSourceStack opSrc = level.getServer().createCommandSourceStack()
                    .withPosition(Vec3.atCenterOf(ctrlPos));

            // 1. Invalid export IDs rejected without writing files
            for (String badId : List.of(".hidden", "a".repeat(65), "bad/slash", "bad:colon", "bad space")) {
                CR5TestSupport.CommandOutcome badOut = CR5TestSupport.runCommand(
                        level.getServer(), opSrc, "biu blueprint export " + badId);
                helper.assertTrue(badOut.returnValue() == 0, "Invalid export ID '" + badId + "' must return 0");
            }

            // 2. Uppercase valid ID normalized to lowercase
            CR5TestSupport.CommandOutcome upperOut = CR5TestSupport.runCommand(
                    level.getServer(), opSrc, "biu blueprint export " + upperRaw);
            helper.assertTrue(upperOut.success(), "Valid uppercase export ID must succeed");
            Path upperFile = BlueprintExporter.resolveExportFile(upperNorm);
            helper.assertTrue(Files.isRegularFile(upperFile), "Expected normalized file " + upperFile);

            // 3. Export box with OPEN=true, TRIGGERED=true, CRAFTING=true -> roundtrips against idle blocks!
            CR5TestSupport.CommandOutcome normOut = CR5TestSupport.runCommand(
                    level.getServer(), opSrc, "biu blueprint export " + normId);
            helper.assertTrue(normOut.success(), "Transient prop export must succeed");
            String exportedJson = Files.readString(BlueprintExporter.resolveExportFile(normId));
            helper.assertFalse(exportedJson.contains("\"open\"")
                            || exportedJson.contains("\"triggered\"")
                            || exportedJson.contains("\"crafting\""),
                    "Exported JSON must omit transient properties open/triggered/crafting");

            CR5TestSupport.cleanupBox(level, ctrlPos);
            try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                    level.getServer(), "cr5_t5_export_rt",
                    Map.of("data/freezefactory/freezefactory/multiblocks/" + normId + ".json", exportedJson))) {
                arena.setBlock(barrelPos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.OPEN, false));
                arena.setBlock(dropperPos, Blocks.DROPPER.defaultBlockState().setValue(DropperBlock.TRIGGERED, false));
                arena.setBlock(crafterPos, Blocks.CRAFTER.defaultBlockState().setValue(CrafterBlock.CRAFTING, false));

                Player player = helper.makeMockPlayer(GameType.SURVIVAL);
                CR5TestSupport.useBlockAt(helper, ctrlPos, player);
                SealBox resealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
                helper.assertTrue(resealed.state() == SealState.SEALED,
                        "Idle Barrel/Dropper/Crafter must match exported datapack and SEAL");
            }

            // 4. >78 distinct states exceeding SYMBOL_POOL -> fromBlueprintData returns Optional.empty() cleanly
            List<BlockState> manyStates = new ArrayList<>();
            manyStates.add(FFRegistry.CONTROLLER.get().defaultBlockState());
            manyStates.add(FFRegistry.INPUT_PORT.get().defaultBlockState());
            manyStates.add(FFRegistry.OUTPUT_PORT.get().defaultBlockState());
            for (Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
                BlockState st = b.defaultBlockState();
                if (!st.isAir() && !manyStates.contains(st)) {
                    manyStates.add(st);
                    if (manyStates.size() >= 82) {
                        break;
                    }
                }
            }
            helper.assertTrue(manyStates.size() > 78, "Expected >78 distinct states, got " + manyStates.size());
            List<Integer> indices = new ArrayList<>(96);
            for (int i = 0; i < 96; i++) {
                indices.add(i < manyStates.size() ? i : 0);
            }
            FactoryBlueprintData overflowBp = new FactoryBlueprintData(
                    Optional.empty(), Optional.empty(), new BlockPos(16, 1, 6),
                    BlockPos.ZERO, new BlockPos(1, 0, 0), Direction.NORTH, new BlockPos(2, 0, 0), Direction.NORTH,
                    manyStates, indices, List.of(), CR5TestSupport.IRON_SMELT_RECIPE, SealDisplayStyle.MONOCHROME);
            helper.assertTrue(BlueprintExporter.fromBlueprintData(overflowBp, "sym_overflow").isEmpty(),
                    "SYMBOL_POOL overflow (>78 distinct states) must return Optional.empty() cleanly");
            helper.succeed();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
            CR5TestSupport.cleanupExports(normId, upperNorm);
        }
    }

    public static void kubejsBuilderValidationJsonLifecycleAndHooks(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        try {
            // 1. Invalid builder inputs throw IllegalArgumentException cleanly
            boolean spaceThrew = false;
            try {
                KubeJSBridge.createBuilder("kjs:bad_space").where(" ", "minecraft:stone");
            } catch (IllegalArgumentException ex) {
                spaceThrew = true;
            }
            helper.assertTrue(spaceThrew, "Space symbol must throw");

            boolean multiCharThrew = false;
            try {
                KubeJSBridge.createBuilder("kjs:bad_sym").where("AB", "minecraft:stone");
            } catch (IllegalArgumentException ex) {
                multiCharThrew = true;
            }
            helper.assertTrue(multiCharThrew, "2-char symbol must throw");

            boolean jaggedThrew = false;
            try {
                KubeJSBridge.createBuilder("kjs:jagged")
                        .layer(List.of("CIO", "X"))
                        .where("C", "freezefactory:controller")
                        .where("I", "freezefactory:input_port")
                        .where("O", "freezefactory:output_port")
                        .where("X", "minecraft:stone")
                        .recipe(Map.of("minecraft:iron_ore", 1), Map.of("minecraft:iron_ingot", 1), 20L)
                        .buildAndRegister();
            } catch (IllegalArgumentException ex) {
                jaggedThrew = true;
            }
            helper.assertTrue(jaggedThrew, "Jagged pattern in Builder.build() must throw IllegalArgumentException");

            boolean emptyRecipeThrew = false;
            try {
                KubeJSBridge.createBuilder("kjs:no_recipe")
                        .layer(List.of("CIO"))
                        .where("C", "freezefactory:controller")
                        .where("I", "freezefactory:input_port")
                        .where("O", "freezefactory:output_port")
                        .buildAndRegister();
            } catch (IllegalArgumentException ex) {
                emptyRecipeThrew = true;
            }
            helper.assertTrue(emptyRecipeThrew, "Empty recipes in Builder.build() must throw IllegalArgumentException");

            // 2. Direct registerDynamic with unvalidated definition also throws before mutating DYNAMIC_RAW
            MultiblockService ms = FFServices.multiblocks().orElseThrow();
            boolean dynThrew = false;
            try {
                ms.registerDynamic(new MultiblockDefinition(
                        Optional.of(Identifier.parse("kjs:bad_direct")),
                        List.of(List.of("CI")),
                        Map.of('C', MultiblockDefinition.BlockMatcher.ofBlock(Identifier.parse("freezefactory:controller")),
                                'I', MultiblockDefinition.BlockMatcher.ofBlock(Identifier.parse("freezefactory:input_port"))),
                        List.of(),
                        SealDisplayStyle.MONOCHROME,
                        true,
                        Map.of()));
            } catch (IllegalArgumentException ex) {
                dynThrew = true;
            }
            helper.assertTrue(dynThrew, "registerDynamic with empty recipes must throw IllegalArgumentException");
            helper.assertTrue(ms.getDefinition(level.getServer(), Identifier.parse("kjs:bad_direct")).isEmpty(),
                    "Failed registerDynamic must NOT leave invalid entry in DYNAMIC_RAW");

            boolean bridgeThrew = false;
            try {
                KubeJSBridge.registerMultiblock(new MultiblockDefinition(
                        Optional.of(Identifier.parse("kjs:bad_bridge")),
                        List.of(List.of("CI")),
                        Map.of('C', MultiblockDefinition.BlockMatcher.ofBlock(Identifier.parse("freezefactory:controller")),
                                'I', MultiblockDefinition.BlockMatcher.ofBlock(Identifier.parse("freezefactory:input_port"))),
                        List.of(),
                        SealDisplayStyle.MONOCHROME,
                        true,
                        Map.of()));
            } catch (IllegalArgumentException ex) {
                bridgeThrew = true;
            }
            helper.assertTrue(bridgeThrew, "KubeJSBridge.registerMultiblock with empty recipes must throw");
            helper.assertFalse(KubeJSBridge.getPersistentMultiblocks().containsKey(Identifier.parse("kjs:bad_bridge")),
                    "Failed KubeJSBridge.registerMultiblock must NOT pollute PERSISTENT_DEFINITIONS");

            // 3. registerJson valid + malformed + unregisterMultiblock + onReload hook
            helper.assertFalse(KubeJSBridge.registerJson("kjs:malformed", "{bad json", level.registryAccess()),
                    "Malformed JSON must return false");
            String validJson = """
                    {
                      "pattern": [["CIO"]],
                      "key": {
                        "C": "freezefactory:controller",
                        "I": "freezefactory:input_port",
                        "O": "freezefactory:output_port"
                      },
                      "recipes": [
                        {
                          "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                          "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                          "ticks": 20
                        }
                      ]
                    }
                    """;
            helper.assertTrue(KubeJSBridge.registerJson("kjs:json_plant", validJson, level.registryAccess()),
                    "Valid registerJson must return true");
            helper.assertTrue(ms.getDefinition(level.getServer(), Identifier.parse("kjs:json_plant")).isPresent(),
                    "Registered JSON multiblock must be queryable");
            helper.assertTrue(KubeJSBridge.unregisterMultiblock("kjs:json_plant"),
                    "unregisterMultiblock must return true");
            helper.assertTrue(ms.getDefinition(level.getServer(), Identifier.parse("kjs:json_plant")).isEmpty(),
                    "Unregistered JSON multiblock must be removed");

            AtomicBoolean hookCalled = new AtomicBoolean(false);
            Consumer<KubeJSMultiblockEvent> hook = evt -> hookCalled.set(true);
            KubeJSBridge.onReload(hook);
            helper.assertTrue(KubeJSBridge.collectOnReload(level.registryAccess()).isEmpty() && !hookCalled.get(),
                    "When kubejs mod is absent, collectOnReload must return empty with zero hook execution");
            helper.succeed();
        } finally {
            KubeJSBridge.clearPersistentMultiblocks();
        }
    }

    public static void networkRotateOffhandMinIntEmptyAndRejectionMarkersCodec(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        CR5TestSupport.MinimalBox minBox = CR5TestSupport.buildMinimal1x1x3(arena, 2, 1, 2);
        try {
            CR5TestSupport.sealController(helper, level, minBox.controllerPos(), CR5TestSupport.IRON_SMELT_RECIPE);
            List<Component> captured = new ArrayList<>();
            ServerPlayer player = CR5TestSupport.makeCapturingServerPlayer(helper, GameType.SURVIVAL, captured);
            helper.assertTrue(player.connection == null, "Test player must have connection == null");

            ItemStack boxed = CR5TestSupport.packFactoryInHand(helper, minBox.controllerPos(), player);
            var ctx = CR5TestSupport.createPayloadContext(player);

            // 1. OFF_HAND boxed rotation with Integer.MIN_VALUE (< 0 -> -1 -> step 3)
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            player.setItemInHand(InteractionHand.OFF_HAND, boxed);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.OFF_HAND, Integer.MIN_VALUE), ctx);
            helper.assertTrue(PackagedFactoryItem.getRotationSteps(player.getOffhandItem()) == 3,
                    "Integer.MIN_VALUE delta must step -1 to 3");
            helper.assertTrue(player.getMainHandItem().is(Items.IRON_SWORD), "MAIN_HAND must stay untouched");

            // 2. Preset-only blueprint rotation
            player.setItemInHand(InteractionHand.OFF_HAND, BlueprintItem.createPreset(Identifier.parse("testpack:p")));
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.OFF_HAND, 1), ctx);
            helper.assertTrue(PackagedFactoryItem.getRotationSteps(player.getOffhandItem()) == 1,
                    "Preset-only blueprint must rotate");

            // 3. Empty packaged_factory and blank blueprint must no-op
            ItemStack emptyBox = new ItemStack(FFRegistry.PACKAGED_FACTORY.get());
            ItemStack blankBp = new ItemStack(FFRegistry.BLUEPRINT.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, emptyBox);
            player.setItemInHand(InteractionHand.OFF_HAND, blankBp);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.MAIN_HAND, 1), ctx);
            RotatePreviewPayload.handleServer(new RotatePreviewPayload(InteractionHand.OFF_HAND, 1), ctx);
            helper.assertFalse(player.getMainHandItem().has(FFRegistry.PREVIEW_ROTATION.get()),
                    "Empty packaged_factory must ignore RotatePreviewPayload");
            helper.assertFalse(player.getOffhandItem().has(FFRegistry.PREVIEW_ROTATION.get()),
                    "Blank blueprint must ignore RotatePreviewPayload");

            // 4. STREAM_CODEC roundtrips (RotatePreviewPayload, RejectionMarkersPayload >8 pos, SyncMultiblocksPayload empty)
            RegistryFriendlyByteBuf rotBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                RotatePreviewPayload orig = new RotatePreviewPayload(InteractionHand.OFF_HAND, -1);
                RotatePreviewPayload.STREAM_CODEC.encode(rotBuf, orig);
                RotatePreviewPayload dec = RotatePreviewPayload.STREAM_CODEC.decode(rotBuf);
                helper.assertTrue(orig.equals(dec), "RotatePreviewPayload STREAM_CODEC roundtrip mismatch");
            } finally {
                rotBuf.release();
            }

            List<BlockPos> tenPos = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                tenPos.add(arena.pos(i, 1, 2));
            }
            RegistryFriendlyByteBuf rejBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                RejectionMarkersPayload orig = new RejectionMarkersPayload(minBox.controllerPos(), tenPos);
                RejectionMarkersPayload.STREAM_CODEC.encode(rejBuf, orig);
                RejectionMarkersPayload dec = RejectionMarkersPayload.STREAM_CODEC.decode(rejBuf);
                helper.assertTrue(orig.equals(dec) && dec.positions().size() == 10,
                        "RejectionMarkersPayload STREAM_CODEC must roundtrip 10 positions");
            } finally {
                rejBuf.release();
            }

            RegistryFriendlyByteBuf syncBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                SyncMultiblocksPayload orig = new SyncMultiblocksPayload(Map.of());
                SyncMultiblocksPayload.STREAM_CODEC.encode(syncBuf, orig);
                SyncMultiblocksPayload dec = SyncMultiblocksPayload.STREAM_CODEC.decode(syncBuf);
                helper.assertTrue(dec.presets().isEmpty(), "SyncMultiblocksPayload empty map roundtrip failed");
            } finally {
                syncBuf.release();
            }
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, minBox.controllerPos());
        }
    }

    public static void presetBlueprintHydrationTooltipDuplicationAndSeal(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:preset_plant",
                  "allow_unseal_to_blocks": false,
                  "pattern": [["CI", " O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_preset_bp",
                Map.of("data/testpack/freezefactory/multiblocks/preset_plant.json", json))) {
            Identifier id = Identifier.parse("testpack:preset_plant");
            ItemStack preset = BlueprintItem.createPreset(id);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);

            helper.assertTrue(preset.hasFoil(), "Preset blueprint must have enchantment foil");
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(preset.getHoverName(), FFLang.ITEM_BLUEPRINT_IMPRINTED),
                    "Preset blueprint hover name must use ITEM_BLUEPRINT_IMPRINTED");

            // Before ClientMultiblockCache sync
            ClientMultiblockCache.clear();
            List<Component> preLines = preset.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(preLines, FFLang.TOOLTIP_BLUEPRINT_PRESET)
                            && !CR5TestSupport.containsTranslatableKey(preLines, FFLang.TOOLTIP_BLUEPRINT_BOM_COUNT),
                    "Pre-cache preset tooltip must show TOOLTIP_BLUEPRINT_PRESET without BOM");

            // After ClientMultiblockCache sync
            FactoryBlueprintData hydrated = FFServices.multiblocks()
                    .flatMap(ms -> ms.hydrateBlueprint(level.getServer(), id)).orElseThrow();
            ClientMultiblockCache.replaceAll(Map.of(id, hydrated));
            List<Component> postLines = preset.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            helper.assertTrue(CR5TestSupport.containsTranslatableKey(postLines, FFLang.TOOLTIP_BLUEPRINT_BOM_COUNT),
                    "Post-cache preset tooltip must show BOM count");

            // Craft duplication hydrates output
            CraftingInput dupIn = CraftingInput.of(2, 1, List.of(preset.copy(), new ItemStack(FFRegistry.BLUEPRINT.get())));
            ItemStack dupOut = level.getServer().getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, dupIn, level).orElseThrow()
                    .value().assemble(dupIn);
            helper.assertTrue(dupOut.getCount() == 2 && BlueprintItem.getBlueprintData(dupOut) != null,
                    "Preset duplication must return count 2 hydrated blueprint");

            // Build structure manually and right-click unsealed controller with preset
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(arena.pos(3, 1, 2), true, Direction.SOUTH);
            arena.placePort(arena.pos(3, 1, 3), false, Direction.NORTH);
            player.setItemInHand(InteractionHand.MAIN_HAND, preset.copy());
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);

            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
            SealBox sealed = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(sealed.state() == SealState.SEALED
                            && ctrl != null
                            && id.equals(ctrl.getMultiblockId().orElse(null))
                            && !ctrl.isAllowUnsealToBlocks(),
                    "Preset blueprint must hydrate & seal controller with multiblockId and allowUnsealToBlocks=false");
            helper.succeed();
        } finally {
            ClientMultiblockCache.clear();
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }

    public static void jadeControllerPresetLockCorruptNbtAndLongMissingBom(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        String json = """
                {
                  "id": "testpack:locked_jade",
                  "allow_unseal_to_blocks": false,
                  "pattern": [["CI", " O"]],
                  "key": {
                    "C": "freezefactory:controller",
                    "I": {"block": "freezefactory:input_port", "properties": {"facing": "south"}},
                    "O": {"block": "freezefactory:output_port", "properties": {"facing": "north"}}
                  },
                  "recipes": [
                    {
                      "inputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ore"}, "count": 1}],
                      "outputs": [{"type": "freezefactory:item", "resource": {"id": "minecraft:iron_ingot"}, "count": 1}],
                      "ticks": 20
                    }
                  ]
                }
                """;
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        try (CR5TestSupport.TempDatapack ignored = CR5TestSupport.TempDatapack.install(
                level.getServer(), "cr5_t5_jade",
                Map.of("data/testpack/freezefactory/multiblocks/locked_jade.json", json))) {
            arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
            arena.placePort(arena.pos(3, 1, 2), true, Direction.SOUTH);
            arena.placePort(arena.pos(3, 1, 3), false, Direction.NORTH);

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            CR5TestSupport.useBlockAt(helper, ctrlPos, player);

            // 1. Sealed datapack controller populates ff_preset_id and ff_unseal_locked
            BlockAccessor ctrlAcc = CR5TestSupport.createJadeBlockAccessor(
                    level, player, ctrlPos, level.getBlockState(ctrlPos), level.getBlockEntity(ctrlPos), null, true);
            CompoundTag ctrlNbt = new CompoundTag();
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(ctrlNbt, ctrlAcc);
            helper.assertTrue("testpack:locked_jade".equals(ctrlNbt.getStringOr("ff_preset_id", ""))
                            && ctrlNbt.getBooleanOr("ff_unseal_locked", false),
                    "Jade server data must populate ff_preset_id and ff_unseal_locked=true");

            // 2. Assembler with 10 distinct missing BOM items
            BlockPos asmPos = arena.pos(7, 1, 7);
            arena.setBlock(asmPos, FFRegistry.ASSEMBLER.get());
            AssemblerBlockEntity asm = (AssemblerBlockEntity) level.getBlockEntity(asmPos);
            helper.assertTrue(asm != null, "Missing assembler");
            List<ResourceCount> tenBom = List.of(
                    new ResourceCount(ItemResource.of(Items.STONE), 1),
                    new ResourceCount(ItemResource.of(Items.COBBLESTONE), 1),
                    new ResourceCount(ItemResource.of(Items.GRANITE), 1),
                    new ResourceCount(ItemResource.of(Items.DIORITE), 1),
                    new ResourceCount(ItemResource.of(Items.ANDESITE), 1),
                    new ResourceCount(ItemResource.of(Items.OAK_PLANKS), 1),
                    new ResourceCount(ItemResource.of(Items.SPRUCE_PLANKS), 1),
                    new ResourceCount(ItemResource.of(Items.BIRCH_PLANKS), 1),
                    new ResourceCount(ItemResource.of(Items.GLASS), 1),
                    new ResourceCount(ItemResource.of(Items.BRICKS), 1));
            FactoryBlueprintData tenData = new FactoryBlueprintData(
                    Optional.empty(), Optional.empty(), new BlockPos(1, 1, 3),
                    BlockPos.ZERO, new BlockPos(0, 0, 1), Direction.SOUTH, new BlockPos(0, 0, 2), Direction.NORTH,
                    List.of(FFRegistry.CONTROLLER.get().defaultBlockState(),
                            FFRegistry.INPUT_PORT.get().defaultBlockState(),
                            FFRegistry.OUTPUT_PORT.get().defaultBlockState()),
                    List.of(0, 1, 2), tenBom, CR5TestSupport.IRON_SMELT_RECIPE, SealDisplayStyle.MONOCHROME);
            asm.cycleMode(level, null);
            player.setItemInHand(InteractionHand.MAIN_HAND, BlueprintItem.createImprinted(tenData));
            CR5TestSupport.useBlockAt(helper, asmPos, player);

            BlockAccessor asmAcc = CR5TestSupport.createJadeBlockAccessor(
                    level, player, asmPos, level.getBlockState(asmPos), asm, null, false);
            CompoundTag asmNbt = new CompoundTag();
            FFJadePlugin.SealServerDataProvider.INSTANCE.appendServerData(asmNbt, asmAcc);
            CR5TestSupport.DecodedAssemblerJade decoded =
                    CR5TestSupport.decodeAssemblerJade(level.registryAccess(), asmNbt.get("ff_assembler"));
            helper.assertTrue(decoded.missing().size() == 10,
                    "Jade AssemblerJadeInfo must encode all 10 missing items, got " + decoded.missing().size());

            // 3. Corrupt NBT in ff_assembler / ff_seal_box / ff_silent_node falls back cleanly without throwing
            CompoundTag corruptAsmNbt = new CompoundTag();
            corruptAsmNbt.put("ff_assembler", IntTag.valueOf(42));
            BlockAccessor corruptAsmAcc = CR5TestSupport.createJadeBlockAccessor(
                    level, player, asmPos, level.getBlockState(asmPos), asm, corruptAsmNbt, false);
            helper.assertTrue(corruptAsmAcc.decodeFromNbt(
                            ResourceCount.STREAM_CODEC,
                            corruptAsmNbt.get("ff_assembler")).isEmpty(),
                    "Corrupt IntTag decodeFromNbt must return Optional.empty() without throwing");

            CompoundTag corruptBoxNbt = new CompoundTag();
            corruptBoxNbt.put("ff_seal_box", IntTag.valueOf(99));
            BlockAccessor corruptBoxAcc = CR5TestSupport.createJadeBlockAccessor(
                    level, player, ctrlPos, level.getBlockState(ctrlPos), level.getBlockEntity(ctrlPos),
                    corruptBoxNbt, true);
            helper.assertTrue(corruptBoxAcc.decodeFromNbt(SealBox.STREAM_CODEC, corruptBoxNbt.get("ff_seal_box")).isEmpty(),
                    "Corrupt ff_seal_box IntTag must return Optional.empty() without throwing");

            CompoundTag corruptSilentNbt = new CompoundTag();
            corruptSilentNbt.put("ff_silent_node", IntTag.valueOf(77));
            BlockAccessor corruptSilentAcc = CR5TestSupport.createJadeBlockAccessor(
                    level, player, ctrlPos, level.getBlockState(ctrlPos), level.getBlockEntity(ctrlPos),
                    corruptSilentNbt, true);
            helper.assertTrue(corruptSilentAcc.decodeFromNbt(
                            dev.jackmeds.freezefactory.api.SilentNodeInfo.STREAM_CODEC,
                            corruptSilentNbt.get("ff_silent_node")).isEmpty(),
                    "Corrupt ff_silent_node IntTag must return Optional.empty() without throwing");
            helper.succeed();
        } finally {
            CR5TestSupport.cleanupBox(level, ctrlPos);
        }
    }
}
