package dev.jackmeds.freezefactory.compat;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.test.SingleChunkArena;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Automated 26.3 NeoForge compatibility GameTests for tech, power, and factory mods:
 * Mekanism (+ Generators), EnderIO, AE2, Energized Power, Modern Dynamics, RFTools (Power/Utility/Builder),
 * XNet, and Integrated Tunnels / Integrated Dynamics.
 */
public final class CompatTechFactoryTests {
    private CompatTechFactoryTests() {
    }

    public static void mekanismCore(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block digitalMiner = CompatTestSupport.requireBlock(helper, "mekanism", "digital_miner");
        Block dimensionalStabilizer = CompatTestSupport.requireBlock(helper, "mekanism", "dimensional_stabilizer");
        Block quantumEntangloporter = CompatTestSupport.requireBlock(helper, "mekanism", "quantum_entangloporter");
        Block universalCable = CompatTestSupport.requireBlock(helper, "mekanism", "basic_universal_cable");
        Block logisticalTransporter = CompatTestSupport.requireBlock(helper, "mekanism", "basic_logistical_transporter");
        Block energizedSmelter = CompatTestSupport.requireBlock(helper, "mekanism", "energized_smelter");

        // (a) Blacklisted blocks
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, digitalMiner, "mekanism:digital_miner");
        CompatTestSupport.assertBlacklistedViaCreate(
                helper, arena, control, dimensionalStabilizer, "mekanism:dimensional_stabilizer");
        CompatTestSupport.assertBlacklistedViaCreate(
                helper, arena, control, quantumEntangloporter, "mekanism:quantum_entangloporter");

        // (b) External transmitters -> BOUNDARY_LEAK
        BlockPos leakSurface = arena.pos(3, 2, 4);
        BlockPos leakOuter = arena.pos(2, 2, 4);
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                leakSurface,
                Blocks.FURNACE.defaultBlockState(),
                leakOuter,
                universalCable.defaultBlockState(),
                "mekanism:basic_universal_cable");
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                leakSurface,
                Blocks.FURNACE.defaultBlockState(),
                leakOuter,
                logisticalTransporter.defaultBlockState(),
                "mekanism:basic_logistical_transporter");

        // (c) In-box mekanism:energized_smelter with SIDE_CONFIG applied
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos smelterPos = arena.pos(4, 2, 4);
        arena.setBlock(smelterPos, CompatTestSupport.withFacing(energizedSmelter, Direction.NORTH));
        BlockEntity smelterBe = level.getBlockEntity(smelterPos);
        helper.assertTrue(smelterBe != null, "FF_FAULT: Missing Mekanism energized_smelter BlockEntity");
        smelterBe.applyComponentsFromItemStack(new ItemStack(energizedSmelter));

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "mekanism energized_smelter");

        int energyInserted = CompatTestSupport.insertEnergyCap(level, smelterPos, Direction.SOUTH, 50000);
        helper.assertTrue(energyInserted > 0, "FF_FAULT: Expected Mekanism energized_smelter to accept FE");
        int oreInserted = CompatTestSupport.insertItemCap(level, smelterPos, Direction.UP, Items.IRON_ORE, 4);
        helper.assertTrue(oreInserted == 4,
                "FF_FAULT: Expected Mekanism energized_smelter to accept 4 iron_ore after SIDE_CONFIG");

        CompoundTag initialSnap = CompatTestSupport.snapshotBe(helper, level, smelterPos, "energized_smelter");
        AtomicReference<CompoundTag> frozenSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    CompoundTag preFreeze = CompatTestSupport.snapshotBe(helper, level, smelterPos, "energized_smelter");
                    helper.assertFalse(preFreeze.equals(initialSnap),
                            "FF_FAULT: Mekanism energized_smelter did not progress smelting before freeze");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, smelterPos),
                            "FF_FAULT: Mekanism energized_smelter must be frozen");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, smelterPos),
                            "FF_FAULT: Mekanism energized_smelter ticker must be replaced");
                    frozenSnap.set(CompatTestSupport.snapshotBe(helper, level, smelterPos, "energized_smelter"));
                })
                .thenExecuteAfter(40, () -> {
                    CompoundTag after40 = CompatTestSupport.snapshotBe(helper, level, smelterPos, "energized_smelter");
                    helper.assertTrue(after40.equals(frozenSnap.get()),
                            "FF_FAULT: Mekanism energized_smelter NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenWaitUntil(() -> {
                    long ingots = CompatTestSupport.countItemCap(level, smelterPos, Direction.WEST, Items.IRON_INGOT);
                    helper.assertTrue(ingots > 0L,
                            "FF_FAULT: Mekanism energized_smelter did not produce iron_ingot after unfreeze");
                })
                .thenExecute(() -> SealDataAccess.remove(level, controllerPos))
                .thenSucceed();
    }

    public static void mekanismGenerators(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block fissionCasing = CompatTestSupport.requireBlock(helper, "mekanismgenerators", "fission_reactor_casing");
        Block fissionPort = CompatTestSupport.requireBlock(helper, "mekanismgenerators", "fission_reactor_port");
        Block fusionController = CompatTestSupport.requireBlock(helper, "mekanismgenerators", "fusion_reactor_controller");
        Block turbineValve = CompatTestSupport.requireBlock(helper, "mekanismgenerators", "turbine_valve");
        Block heatGenerator = CompatTestSupport.requireBlock(helper, "mekanismgenerators", "heat_generator");
        Block energizedSmelter = CompatTestSupport.requireBlock(helper, "mekanism", "energized_smelter");

        // (a) Registry & placement verification for nuclear & turbine blocks
        BlockPos checkPos = arena.pos(4, 2, 4);
        for (Block b : new Block[]{fissionCasing, fissionPort, fusionController, turbineValve}) {
            arena.setBlock(checkPos, b);
            helper.assertTrue(level.getBlockState(checkPos).is(b),
                    "FF_FAULT: Expected " + b + " at " + checkPos);
            arena.setBlock(checkPos, Blocks.AIR);
        }

        // (b) In-box heat_generator with lava boost pushing FE north into energized_smelter
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 8);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos smelterPos = arena.pos(4, 2, 4);
        BlockPos heatGenPos = arena.pos(4, 2, 5);
        BlockPos lavaPos = arena.pos(4, 2, 6);

        arena.setBlock(smelterPos, CompatTestSupport.withFacing(energizedSmelter, Direction.NORTH));
        BlockEntity smelterBe = level.getBlockEntity(smelterPos);
        helper.assertTrue(smelterBe != null, "FF_FAULT: Missing energized_smelter BlockEntity");
        smelterBe.applyComponentsFromItemStack(new ItemStack(energizedSmelter));

        arena.setBlock(heatGenPos, CompatTestSupport.withFacing(heatGenerator, Direction.NORTH));
        arena.setBlock(lavaPos, Blocks.LAVA);

        CompatTestSupport.assertValidAndClean(
                helper, control, level, controllerPos, box, "mekanismgenerators heat_generator");

        int heatCoalIn = CompatTestSupport.insertItemCap(level, heatGenPos, Direction.UP, Items.COAL, 8);
        helper.assertTrue(heatCoalIn == 8, "FF_FAULT: Expected mekanismgenerators:heat_generator to accept coal");

        AtomicReference<Long> frozenSmelterEnergy = new AtomicReference<>(0L);
        AtomicReference<CompoundTag> frozenHeatGenSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    long energy = CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.SOUTH);
                    helper.assertTrue(energy > 0L,
                            "FF_FAULT: Expected Mekanism heat_generator (with lava boost) to push FE into smelter");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, heatGenPos),
                            "FF_FAULT: Mekanism heat_generator ticker must be replaced");
                    frozenSmelterEnergy.set(CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.SOUTH));
                    frozenHeatGenSnap.set(CompatTestSupport.snapshotBe(helper, level, heatGenPos, "heat_generator"));
                })
                .thenExecuteAfter(40, () -> {
                    long energyAfter40 = CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.SOUTH);
                    CompoundTag snapAfter40 = CompatTestSupport.snapshotBe(helper, level, heatGenPos, "heat_generator");
                    helper.assertTrue(energyAfter40 == frozenSmelterEnergy.get(),
                            "FF_FAULT: Smelter energy changed while heat_generator was frozen");
                    helper.assertTrue(snapAfter40.equals(frozenHeatGenSnap.get()),
                            "FF_FAULT: heat_generator NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    long resumedEnergy = CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.SOUTH);
                    helper.assertTrue(resumedEnergy > frozenSmelterEnergy.get(),
                            "FF_FAULT: heat_generator did not resume FE generation within 20 ticks after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void enderio(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block poweredSpawner = CompatTestSupport.requireBlock(helper, "enderio", "powered_spawner");
        Block alloySmelter = CompatTestSupport.requireBlock(helper, "enderio", "alloy_smelter");
        Block stirlingGen = CompatTestSupport.requireBlock(helper, "enderio", "stirling_generator");
        Item basicCapacitor = CompatTestSupport.requireItem(helper, "enderio", "basic_capacitor");

        // (a) Blacklisted
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, poweredSpawner, "enderio:powered_spawner");

        // (b) External alloy_smelter -> BOUNDARY_LEAK
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                alloySmelter.defaultBlockState(),
                "enderio:alloy_smelter");

        // (c) In-box stirling_generator (with basic_capacitor + coal) -> alloy_smelter (with basic_capacitor)
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos stirlingPos = arena.pos(4, 2, 4);
        BlockPos smelterPos = arena.pos(5, 2, 4);
        arena.setBlock(stirlingPos, stirlingGen);
        arena.setBlock(smelterPos, alloySmelter);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "enderio stirling loop");

        int capInserted = CompatTestSupport.insertItemCap(level, stirlingPos, Direction.UP, basicCapacitor, 1);
        helper.assertTrue(capInserted == 1,
                "FF_FAULT: Expected enderio:stirling_generator to accept enderio:basic_capacitor");
        int smelterCapInserted = CompatTestSupport.insertItemCap(level, smelterPos, Direction.UP, basicCapacitor, 1);
        helper.assertTrue(smelterCapInserted == 1,
                "FF_FAULT: Expected enderio:alloy_smelter to accept enderio:basic_capacitor");
        int coalInserted = CompatTestSupport.insertItemCap(level, stirlingPos, Direction.UP, Items.COAL, 8);
        helper.assertTrue(coalInserted == 8, "FF_FAULT: Expected enderio:stirling_generator to accept coal");

        AtomicReference<Long> frozenSmelterEnergy = new AtomicReference<>(0L);
        AtomicReference<CompoundTag> frozenStirlingSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    long energy = CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.WEST);
                    helper.assertTrue(energy > 0L,
                            "FF_FAULT: Expected EnderIO stirling_generator to push FE into alloy_smelter");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, stirlingPos),
                            "FF_FAULT: EnderIO stirling_generator must be frozen");
                    frozenSmelterEnergy.set(CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.WEST));
                    frozenStirlingSnap.set(CompatTestSupport.snapshotBe(helper, level, stirlingPos, "stirling_generator"));
                })
                .thenExecuteAfter(40, () -> {
                    long smelterAfter40 = CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.WEST);
                    CompoundTag stirlingAfter40 =
                            CompatTestSupport.snapshotBe(helper, level, stirlingPos, "stirling_generator");
                    helper.assertTrue(smelterAfter40 == frozenSmelterEnergy.get(),
                            "FF_FAULT: EnderIO alloy_smelter FE changed while frozen");
                    helper.assertTrue(stirlingAfter40.equals(frozenStirlingSnap.get()),
                            "FF_FAULT: EnderIO stirling_generator NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    long resumedEnergy = CompatTestSupport.getEnergyAmount(level, smelterPos, Direction.WEST);
                    helper.assertTrue(resumedEnergy > frozenSmelterEnergy.get(),
                            "FF_FAULT: EnderIO stirling_generator did not resume FE generation after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void ae2Core(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block spatialAnchor = CompatTestSupport.requireBlock(helper, "ae2", "spatial_anchor");
        Block spatialIoPort = CompatTestSupport.requireBlock(helper, "ae2", "spatial_io_port");
        Block quantumRing = CompatTestSupport.requireBlock(helper, "ae2", "quantum_ring");
        Block charger = CompatTestSupport.requireBlock(helper, "ae2", "charger");
        Block inscriber = CompatTestSupport.requireBlock(helper, "ae2", "inscriber");
        Block resonanceGen = CompatTestSupport.requireBlock(helper, "ae2", "crystal_resonance_generator");
        Item certusCrystal = CompatTestSupport.requireItem(helper, "ae2", "certus_quartz_crystal");
        Item chargedCrystal = CompatTestSupport.requireItem(helper, "ae2", "charged_certus_quartz_crystal");

        // (a) Blacklisted
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, spatialAnchor, "ae2:spatial_anchor");
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, spatialIoPort, "ae2:spatial_io_port");
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, quantumRing, "ae2:quantum_ring");

        // (b) External charger / inscriber -> BOUNDARY_LEAK
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                CompatTestSupport.withFacing(charger, Direction.EAST),
                "ae2:charger");
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                inscriber.defaultBlockState(),
                "ae2:inscriber");

        // (c) In-box charger + crystal_resonance_generator charging certus_quartz_crystal
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos chargerPos = arena.pos(4, 2, 4);
        BlockPos genPos = arena.pos(4, 3, 4);
        arena.setBlock(chargerPos, CompatTestSupport.withFacing(charger, Direction.NORTH));
        arena.setBlock(genPos, CompatTestSupport.withFacing(resonanceGen, Direction.UP));

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "ae2 charger");

        int inserted = CompatTestSupport.insertItemCap(level, chargerPos, Direction.SOUTH, certusCrystal, 1);
        helper.assertTrue(inserted == 1, "FF_FAULT: Expected ae2:charger to accept certus_quartz_crystal");

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(
                            CompatTestSupport.countItemCap(level, chargerPos, Direction.SOUTH, chargedCrystal) == 0L,
                            "AE2 charger finished charging before freeze test started");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, chargerPos),
                            "FF_FAULT: AE2 charger must report isFrozen=true");
                })
                .thenExecuteAfter(40, () -> {
                    long chargedDuringFreeze =
                            CompatTestSupport.countItemCap(level, chargerPos, Direction.SOUTH, chargedCrystal);
                    helper.assertTrue(chargedDuringFreeze == 0L,
                            "FF_FAULT: AE2 charger completed charging while box was frozen for 40 gt");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenWaitUntil(() -> {
                    long charged = CompatTestSupport.countItemCap(level, chargerPos, Direction.SOUTH, chargedCrystal);
                    helper.assertTrue(charged >= 1L,
                            "FF_FAULT: AE2 charger did not produce charged_certus_quartz_crystal after unfreeze");
                })
                .thenExecute(() -> SealDataAccess.remove(level, controllerPos))
                .thenSucceed();
    }

    public static void energizedPower(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block copperCable = CompatTestSupport.requireBlock(helper, "energizedpower", "copper_cable");
        Block coalEngine = CompatTestSupport.requireBlock(helper, "energizedpower", "coal_engine");
        Block crusher = CompatTestSupport.requireBlock(helper, "energizedpower", "crusher");

        // (a) External cable -> BOUNDARY_LEAK
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                copperCable.defaultBlockState(),
                "energizedpower:copper_cable");

        // (b) In-box coal_engine -> copper_cable -> crusher (deepslate -> cobbled_deepslate)
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(8, 5, 2);
        BlockPos outputPortPos = arena.pos(8, 1, 8);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos enginePos = arena.pos(4, 2, 4);
        BlockPos cablePos = arena.pos(5, 2, 4);
        BlockPos crusherPos = arena.pos(6, 2, 4);
        arena.setBlock(enginePos, coalEngine);
        arena.setBlock(cablePos, copperCable);
        arena.setBlock(crusherPos, crusher);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "energizedpower crusher");

        int coalIn = CompatTestSupport.insertItemCap(level, enginePos, Direction.UP, Items.COAL, 8);
        helper.assertTrue(coalIn == 8, "FF_FAULT: Expected energizedpower:coal_engine to accept coal");
        int oreIn = CompatTestSupport.insertItemCap(level, crusherPos, Direction.UP, Items.DEEPSLATE, 4);
        helper.assertTrue(oreIn == 4, "FF_FAULT: Expected energizedpower:crusher to accept deepslate");

        CompoundTag initialCrusher = CompatTestSupport.snapshotBe(helper, level, crusherPos, "crusher");
        AtomicReference<CompoundTag> frozenCrusher = new AtomicReference<>();
        AtomicReference<Long> frozenCrusherEnergy = new AtomicReference<>(0L);

        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    long crusherEnergy = CompatTestSupport.getEnergyAmount(level, crusherPos, Direction.WEST);
                    long engineEnergy = CompatTestSupport.getEnergyAmount(level, enginePos, Direction.EAST);
                    helper.assertTrue(crusherEnergy > 0L || engineEnergy > 0L,
                            "FF_FAULT: Expected EnergizedPower coal_engine/crusher to generate/transfer FE");
                    CompoundTag preFreeze = CompatTestSupport.snapshotBe(helper, level, crusherPos, "crusher");
                    helper.assertFalse(preFreeze.equals(initialCrusher),
                            "FF_FAULT: EnergizedPower crusher did not progress before freeze");

                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, enginePos),
                            "FF_FAULT: EnergizedPower coal_engine ticker must be replaced");
                    frozenCrusher.set(CompatTestSupport.snapshotBe(helper, level, crusherPos, "crusher"));
                    frozenCrusherEnergy.set(CompatTestSupport.getEnergyAmount(level, crusherPos, Direction.WEST));
                })
                .thenExecuteAfter(40, () -> {
                    CompoundTag after40 = CompatTestSupport.snapshotBe(helper, level, crusherPos, "crusher");
                    long energyAfter40 = CompatTestSupport.getEnergyAmount(level, crusherPos, Direction.WEST);
                    helper.assertTrue(after40.equals(frozenCrusher.get()),
                            "FF_FAULT: EnergizedPower crusher NBT mutated while frozen");
                    helper.assertTrue(energyAfter40 == frozenCrusherEnergy.get(),
                            "FF_FAULT: EnergizedPower crusher energy changed while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenWaitUntil(() -> {
                    long out = CompatTestSupport.countItemCap(
                            level, crusherPos, Direction.DOWN, Items.COBBLED_DEEPSLATE);
                    helper.assertTrue(out >= 1L,
                            "FF_FAULT: EnergizedPower crusher did not produce cobbled_deepslate after unfreeze");
                })
                .thenExecute(() -> SealDataAccess.remove(level, controllerPos))
                .thenSucceed();
    }

    public static void modernDynamics(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block itemPipe = CompatTestSupport.requireBlock(helper, "moderndynamics", "item_pipe");

        // External item_pipe -> BOUNDARY_LEAK (MIEnergyCable returns null cap without MI; item_pipe exposes Item cap)
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                itemPipe.defaultBlockState(),
                "moderndynamics:item_pipe");

        // In-box item_pipe line -> chest + isolation + freeze/unfreeze
        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(7, 5, 3);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos pipeA = arena.pos(3, 2, 4); // on WEST surface of box
        BlockPos pipeB = arena.pos(4, 2, 4);
        BlockPos pipeC = arena.pos(5, 2, 4);
        BlockPos dstChestPos = arena.pos(6, 2, 4);
        arena.setBlock(pipeA, itemPipe);
        arena.setBlock(pipeB, itemPipe);
        arena.setBlock(pipeC, itemPipe);
        arena.setBlock(dstChestPos, Blocks.CHEST);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "moderndynamics item_pipe");

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    int inserted = CompatTestSupport.insertItemCap(
                            level, pipeA, Direction.EAST, Items.IRON_INGOT, 4);
                    helper.assertTrue(inserted == 4,
                            "FF_FAULT: Expected moderndynamics:item_pipe to accept 4 iron_ingot internally");

                    control.isolate(level, box);
                    helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, pipeA, Direction.WEST) == null,
                            "FF_FAULT: isolate must block external Item capability on surface item_pipe");
                    helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, pipeA, Direction.EAST) != null,
                            "FF_FAULT: isolate must allow internal Item capability on item_pipe");

                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, pipeA),
                            "FF_FAULT: moderndynamics:item_pipe must report isFrozen=true");
                })
                .thenExecuteAfter(20, () -> {
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(5, () -> {
                    int insertedAfter = CompatTestSupport.insertItemCap(
                            level, pipeA, Direction.EAST, Items.GOLD_INGOT, 4);
                    helper.assertTrue(insertedAfter == 4,
                            "FF_FAULT: moderndynamics:item_pipe Item transfer failed after unfreeze");
                })
                .thenWaitUntil(() -> {
                    long gold = CompatTestSupport.countItemCap(level, dstChestPos, Direction.WEST, Items.GOLD_INGOT);
                    helper.assertTrue(gold == 4L,
                            "FF_FAULT: moderndynamics:item_pipe did not deliver gold_ingot to chest after unfreeze");
                })
                .thenExecute(() -> SealDataAccess.remove(level, controllerPos))
                .thenSucceed();
    }

    public static void rfToolsPower(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block dimensionalCell = CompatTestSupport.requireBlock(helper, "rftoolspower", "dimensionalcell");
        Block cell1 = CompatTestSupport.requireBlock(helper, "rftoolspower", "cell1");
        Block coalGen = CompatTestSupport.requireBlock(helper, "rftoolspower", "coalgenerator");
        Block machineInfuser = CompatTestSupport.requireBlock(helper, "rftoolsbase", "machine_infuser");

        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, dimensionalCell, "rftoolspower:dimensionalcell");
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                cell1.defaultBlockState(),
                "rftoolspower:cell1");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos genPos = arena.pos(4, 2, 4);
        BlockPos infuserPos = arena.pos(5, 2, 4);
        arena.setBlock(genPos, coalGen);
        arena.setBlock(infuserPos, machineInfuser);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "rftoolspower coalgenerator");

        int coalIn = CompatTestSupport.insertItemCap(level, genPos, Direction.UP, Items.COAL, 8);
        helper.assertTrue(coalIn == 8, "FF_FAULT: Expected rftoolspower:coalgenerator to accept coal");

        AtomicReference<Long> frozenInfuserEnergy = new AtomicReference<>(0L);
        AtomicReference<CompoundTag> frozenGenSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    long energy = CompatTestSupport.getEnergyAmount(level, infuserPos, Direction.WEST);
                    helper.assertTrue(energy > 0L,
                            "FF_FAULT: Expected rftoolspower:coalgenerator to push FE into rftoolsbase:machine_infuser");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, genPos),
                            "FF_FAULT: rftoolspower:coalgenerator ticker must be replaced");
                    frozenInfuserEnergy.set(CompatTestSupport.getEnergyAmount(level, infuserPos, Direction.WEST));
                    frozenGenSnap.set(CompatTestSupport.snapshotBe(helper, level, genPos, "coalgenerator"));
                })
                .thenExecuteAfter(40, () -> {
                    long energyAfter40 = CompatTestSupport.getEnergyAmount(level, infuserPos, Direction.WEST);
                    CompoundTag genAfter40 = CompatTestSupport.snapshotBe(helper, level, genPos, "coalgenerator");
                    helper.assertTrue(energyAfter40 == frozenInfuserEnergy.get(),
                            "FF_FAULT: rftoolsbase:machine_infuser FE changed while frozen");
                    helper.assertTrue(genAfter40.equals(frozenGenSnap.get()),
                            "FF_FAULT: rftoolspower:coalgenerator NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    long resumed = CompatTestSupport.getEnergyAmount(level, infuserPos, Direction.WEST);
                    helper.assertTrue(resumed > frozenInfuserEnergy.get(),
                            "FF_FAULT: rftoolspower:coalgenerator did not resume FE generation after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void rfToolsUtility(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block matterTransmitter = CompatTestSupport.requireBlock(helper, "rftoolsutility", "matter_transmitter");
        Block spawner = CompatTestSupport.requireBlock(helper, "rftoolsutility", "spawner");
        Block crafter1 = CompatTestSupport.requireBlock(helper, "rftoolsutility", "crafter1");
        Block timer = CompatTestSupport.requireBlock(helper, "rftoolsutility", "timer");

        CompatTestSupport.assertBlacklistedViaCreate(
                helper, arena, control, matterTransmitter, "rftoolsutility:matter_transmitter");
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, spawner, "rftoolsutility:spawner");
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                crafter1.defaultBlockState(),
                "rftoolsutility:crafter1");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos timerPos = arena.pos(4, 2, 4);
        BlockPos crafterPos = arena.pos(5, 2, 4);
        arena.setBlock(timerPos, timer);
        arena.setBlock(crafterPos, crafter1);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "rftoolsutility timer+crafter1");

        AtomicReference<CompoundTag> frozenTimerSnap = new AtomicReference<>();
        AtomicReference<CompoundTag> frozenCrafterSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, timerPos),
                            "FF_FAULT: rftoolsutility:timer must report isFrozen=true");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, timerPos),
                            "FF_FAULT: rftoolsutility:timer ticker must be replaced");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, crafterPos),
                            "FF_FAULT: rftoolsutility:crafter1 ticker must be replaced");
                    frozenTimerSnap.set(CompatTestSupport.snapshotBe(helper, level, timerPos, "timer"));
                    frozenCrafterSnap.set(CompatTestSupport.snapshotBe(helper, level, crafterPos, "crafter1"));
                })
                .thenExecuteAfter(40, () -> {
                    CompoundTag timerAfter40 = CompatTestSupport.snapshotBe(helper, level, timerPos, "timer");
                    CompoundTag crafterAfter40 = CompatTestSupport.snapshotBe(helper, level, crafterPos, "crafter1");
                    helper.assertTrue(timerAfter40.equals(frozenTimerSnap.get()),
                            "FF_FAULT: rftoolsutility:timer NBT mutated while frozen");
                    helper.assertTrue(crafterAfter40.equals(frozenCrafterSnap.get()),
                            "FF_FAULT: rftoolsutility:crafter1 NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertFalse(FFServices.query().isFrozen(level, timerPos),
                            "FF_FAULT: rftoolsutility:timer still frozen after unfreeze");
                    CompoundTag timerResumed = CompatTestSupport.snapshotBe(helper, level, timerPos, "timer");
                    helper.assertFalse(timerResumed.equals(frozenTimerSnap.get()),
                            "FF_FAULT: rftoolsutility:timer did not resume counting after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void rfToolsBuilder(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);

        Block builder = CompatTestSupport.requireBlock(helper, "rftoolsbuilder", "builder");
        Block mover = CompatTestSupport.requireBlock(helper, "rftoolsbuilder", "mover");
        Block spaceChamber = CompatTestSupport.requireBlock(helper, "rftoolsbuilder", "space_chamber_controller");

        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, builder, "rftoolsbuilder:builder");
        CompatTestSupport.assertBlacklistedViaCreate(helper, arena, control, mover, "rftoolsbuilder:mover");
        CompatTestSupport.assertBlacklistedViaCreate(
                helper, arena, control, spaceChamber, "rftoolsbuilder:space_chamber_controller");

        helper.succeed();
    }

    public static void xnet(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block connector = CompatTestSupport.requireBlock(helper, "xnet", "connector");
        Block xnetController = CompatTestSupport.requireBlock(helper, "xnet", "controller");
        Block netCable = CompatTestSupport.requireBlock(helper, "xnet", "netcable");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                connector.defaultBlockState(),
                "xnet:connector");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(7, 5, 3);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos xnetCtrlPos = arena.pos(3, 2, 4); // on WEST surface
        BlockPos xnetConnPos = arena.pos(4, 2, 4);
        BlockPos xnetCablePos = arena.pos(5, 2, 4);
        arena.setBlock(xnetCtrlPos, xnetController);
        arena.setBlock(xnetConnPos, connector);
        arena.setBlock(xnetCablePos, netCable);

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "xnet setup");

        int energyIn = CompatTestSupport.insertEnergyCap(level, xnetCtrlPos, Direction.EAST, 1000);
        helper.assertTrue(energyIn > 0, "FF_FAULT: Expected xnet:controller to accept FE internally");

        AtomicReference<CompoundTag> frozenSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    control.isolate(level, box);
                    helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, xnetCtrlPos, Direction.WEST) == null,
                            "FF_FAULT: isolate must block external Energy capability on xnet:controller");
                    helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, xnetCtrlPos, Direction.EAST) != null,
                            "FF_FAULT: isolate must preserve internal Energy capability on xnet:controller");

                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, xnetCtrlPos),
                            "FF_FAULT: xnet:controller must report isFrozen=true");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, xnetCtrlPos),
                            "FF_FAULT: xnet:controller ticker must be replaced");
                    frozenSnap.set(CompatTestSupport.snapshotBe(helper, level, xnetCtrlPos, "xnet:controller"));
                })
                .thenExecuteAfter(40, () -> {
                    CompoundTag after40 = CompatTestSupport.snapshotBe(helper, level, xnetCtrlPos, "xnet:controller");
                    helper.assertTrue(after40.equals(frozenSnap.get()),
                            "FF_FAULT: xnet:controller NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertFalse(FFServices.query().isFrozen(level, xnetCtrlPos),
                            "FF_FAULT: xnet:controller still frozen after unfreeze");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, xnetCtrlPos),
                            "FF_FAULT: xnet:controller ticker still replaced after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    public static void integratedTunnels(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = CompatTestSupport.requireControl(helper);
        ServerLevel level = arena.level();

        Block coalGenerator = CompatTestSupport.requireBlock(helper, "integrateddynamics", "coal_generator");
        Block energyBattery = CompatTestSupport.requireBlock(helper, "integrateddynamics", "energy_battery");
        Block dryingBasin = CompatTestSupport.requireBlock(helper, "integrateddynamics", "mechanical_drying_basin");

        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                coalGenerator.defaultBlockState(),
                "integrateddynamics:coal_generator");
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                arena.pos(3, 2, 4),
                Blocks.FURNACE.defaultBlockState(),
                arena.pos(2, 2, 4),
                dryingBasin.defaultBlockState(),
                "integrateddynamics:mechanical_drying_basin");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 5, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos genPos = arena.pos(4, 2, 4);
        BlockPos batteryPos = arena.pos(5, 2, 4);
        arena.setBlock(genPos, coalGenerator);
        arena.setBlock(batteryPos, energyBattery);

        CompatTestSupport.assertValidAndClean(
                helper, control, level, controllerPos, box, "integrateddynamics coal_generator");

        int coalIn = CompatTestSupport.insertItemCap(level, genPos, Direction.UP, Items.COAL, 8);
        helper.assertTrue(coalIn == 8, "FF_FAULT: Expected integrateddynamics:coal_generator to accept coal");

        AtomicReference<Long> frozenBatteryEnergy = new AtomicReference<>(0L);
        AtomicReference<CompoundTag> frozenGenSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    long energy = CompatTestSupport.getEnergyAmount(level, batteryPos, Direction.WEST);
                    helper.assertTrue(energy > 0L,
                            "FF_FAULT: Expected integrateddynamics:coal_generator to charge energy_battery");
                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, genPos),
                            "FF_FAULT: integrateddynamics:coal_generator must be frozen");
                    frozenBatteryEnergy.set(CompatTestSupport.getEnergyAmount(level, batteryPos, Direction.WEST));
                    frozenGenSnap.set(CompatTestSupport.snapshotBe(helper, level, genPos, "id_coal_generator"));
                })
                .thenExecuteAfter(40, () -> {
                    long energyAfter40 = CompatTestSupport.getEnergyAmount(level, batteryPos, Direction.WEST);
                    CompoundTag genAfter40 = CompatTestSupport.snapshotBe(helper, level, genPos, "id_coal_generator");
                    helper.assertTrue(energyAfter40 == frozenBatteryEnergy.get(),
                            "FF_FAULT: integrateddynamics:energy_battery FE changed while frozen");
                    helper.assertTrue(genAfter40.equals(frozenGenSnap.get()),
                            "FF_FAULT: integrateddynamics:coal_generator NBT mutated while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    long resumed = CompatTestSupport.getEnergyAmount(level, batteryPos, Direction.WEST);
                    helper.assertTrue(resumed > frozenBatteryEnergy.get(),
                            "FF_FAULT: integrateddynamics:coal_generator did not resume charging after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }
}
