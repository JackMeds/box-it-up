package dev.jackmeds.freezefactory.compat;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.test.SingleChunkArena;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Automated 26.3 NeoForge compatibility GameTests for storage, logistics, farming, and blacklisted quarry/teleport
 * mods: Sophisticated Storage, Storage Drawers, Tom's Storage, Easy Villagers, Easy Mob Farm, Hopper Gadgetry,
 * Simple Copper Pipes, Tesseract, Entangled, and Enhanced Quarries.
 */
public final class CompatStorageLogisticsTests {
    private CompatStorageLogisticsTests() {
    }

    public static void sophisticatedStorage(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        SamplingService sampling = CompatTestSupport.requireSampling(helper);
        ServerLevel level = arena.level();

        Block barrelBlock = CompatTestSupport.requireBlock(helper, "sophisticatedstorage", "barrel");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                barrelBlock.defaultBlockState(),
                "sophisticatedstorage:barrel");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 5, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos barrelPos = arena.pos(3, 2, 4); // on WEST surface
        BlockPos hopperPos = arena.pos(3, 3, 4);
        arena.setBlock(barrelPos, barrelBlock);
        arena.placeHopper(hopperPos, Direction.DOWN);

        CompatTestSupport.assertValidAndClean(
                helper, control, level, controllerPos, box, "sophisticatedstorage barrel");

        int inserted = CompatTestSupport.insertItemCap(level, barrelPos, Direction.EAST, Items.IRON_INGOT, 16);
        helper.assertTrue(inserted == 16, "FF_FAULT: Expected sophisticatedstorage:barrel to accept 16 iron_ingot");
        int extracted = CompatTestSupport.extractItemCap(level, barrelPos, Direction.EAST, Items.IRON_INGOT, 4);
        helper.assertTrue(extracted == 4, "FF_FAULT: Expected sophisticatedstorage:barrel extract to return 4");
        CompatTestSupport.insertItemCap(level, barrelPos, Direction.EAST, Items.IRON_INGOT, 4);

        HopperBlockEntity hopperBe = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        helper.assertTrue(hopperBe != null, "FF_FAULT: Missing internal HopperBlockEntity");
        hopperBe.setItem(0, new ItemStack(Items.GOLD_INGOT, 8));

        control.isolate(level, box);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, barrelPos, Direction.WEST) == null,
                "FF_FAULT: isolate must block external Item capability on sophisticatedstorage:barrel");
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, barrelPos, Direction.EAST) != null,
                "FF_FAULT: isolate must allow internal Item capability on sophisticatedstorage:barrel");

        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    long ironCount = CompatTestSupport.countItemCap(level, barrelPos, Direction.EAST, Items.IRON_INGOT);
                    long goldCount = CompatTestSupport.countItemCap(level, barrelPos, Direction.EAST, Items.GOLD_INGOT);
                    helper.assertTrue(ironCount == 16L,
                            "FF_FAULT: Expected 16 iron_ingot in barrel, got " + ironCount);
                    helper.assertTrue(goldCount > 0L,
                            "FF_FAULT: Internal hopper failed to transfer gold_ingot into isolated barrel");

                    Map<ItemResource, Long> snap = sampling.takeSnapshot(level, box);
                    long snapIron = snap.getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L);
                    long snapGold = snap.getOrDefault(ItemResource.of(Items.GOLD_INGOT), 0L)
                            + SingleChunkArena.countItem(hopperBe, Items.GOLD_INGOT);
                    helper.assertTrue(snapIron == 16L,
                            "FF_FAULT: SamplingService snapshot iron_ingot mismatch: " + snapIron);
                    helper.assertTrue(snapGold >= 8L,
                            "FF_FAULT: SamplingService snapshot missing gold_ingot: " + snap);

                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, barrelPos),
                            "FF_FAULT: sophisticatedstorage:barrel must report isFrozen=true");
                })
                .thenExecuteAfter(10, () -> {
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void storageDrawers(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        SamplingService sampling = CompatTestSupport.requireSampling(helper);
        ServerLevel level = arena.level();

        Block compactingDrawer = CompatTestSupport.requireBlock(helper, "storagedrawers", "compacting_drawers_3");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                compactingDrawer.defaultBlockState(),
                "storagedrawers:compacting_drawers_3");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos drawerPos = arena.pos(3, 2, 4); // on WEST surface
        arena.setBlock(drawerPos, compactingDrawer);
        CompatTestSupport.assertValidAndClean(
                helper, control, level, controllerPos, box, "storagedrawers compacting_drawers_3");

        int inserted = CompatTestSupport.insertItemCap(level, drawerPos, Direction.EAST, Items.IRON_INGOT, 9);
        helper.assertTrue(inserted == 9,
                "FF_FAULT: Expected storagedrawers:compacting_drawers_3 to accept 9 iron_ingot");

        control.isolate(level, box);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, drawerPos, Direction.WEST) == null,
                "FF_FAULT: isolate must block external Item capability on storagedrawers:compacting_drawers_3");
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, drawerPos, Direction.EAST) != null,
                "FF_FAULT: isolate must preserve internal Item capability on storagedrawers:compacting_drawers_3");

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    long ironBlocks = CompatTestSupport.countItemCap(level, drawerPos, Direction.EAST, Items.IRON_BLOCK);
                    helper.assertTrue(ironBlocks >= 1L,
                            "FF_FAULT: Expected 9 iron_ingot in compacting drawer to expose >= 1 iron_block");

                    Map<ItemResource, Long> snap = sampling.takeSnapshot(level, box);
                    helper.assertTrue(!snap.isEmpty(),
                            "FF_FAULT: SamplingService snapshot for compacting_drawers_3 must not be empty");

                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, drawerPos),
                            "FF_FAULT: storagedrawers:compacting_drawers_3 must report isFrozen=true");
                })
                .thenExecuteAfter(20, () -> {
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                    helper.assertFalse(FFServices.query().isFrozen(level, drawerPos),
                            "FF_FAULT: compacting_drawers_3 still frozen after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void tomsStorage(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block inventoryConnector = CompatTestSupport.requireBlock(helper, "toms_storage", "inventory_connector");
        Block inventoryCable = CompatTestSupport.requireBlock(helper, "toms_storage", "inventory_cable");
        Block basicHopper = CompatTestSupport.requireBlock(helper, "toms_storage", "basic_inventory_hopper");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                inventoryConnector.defaultBlockState(),
                "toms_storage:inventory_connector");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        // srcChest -> inventory_connector -> inventory_cable -> basic_inventory_hopper -> dstChest
        // (basic_inventory_hopper requires at least one side to be an inventory_cable network, not a direct Cap)
        BlockPos srcChestPos = arena.pos(5, 4, 4);
        BlockPos connectorPos = arena.pos(4, 4, 4);
        BlockPos cablePos = arena.pos(4, 3, 4);
        BlockPos tomsHopperPos = arena.pos(4, 2, 4);
        BlockPos dstChestPos = arena.pos(4, 1, 4);

        arena.setBlock(srcChestPos, Blocks.CHEST);
        arena.setBlock(connectorPos, inventoryConnector);
        arena.setBlock(tomsHopperPos, CompatTestSupport.withFacing(basicHopper, Direction.DOWN));
        arena.setBlock(cablePos, inventoryCable);
        BlockEntity hopperBe = level.getBlockEntity(tomsHopperPos);
        helper.assertTrue(hopperBe != null, "FF_FAULT: Missing BasicInventoryHopperBlockEntity in toms_storage");
        try {
            hopperBe.getClass().getMethod("setFilter", ItemStack.class)
                    .invoke(hopperBe, new ItemStack(Items.IRON_INGOT));
        } catch (ReflectiveOperationException ex) {
            helper.fail("FF_FAULT: Failed to configure filter on toms_storage:basic_inventory_hopper: " + ex);
            return;
        }
        arena.setBlock(dstChestPos, Blocks.CHEST);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "toms_storage loop");

        ChestBlockEntity srcChest = (ChestBlockEntity) level.getBlockEntity(srcChestPos);
        ChestBlockEntity dstChest = (ChestBlockEntity) level.getBlockEntity(dstChestPos);
        helper.assertTrue(srcChest != null && dstChest != null, "FF_FAULT: Missing ChestBlockEntity in toms_storage");
        srcChest.setItem(0, new ItemStack(Items.IRON_INGOT, 32));

        AtomicInteger frozenDstCount = new AtomicInteger(0);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    int moved = SingleChunkArena.countItem(dstChest, Items.IRON_INGOT);
                    helper.assertTrue(moved > 0,
                            "FF_FAULT: toms_storage basic_inventory_hopper failed to move items before freeze");
                })
                .thenExecute(() -> {
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, tomsHopperPos),
                            "FF_FAULT: toms_storage basic_inventory_hopper ticker must be replaced");
                    frozenDstCount.set(SingleChunkArena.countItem(dstChest, Items.IRON_INGOT));
                })
                .thenExecuteAfter(40, () -> {
                    int duringFreeze = SingleChunkArena.countItem(dstChest, Items.IRON_INGOT);
                    helper.assertTrue(duringFreeze == frozenDstCount.get(),
                            "FF_FAULT: toms_storage moved items while frozen: before="
                                    + frozenDstCount.get() + " after=" + duringFreeze);
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenWaitUntil(() -> {
                    int afterUnfreeze = SingleChunkArena.countItem(dstChest, Items.IRON_INGOT);
                    helper.assertTrue(afterUnfreeze > frozenDstCount.get(),
                            "FF_FAULT: toms_storage did not resume moving items after unfreeze");
                })
                .thenExecute(() -> SealDataAccess.remove(level, controllerPos))
                .thenSucceed();
    }

    public static void easyVillagers(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block ironFarm = CompatTestSupport.requireBlock(helper, "easy_villagers", "iron_farm");
        Block farmer = CompatTestSupport.requireBlock(helper, "easy_villagers", "farmer");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                ironFarm.defaultBlockState(),
                "easy_villagers:iron_farm");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos ironFarmPos = arena.pos(3, 2, 4); // on WEST surface
        BlockPos farmerPos = arena.pos(4, 2, 4);
        arena.setBlock(ironFarmPos, ironFarm);
        arena.setBlock(farmerPos, farmer);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "easy_villagers");

        control.isolate(level, box);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, ironFarmPos, Direction.WEST) == null,
                "FF_FAULT: isolate must block external Item capability on easy_villagers:iron_farm");
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, ironFarmPos, Direction.EAST) != null,
                "FF_FAULT: isolate must preserve internal Item capability on easy_villagers:iron_farm");

        control.freeze(level, box);
        helper.assertTrue(FFServices.query().isFrozen(level, ironFarmPos),
                "FF_FAULT: easy_villagers:iron_farm must report isFrozen=true");
        helper.assertTrue(FFServices.query().isTickerReplaced(level, ironFarmPos),
                "FF_FAULT: easy_villagers:iron_farm ticker must be replaced");
        helper.assertTrue(FFServices.query().isTickerReplaced(level, farmerPos),
                "FF_FAULT: easy_villagers:farmer ticker must be replaced");
        CompoundTag frozenIronFarm = CompatTestSupport.snapshotBe(helper, level, ironFarmPos, "iron_farm");

        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    CompoundTag after40 = CompatTestSupport.snapshotBe(helper, level, ironFarmPos, "iron_farm");
                    helper.assertTrue(after40.equals(frozenIronFarm),
                            "FF_FAULT: easy_villagers:iron_farm NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                    helper.assertFalse(FFServices.query().isFrozen(level, ironFarmPos),
                            "FF_FAULT: easy_villagers:iron_farm still frozen after unfreeze");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, ironFarmPos),
                            "FF_FAULT: easy_villagers:iron_farm ticker still replaced after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void easyMobFarm(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block ironGolemFarm = CompatTestSupport.requireBlock(helper, "easy_mob_farm", "iron_golem_farm");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                ironGolemFarm.defaultBlockState(),
                "easy_mob_farm:iron_golem_farm");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos farmPos = arena.pos(3, 1, 4); // on bottom surface of box
        BlockPos extHopperPos = arena.pos(3, 0, 4); // outside box below farm
        arena.setBlock(farmPos, ironGolemFarm);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "easy_mob_farm");

        BlockEntity farmBe = level.getBlockEntity(farmPos);
        helper.assertTrue(farmBe instanceof Container,
                "FF_FAULT: Expected Container BlockEntity for easy_mob_farm:iron_golem_farm");
        ((Container) farmBe).setItem(0, new ItemStack(Items.IRON_INGOT, 8));

        control.isolate(level, box);
        arena.placeHopper(extHopperPos, Direction.EAST);
        HopperBlockEntity extHopper = (HopperBlockEntity) level.getBlockEntity(extHopperPos);
        helper.assertTrue(extHopper != null, "FF_FAULT: Missing external HopperBlockEntity");

        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(SingleChunkArena.countAllItems(extHopper) == 0,
                            "FF_FAULT: isolate failed to block external vanilla hopper pull from iron_golem_farm");
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, farmPos),
                            "FF_FAULT: easy_mob_farm:iron_golem_farm must report isFrozen=true");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, farmPos),
                            "FF_FAULT: easy_mob_farm:iron_golem_farm ticker must be replaced");
                })
                .thenExecuteAfter(40, () -> {
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                    helper.assertFalse(FFServices.query().isFrozen(level, farmPos),
                            "FF_FAULT: easy_mob_farm:iron_golem_farm still frozen after unfreeze");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, farmPos),
                            "FF_FAULT: easy_mob_farm:iron_golem_farm ticker still replaced after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void hopperGadgetry(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block gratedHopper = CompatTestSupport.requireBlock(helper, "hoppergadgetry", "grated_hopper");
        Block chute = CompatTestSupport.requireBlock(helper, "hoppergadgetry", "chute");
        Block duct = CompatTestSupport.requireBlock(helper, "hoppergadgetry", "duct");

        // External grated_hopper pointing EAST into surface furnace -> BOUNDARY_LEAK
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                CompatTestSupport.withFacing(gratedHopper, Direction.EAST),
                "hoppergadgetry:grated_hopper");

        // External chute above surface furnace dropping DOWN into box -> BOUNDARY_LEAK
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(4, 4, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(4, 5, 4),
                chute.defaultBlockState(),
                "hoppergadgetry:chute");

        // P1 compliant in-box chest -> grated_hopper -> duct -> chest (+ chute inside box)
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos srcChestPos = arena.pos(4, 4, 4);
        BlockPos gratedPos = arena.pos(4, 3, 4);
        BlockPos ductPos = arena.pos(4, 2, 4);
        BlockPos dstChestPos = arena.pos(4, 1, 4);
        BlockPos chutePos = arena.pos(5, 2, 4);

        arena.setBlock(srcChestPos, Blocks.CHEST);
        arena.setBlock(gratedPos, CompatTestSupport.withFacing(gratedHopper, Direction.DOWN));
        arena.setBlock(ductPos, CompatTestSupport.withFacing(duct, Direction.DOWN));
        arena.setBlock(dstChestPos, Blocks.CHEST);
        arena.setBlock(chutePos, chute);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "hoppergadgetry P1 line");

        ChestBlockEntity srcChest = (ChestBlockEntity) level.getBlockEntity(srcChestPos);
        ChestBlockEntity dstChest = (ChestBlockEntity) level.getBlockEntity(dstChestPos);
        helper.assertTrue(srcChest != null && dstChest != null, "FF_FAULT: Missing ChestBlockEntity in hoppergadgetry");
        srcChest.setItem(0, new ItemStack(Items.COBBLESTONE, 32));

        AtomicInteger frozenDstCount = new AtomicInteger(0);

        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    int moved = SingleChunkArena.countItem(dstChest, Items.COBBLESTONE);
                    helper.assertTrue(moved > 0,
                            "FF_FAULT: hoppergadgetry grated_hopper+duct failed to move items before freeze");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, chutePos),
                            "FF_FAULT: hoppergadgetry:chute ticker must be replaced");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, ductPos),
                            "FF_FAULT: hoppergadgetry:duct ticker must be replaced");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, gratedPos),
                            "FF_FAULT: hoppergadgetry:grated_hopper ticker must be replaced");
                    frozenDstCount.set(SingleChunkArena.countItem(dstChest, Items.COBBLESTONE));
                })
                .thenExecuteAfter(40, () -> {
                    int duringFreeze = SingleChunkArena.countItem(dstChest, Items.COBBLESTONE);
                    helper.assertTrue(duringFreeze == frozenDstCount.get(),
                            "FF_FAULT: hoppergadgetry moved items while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(25, () -> {
                    int afterUnfreeze = SingleChunkArena.countItem(dstChest, Items.COBBLESTONE);
                    helper.assertTrue(afterUnfreeze > frozenDstCount.get(),
                            "FF_FAULT: hoppergadgetry did not resume item transfer after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void simpleCopperPipes(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block copperPipe = CompatTestSupport.requireBlock(helper, "simple_copper_pipes", "copper_pipe");
        Block copperFitting = CompatTestSupport.requireBlock(helper, "simple_copper_pipes", "copper_fitting");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                CompatTestSupport.withFacing(copperPipe, Direction.EAST),
                "simple_copper_pipes:copper_pipe");
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                copperFitting.defaultBlockState(),
                "simple_copper_pipes:copper_fitting");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos pipePos = arena.pos(3, 1, 4); // bottom surface of box
        BlockPos extHopperPos = arena.pos(3, 0, 4); // external hopper below
        arena.setBlock(pipePos, CompatTestSupport.withFacing(copperPipe, Direction.DOWN));
        CompatTestSupport.assertValidAndClean(
                helper, control, level, controllerPos, box, "simple_copper_pipes isolation");

        BlockEntity pipeBe = level.getBlockEntity(pipePos);
        helper.assertTrue(pipeBe instanceof Container,
                "FF_FAULT: Expected Container BlockEntity for simple_copper_pipes:copper_pipe");
        ((Container) pipeBe).setItem(0, new ItemStack(Items.COPPER_INGOT, 8));

        control.isolate(level, box);
        arena.placeHopper(extHopperPos, Direction.EAST);
        HopperBlockEntity extHopper = (HopperBlockEntity) level.getBlockEntity(extHopperPos);
        helper.assertTrue(extHopper != null, "FF_FAULT: Missing external HopperBlockEntity");

        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(SingleChunkArena.countAllItems(extHopper) == 0,
                            "FF_FAULT: isolate failed to block external hopper pull from copper_pipe");
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, pipePos),
                            "FF_FAULT: simple_copper_pipes:copper_pipe must report isFrozen=true");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, pipePos),
                            "FF_FAULT: simple_copper_pipes:copper_pipe ticker must be replaced");
                })
                .thenExecuteAfter(40, () -> {
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                    helper.assertFalse(FFServices.query().isFrozen(level, pipePos),
                            "FF_FAULT: copper_pipe still frozen after unfreeze");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, pipePos),
                            "FF_FAULT: copper_pipe ticker still replaced after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void tesseract(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);

        Block tesseractBlock = CompatTestSupport.requireBlock(helper, "tesseract", "tesseract");
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, tesseractBlock, "tesseract:tesseract");
        helper.succeed();
    }

    public static void entangled(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);

        Block entangledBlock = CompatTestSupport.requireBlock(helper, "entangled", "block");
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, entangledBlock, "entangled:block");
        helper.succeed();
    }
}
