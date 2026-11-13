package dev.jackmeds.freezefactory.compat;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SamplingSession;
import dev.jackmeds.freezefactory.api.SamplingStepResult;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.test.SingleChunkArena;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * 8 headless AUTO third-party mod compatibility scenarios (PLAN §5.2, §8.1, §8.2, §8.3; docs/COMPAT_MODS.md).
 *
 * <p>All third-party mod blocks are resolved dynamically via
 * {@link BuiltInRegistries#BLOCK}{@code .getOptional(Identifier.fromNamespaceAndPath(...))} so that
 * {@code compileCompatTestJava} succeeds without hard compile-time dependencies on external mod jars.
 */
public final class CompatModGameTests {
    private CompatModGameTests() {
    }

    /** Baseline no-FF smoke test used when {@code FF_COMPAT_NO_FF=1} or when no target compat mod is active. */
    public static void baselineSmoke(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        ServerLevel level = helper.getLevel();
        BlockPos checkPos = helper.absolutePos(BlockPos.ZERO);
        helper.assertTrue(level.isLoaded(checkPos), "Baseline smoke chunk must be loaded");
        helper.succeed();
    }

    /**
     * 1) {@code compat_pipez} ({@code slug=pipez}, {@code modId=pipez}):
     * <ul>
     *   <li>P2: external {@code pipez:item_pipe} extracting directly from in-box surface furnace triggers
     *       {@link RejectReason#BOUNDARY_LEAK} at {@code surfaceFurnacePos}.</li>
     *   <li>P1: external {@code pipez:item_pipe} feeding {@code input_port} + internal {@code pipez:item_pipe}
     *       extracting from in-box blast furnace into output hopper line passes boundary audit and converges in
     *       {@link SamplingSession} within {@link FFConfig#tolerance()}.</li>
     * </ul>
     */
    public static void pipez(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        SamplingService sampling = requireSampling(helper);
        ServerLevel level = arena.level();

        Block itemPipe = requireBlock(helper, "pipez", "item_pipe");

        // --- P2: Cross-boundary pipez:item_pipe bypassing ports into surface furnace -> BOUNDARY_LEAK ---
        BlockPos p2Controller = arena.pos(3, 1, 3);
        BlockPos p2InputPort = arena.pos(6, 4, 3);
        BlockPos p2OutputPort = arena.pos(6, 1, 6);
        BlockPos surfaceFurnacePos = arena.pos(3, 2, 4);
        BlockPos externalLeakPipePos = arena.pos(2, 2, 4);

        arena.setBlock(p2Controller, FFRegistry.CONTROLLER.get());
        arena.placePort(p2InputPort, true, Direction.WEST);
        arena.placePort(p2OutputPort, false, Direction.WEST);
        arena.setBlock(surfaceFurnacePos, Blocks.FURNACE);

        SealBox p2Box = SealBox.fromThreePoints(p2Controller, p2InputPort, p2OutputPort);
        Optional<RejectDiagnostic> cleanCheck = control.auditBoundary(level, p2Box);
        helper.assertTrue(cleanCheck.isEmpty(), "FF_FAULT: Clean box should pass boundary audit, got: " + cleanCheck);

        arena.setBlock(externalLeakPipePos, itemPipe);
        configurePipezExtracting(helper, level, itemPipe, externalLeakPipePos, Direction.EAST);

        Optional<RejectDiagnostic> leakAudit = control.auditBoundary(level, p2Box);
        helper.assertTrue(leakAudit.isPresent(),
                "FF_FAULT: External pipez:item_pipe extracting from surface furnace must fail auditBoundary");
        helper.assertTrue(leakAudit.get().reason() == RejectReason.BOUNDARY_LEAK,
                "FF_FAULT: Expected BOUNDARY_LEAK for pipez P2, got: " + leakAudit.get().reason());
        helper.assertTrue(leakAudit.get().positions().contains(surfaceFurnacePos),
                "FF_FAULT: Expected BOUNDARY_LEAK positions " + leakAudit.get().positions()
                        + " to contain surface furnace " + surfaceFurnacePos);

        // Clear P2 setup before building P1 compliant line
        arena.setBlock(externalLeakPipePos, Blocks.AIR);
        arena.setBlock(surfaceFurnacePos, Blocks.AIR);
        arena.setBlock(p2Controller, Blocks.AIR);
        arena.setBlock(p2InputPort, Blocks.AIR);
        arena.setBlock(p2OutputPort, Blocks.AIR);

        // --- P1: Compliant pipez:item_pipe feeding input_port and extracting from in-box BlastFurnace ---
        SingleChunkArena.BlastLine line = arena.buildBlastFurnaceLine();
        arena.setBlock(line.outHopper1Pos(), itemPipe);
        configurePipezExtracting(helper, level, itemPipe, line.outHopper1Pos(), Direction.UP);

        BlockPos externalSourceChestPos = arena.pos(4, 6, 4);
        BlockPos externalFeedPipePos = arena.pos(4, 5, 4);
        arena.setBlock(externalSourceChestPos, Blocks.CHEST);
        ChestBlockEntity sourceChestInit = (ChestBlockEntity) level.getBlockEntity(externalSourceChestPos);
        helper.assertTrue(sourceChestInit != null, "FF_FAULT: Missing external source ChestBlockEntity");
        sourceChestInit.setItem(0, new ItemStack(Items.IRON_ORE, 64));

        arena.setBlock(externalFeedPipePos, itemPipe);
        configurePipezExtracting(helper, level, itemPipe, externalFeedPipePos, Direction.UP);

        Optional<RejectDiagnostic> p1Audit = control.auditBoundary(level, line.box());
        helper.assertTrue(p1Audit.isEmpty(),
                "FF_FAULT: Compliant P1 pipez line should pass auditBoundary, got: " + p1Audit);

        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
        helper.assertTrue(furnace != null, "FF_FAULT: Missing BlastFurnaceBlockEntity in pipez P1");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 32));
        furnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));

        for (int i = 0; i < 9; i++) {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        }

        runBlastLineSamplingToConvergence(helper, arena, sampling, level, line, () -> {
            BlockEntity be = level.getBlockEntity(externalSourceChestPos);
            if (be instanceof Container chest) {
                chest.setItem(0, new ItemStack(Items.IRON_ORE, 64));
            }
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        });
    }

    /**
     * 2) {@code compat_copper_hopper} ({@code slug=copper-hopper}, {@code modId=copperhopper}):
     * <ul>
     *   <li>P2: external {@code copperhopper:copper_hopper} pointing at in-box surface furnace triggers
     *       {@link RejectReason#BOUNDARY_LEAK} at {@code surfaceFurnacePos}.</li>
     *   <li>P1: external {@code copperhopper:copper_hopper} feeding {@code input_port} + internal
     *       {@code copperhopper:copper_hopper} (pre-seeded with 1 {@code iron_ingot} filter item) below in-box blast
     *       furnace passes boundary audit and converges in {@link SamplingSession} within
     *       {@link FFConfig#tolerance()}.</li>
     * </ul>
     */
    public static void copperHopper(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        SamplingService sampling = requireSampling(helper);
        ServerLevel level = arena.level();

        Block copperHopperBlock = requireBlock(helper, "copperhopper", "copper_hopper");

        // --- P2: External copperhopper:copper_hopper pointing at surface furnace -> BOUNDARY_LEAK ---
        BlockPos p2Controller = arena.pos(3, 1, 3);
        BlockPos p2InputPort = arena.pos(6, 4, 3);
        BlockPos p2OutputPort = arena.pos(6, 1, 6);
        BlockPos surfaceFurnacePos = arena.pos(3, 2, 4);
        BlockPos externalCopperHopperPos = arena.pos(2, 2, 4);

        arena.setBlock(p2Controller, FFRegistry.CONTROLLER.get());
        arena.placePort(p2InputPort, true, Direction.WEST);
        arena.placePort(p2OutputPort, false, Direction.WEST);
        arena.setBlock(surfaceFurnacePos, Blocks.FURNACE);

        SealBox p2Box = SealBox.fromThreePoints(p2Controller, p2InputPort, p2OutputPort);
        Optional<RejectDiagnostic> cleanCheck = control.auditBoundary(level, p2Box);
        helper.assertTrue(cleanCheck.isEmpty(), "FF_FAULT: Clean box should pass boundary audit, got: " + cleanCheck);

        arena.setBlock(
                externalCopperHopperPos,
                copperHopperBlock.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));

        Optional<RejectDiagnostic> leakAudit = control.auditBoundary(level, p2Box);
        helper.assertTrue(leakAudit.isPresent(),
                "FF_FAULT: External copperhopper:copper_hopper pointing at surface furnace must fail auditBoundary");
        helper.assertTrue(leakAudit.get().reason() == RejectReason.BOUNDARY_LEAK,
                "FF_FAULT: Expected BOUNDARY_LEAK for copper-hopper P2, got: " + leakAudit.get().reason());
        helper.assertTrue(leakAudit.get().positions().contains(surfaceFurnacePos),
                "FF_FAULT: Expected BOUNDARY_LEAK positions " + leakAudit.get().positions()
                        + " to contain surface furnace " + surfaceFurnacePos);

        // Clear P2 setup before building P1 compliant line
        arena.setBlock(externalCopperHopperPos, Blocks.AIR);
        arena.setBlock(surfaceFurnacePos, Blocks.AIR);
        arena.setBlock(p2Controller, Blocks.AIR);
        arena.setBlock(p2InputPort, Blocks.AIR);
        arena.setBlock(p2OutputPort, Blocks.AIR);

        // --- P1: Compliant copperhopper:copper_hopper line ---
        SingleChunkArena.BlastLine line = arena.buildBlastFurnaceLine();
        arena.setBlock(
                line.outHopper1Pos(),
                copperHopperBlock.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        BlockEntity internalCohoBe = level.getBlockEntity(line.outHopper1Pos());
        helper.assertTrue(internalCohoBe instanceof Container,
                "FF_FAULT: Expected Container BlockEntity for internal copper_hopper at " + line.outHopper1Pos());
        // Copper Hopper requires 1 item in slot 0 as its filter; it pulls matching items and pushes when count >= 2
        ((Container) internalCohoBe).setItem(0, new ItemStack(Items.IRON_INGOT, 1));

        BlockPos externalFeedCohoPos = arena.pos(4, 5, 4);
        arena.setBlock(
                externalFeedCohoPos,
                copperHopperBlock.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        BlockEntity externalCohoBe = level.getBlockEntity(externalFeedCohoPos);
        helper.assertTrue(externalCohoBe instanceof Container,
                "FF_FAULT: Expected Container BlockEntity for external copper_hopper at " + externalFeedCohoPos);
        ((Container) externalCohoBe).setItem(0, new ItemStack(Items.IRON_ORE, 64));

        Optional<RejectDiagnostic> p1Audit = control.auditBoundary(level, line.box());
        helper.assertTrue(p1Audit.isEmpty(),
                "FF_FAULT: Compliant P1 copper-hopper line should pass auditBoundary, got: " + p1Audit);

        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
        helper.assertTrue(furnace != null, "FF_FAULT: Missing BlastFurnaceBlockEntity in copper-hopper P1");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 32));
        furnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));

        for (int i = 0; i < 9; i++) {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        }

        runBlastLineSamplingToConvergence(helper, arena, sampling, level, line, () -> {
            BlockEntity extBe = level.getBlockEntity(externalFeedCohoPos);
            if (extBe instanceof Container extCoho) {
                extCoho.setItem(0, new ItemStack(Items.IRON_ORE, 64));
            }
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        });
    }

    /**
     * 3) {@code compat_trash_cans} ({@code slug=trash-cans}, {@code modId=trashcans}):
     * in-box {@code trashcans:item_trash_can} receiving items from {@code input_port} runs through
     * {@link SamplingSession} without crashing and finishes with {@link RejectReason#NO_NET_OUTPUT} or
     * {@link SamplingStepResult.Converged}.
     */
    public static void trashCans(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        SamplingService sampling = requireSampling(helper);
        ServerLevel level = arena.level();

        Block itemTrashCan = requireBlock(helper, "trashcans", "item_trash_can");

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(4, 4, 4);
        BlockPos inHopperPos = arena.pos(4, 3, 4);
        BlockPos trashCanPos = arena.pos(4, 2, 4);
        BlockPos outputPortPos = arena.pos(5, 1, 5);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.DOWN);
        arena.placeHopper(inHopperPos, Direction.DOWN);
        arena.setBlock(trashCanPos, itemTrashCan);
        arena.placePort(outputPortPos, false, Direction.NORTH);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        Optional<RejectDiagnostic> valDiag = control.validateBox(level, controllerPos, inputPortPos, outputPortPos);
        helper.assertTrue(valDiag.isEmpty(), "FF_FAULT: Trash can box should pass validateBox, got: " + valDiag);
        Optional<RejectDiagnostic> auditDiag = control.auditBoundary(level, box);
        helper.assertTrue(auditDiag.isEmpty(), "FF_FAULT: Trash can box should pass auditBoundary, got: " + auditDiag);

        for (int i = 0; i < 4; i++) {
            arena.insertCapability(inputPortPos, Direction.UP, Items.COBBLESTONE, 64);
        }

        SealBox initialBox = box.withState(SealState.PREWARM);
        SealDataAccess.upsert(level, initialBox);
        SamplingSession session = sampling.createSession(initialBox);
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<SamplingStepResult> terminalRef = new AtomicReference<>();

        helper.onEachTick(() -> {
            arena.insertCapability(inputPortPos, Direction.UP, Items.COBBLESTONE, 64);
            if (!running.get()) {
                return;
            }
            SealBox currentBox = SealDataAccess.boxByController(level, controllerPos).orElse(initialBox);
            SamplingStepResult step = session.tick(level, currentBox);
            if (step instanceof SamplingStepResult.Prewarming(int permille)) {
                SealDataAccess.upsert(level, currentBox.withState(SealState.PREWARM).withSamplingProgress(permille));
            } else if (step instanceof SamplingStepResult.Sampling(int permille)) {
                SealDataAccess.upsert(level, currentBox.withState(SealState.SAMPLING).withSamplingProgress(permille));
            } else if (step.isTerminal()) {
                terminalRef.set(step);
                running.set(false);
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(terminalRef.get() != null,
                        "Trash can SamplingSession did not reach a terminal result yet"))
                .thenExecute(() -> {
                    SamplingStepResult terminal = terminalRef.get();
                    boolean acceptable = (terminal instanceof SamplingStepResult.Converged)
                            || (terminal instanceof SamplingStepResult.Rejected(var diag)
                                    && diag.reason() == RejectReason.NO_NET_OUTPUT);
                    helper.assertTrue(acceptable,
                            "FF_FAULT: Expected Converged or Rejected(NO_NET_OUTPUT) for in-box trash can, got: "
                                    + terminal);
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /**
     * 4) {@code compat_powah} ({@code slug=powah}, {@code modId=powah}):
     * <ul>
     *   <li>(a) External {@code powah:energy_cable_starter} adjacent to in-box {@code powah:energy_cell_starter}
     *       triggers {@link RejectReason#BOUNDARY_LEAK}.</li>
     *   <li>(b) In-box {@code powah:ender_cell_starter} triggers {@link RejectReason#BLACKLISTED_BLOCK}.</li>
     *   <li>(c) {@code powah:reactor_starter} registry/placement check + in-box {@code powah:furnator_starter} +
     *       {@code powah:energizing_orb} + {@code powah:energizing_rod_starter} energizing {@code iron_ingot} +
     *       {@code gold_ingot} into {@code powah:steel_energized}, verifying {@code freeze} halts BE state/energy
     *       for 40 gt and {@code unfreeze} resumes it.</li>
     * </ul>
     */
    public static void powah(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        Block energyCable = requireBlock(helper, "powah", "energy_cable_starter");
        Block energyCell = requireBlock(helper, "powah", "energy_cell_starter");
        Block enderCell = requireBlock(helper, "powah", "ender_cell_starter");
        Block reactorStarter = requireBlock(helper, "powah", "reactor_starter");
        Block furnatorStarter = requireBlock(helper, "powah", "furnator_starter");
        Block energizingOrb = requireBlock(helper, "powah", "energizing_orb");
        Block energizingRod = requireBlock(helper, "powah", "energizing_rod_starter");
        Item steelEnergized = CompatTestSupport.requireItem(helper, "powah", "steel_energized");

        // (a) External powah:energy_cable_starter -> BOUNDARY_LEAK
        BlockPos leakSurfacePos = arena.pos(3, 2, 4);
        BlockPos externalCablePos = arena.pos(2, 2, 4);
        CompatTestSupport.assertExternalLeak(
                helper,
                arena,
                control,
                leakSurfacePos,
                energyCell.defaultBlockState(),
                externalCablePos,
                energyCable.defaultBlockState(),
                "powah:energy_cable_starter");

        // (b) powah:ender_cell_starter -> BLACKLISTED_BLOCK
        CompatTestSupport.assertBlacklistedViaCreate(
                helper, arena, control, enderCell, "powah:ender_cell_starter");

        // (c) powah:reactor_starter registry/placement check
        BlockPos reactorCheckPos = arena.pos(4, 2, 4);
        arena.setBlock(reactorCheckPos, reactorStarter);
        helper.assertTrue(level.getBlockState(reactorCheckPos).is(reactorStarter),
                "FF_FAULT: Expected powah:reactor_starter at " + reactorCheckPos);
        arena.setBlock(reactorCheckPos, Blocks.AIR);

        // In-box energizing loop: furnator_starter -> energy_cable_starter -> energizing_rod_starter -> energizing_orb
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(8, 5, 2);
        BlockPos outputPortPos = arena.pos(8, 1, 8);
        SealBox box = CompatTestSupport.buildFrame(arena, controllerPos, inputPortPos, outputPortPos);

        BlockPos furnatorPos = arena.pos(4, 2, 4);
        BlockPos cablePos = arena.pos(5, 2, 4);
        BlockPos rodPos = arena.pos(6, 2, 4);
        BlockPos orbPos = arena.pos(6, 2, 6);

        arena.setBlock(furnatorPos, furnatorStarter);
        arena.setBlock(cablePos, energyCable);
        // Place energizing_orb BEFORE energizing_rod_starter so onPlace auto-links orbPos; face rod WEST toward cablePos
        arena.setBlock(orbPos, energizingOrb);
        arena.setBlock(rodPos, CompatTestSupport.withFacing(energizingRod, Direction.WEST));

        CompatTestSupport.assertValidAndClean(helper, control, level, controllerPos, box, "powah in-box loop");

        int coalInserted = CompatTestSupport.insertItemCap(level, furnatorPos, Direction.UP, Items.COAL, 16);
        helper.assertTrue(coalInserted > 0, "FF_FAULT: Expected powah:furnator_starter to accept coal");
        int ironInserted = CompatTestSupport.insertItemCap(level, orbPos, Direction.UP, Items.IRON_INGOT, 1);
        int goldInserted = CompatTestSupport.insertItemCap(level, orbPos, Direction.UP, Items.GOLD_INGOT, 1);
        helper.assertTrue(ironInserted == 1 && goldInserted == 1,
                "FF_FAULT: Expected powah:energizing_orb to accept 1 iron_ingot + 1 gold_ingot");

        AtomicReference<CompoundTag> frozenFurnatorSnap = new AtomicReference<>();
        AtomicReference<CompoundTag> frozenRodSnap = new AtomicReference<>();
        AtomicReference<CompoundTag> frozenOrbSnap = new AtomicReference<>();
        AtomicReference<Long> frozenFurnatorEnergy = new AtomicReference<>(0L);

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    long furnatorEnergy = CompatTestSupport.getEnergyAmount(level, furnatorPos, Direction.UP);
                    long rodEnergy = CompatTestSupport.getEnergyAmount(level, rodPos, Direction.WEST);
                    helper.assertTrue(furnatorEnergy > 0L || rodEnergy > 0L,
                            "FF_FAULT: Expected Powah furnator/rod to generate/transfer FE before freeze");
                    helper.assertTrue(
                            CompatTestSupport.countItemCap(level, orbPos, Direction.UP, steelEnergized) == 0L,
                            "Powah energizing completed too early before freeze check");

                    control.isolate(level, box);
                    control.freeze(level, box);
                    helper.assertTrue(FFServices.query().isFrozen(level, furnatorPos),
                            "FF_FAULT: Powah furnator must report isFrozen=true");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, furnatorPos),
                            "FF_FAULT: Powah furnator ticker must be replaced when frozen");

                    frozenFurnatorSnap.set(CompatTestSupport.snapshotBe(helper, level, furnatorPos, "furnator"));
                    frozenRodSnap.set(CompatTestSupport.snapshotBe(helper, level, rodPos, "energizing_rod"));
                    frozenOrbSnap.set(CompatTestSupport.snapshotBe(helper, level, orbPos, "energizing_orb"));
                    frozenFurnatorEnergy.set(CompatTestSupport.getEnergyAmount(level, furnatorPos, Direction.UP));
                })
                .thenExecuteAfter(40, () -> {
                    CompoundTag furnatorAfter = CompatTestSupport.snapshotBe(helper, level, furnatorPos, "furnator");
                    CompoundTag rodAfter = CompatTestSupport.snapshotBe(helper, level, rodPos, "energizing_rod");
                    CompoundTag orbAfter = CompatTestSupport.snapshotBe(helper, level, orbPos, "energizing_orb");
                    long energyAfter = CompatTestSupport.getEnergyAmount(level, furnatorPos, Direction.UP);

                    helper.assertTrue(furnatorAfter.equals(frozenFurnatorSnap.get()),
                            "FF_FAULT: Powah furnator NBT mutated while frozen");
                    helper.assertTrue(rodAfter.equals(frozenRodSnap.get()),
                            "FF_FAULT: Powah energizing_rod NBT mutated while frozen");
                    helper.assertTrue(orbAfter.equals(frozenOrbSnap.get()),
                            "FF_FAULT: Powah energizing_orb NBT mutated while frozen");
                    helper.assertTrue(energyAfter == frozenFurnatorEnergy.get(),
                            "FF_FAULT: Powah furnator energy changed while frozen");

                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenWaitUntil(() -> {
                    long produced = CompatTestSupport.countItemCap(level, orbPos, Direction.UP, steelEnergized);
                    helper.assertTrue(produced >= 2L,
                            "FF_FAULT: Powah energizing_orb did not produce steel_energized after unfreeze (count="
                                    + produced + ")");
                })
                .thenExecute(() -> SealDataAccess.remove(level, controllerPos))
                .thenSucceed();
    }

    /**
     * 5) {@code compat_cc_tweaked} ({@code slug=cc-tweaked}, {@code modId=computercraft}):
     * in-box {@code computercraft:computer_normal} is rejected by {@link SealControl#validateBox} with
     * {@link RejectReason#BLACKLISTED_BLOCK}.
     */
    public static void ccTweaked(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        Block computerNormal = requireBlock(helper, "computercraft", "computer_normal");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 4, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos computerPos = arena.pos(4, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(computerPos, computerNormal);

        Optional<RejectDiagnostic> diag = control.validateBox(level, controllerPos, inputPortPos, outputPortPos);
        helper.assertTrue(diag.isPresent(),
                "FF_FAULT: Box containing computercraft:computer_normal must be rejected by validateBox");
        helper.assertTrue(diag.get().reason() == RejectReason.BLACKLISTED_BLOCK,
                "FF_FAULT: Expected BLACKLISTED_BLOCK for computercraft:computer_normal, got: " + diag.get().reason());
        helper.assertTrue(diag.get().positions().contains(computerPos),
                "FF_FAULT: Expected BLACKLISTED_BLOCK positions " + diag.get().positions()
                        + " to contain " + computerPos);

        helper.succeed();
    }

    /**
     * 6) {@code compat_chunk_loaders} ({@code slug=chunk-loaders}, {@code modId=chunkloaders}):
     * in-box {@code chunkloaders:basic_chunk_loader} is rejected by {@link SealControl#validateBox} with
     * {@link RejectReason#BLACKLISTED_BLOCK}.
     */
    public static void chunkLoaders(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        Block basicChunkLoader = requireBlock(helper, "chunkloaders", "basic_chunk_loader");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 4, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos loaderPos = arena.pos(4, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(loaderPos, basicChunkLoader);

        Optional<RejectDiagnostic> diag = control.validateBox(level, controllerPos, inputPortPos, outputPortPos);
        helper.assertTrue(diag.isPresent(),
                "FF_FAULT: Box containing chunkloaders:basic_chunk_loader must be rejected by validateBox");
        helper.assertTrue(diag.get().reason() == RejectReason.BLACKLISTED_BLOCK,
                "FF_FAULT: Expected BLACKLISTED_BLOCK for chunkloaders:basic_chunk_loader, got: "
                        + diag.get().reason());
        helper.assertTrue(diag.get().positions().contains(loaderPos),
                "FF_FAULT: Expected BLACKLISTED_BLOCK positions " + diag.get().positions()
                        + " to contain " + loaderPos);

        helper.succeed();
    }

    /**
     * 7) {@code compat_additional_enchanted_miner} ({@code slug=additional-enchanted-miner},
     * {@code modId=quarryplus}):
     * in-box {@code quarryplus:quarry} is rejected by {@link SealControl#validateBox} with
     * {@link RejectReason#BLACKLISTED_BLOCK}.
     */
    public static void additionalEnchantedMiner(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        Block quarryBlock = requireBlock(helper, "quarryplus", "quarry");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 4, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos quarryPos = arena.pos(4, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(quarryPos, quarryBlock);

        Optional<RejectDiagnostic> diag = control.validateBox(level, controllerPos, inputPortPos, outputPortPos);
        helper.assertTrue(diag.isPresent(),
                "FF_FAULT: Box containing quarryplus:quarry must be rejected by validateBox");
        helper.assertTrue(diag.get().reason() == RejectReason.BLACKLISTED_BLOCK,
                "FF_FAULT: Expected BLACKLISTED_BLOCK for quarryplus:quarry, got: " + diag.get().reason());
        helper.assertTrue(diag.get().positions().contains(quarryPos),
                "FF_FAULT: Expected BLACKLISTED_BLOCK positions " + diag.get().positions()
                        + " to contain " + quarryPos);

        helper.succeed();
    }

    /**
     * 8) {@code compat_alternate_current} ({@code slug=alternate-current}, {@code modId=alternate_current}):
     * verifies coexistence with Alternate Current's {@code WireHandler} redstone wire network and verifies that
     * in-box redstone scheduled ticks + furnace BlockEntity freeze cleanly for 40 gt and resume within 20 gt after
     * unfreezing.
     */
    public static void alternateCurrent(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        helper.assertTrue(ModList.get().isLoaded("alternate_current"),
                "Expected alternate_current mod to be loaded");

        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        Block redstoneWire = requireBlock(helper, "minecraft", "redstone_wire");
        Block repeaterBlock = requireBlock(helper, "minecraft", "repeater");
        Block redstoneBlock = requireBlock(helper, "minecraft", "redstone_block");
        Block furnaceBlock = requireBlock(helper, "minecraft", "furnace");
        Block stoneBlock = requireBlock(helper, "minecraft", "stone");

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 4, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);

        // Stone support floor inside box for redstone wire + repeater
        arena.setBlock(arena.pos(3, 1, 4), stoneBlock);
        arena.setBlock(arena.pos(4, 1, 4), stoneBlock);
        arena.setBlock(arena.pos(5, 1, 4), stoneBlock);
        arena.setBlock(arena.pos(6, 1, 4), stoneBlock);

        BlockPos wirePos1 = arena.pos(3, 2, 4);
        BlockPos wirePos2 = arena.pos(4, 2, 4);
        BlockPos repeaterPos = arena.pos(5, 2, 4);
        BlockPos repeaterInputPos = arena.pos(6, 2, 4);
        BlockPos tempPowerPos = arena.pos(3, 2, 3);
        BlockPos furnacePos = arena.pos(4, 2, 5);

        arena.setBlock(wirePos1, redstoneWire);
        arena.setBlock(wirePos2, redstoneWire);

        // Verify Alternate Current's WireHandler updates wire power on neighbor signal changes without error
        arena.setBlock(tempPowerPos, redstoneBlock);
        int powered1 = level.getBlockState(wirePos1).getValue(BlockStateProperties.POWER);
        int powered2 = level.getBlockState(wirePos2).getValue(BlockStateProperties.POWER);
        helper.assertTrue(powered1 == 15 && powered2 == 14,
                "FF_FAULT: Expected Alternate Current wire power (15, 14), got (" + powered1 + ", " + powered2 + ")");

        arena.setBlock(tempPowerPos, Blocks.AIR);
        int unpowered1 = level.getBlockState(wirePos1).getValue(BlockStateProperties.POWER);
        int unpowered2 = level.getBlockState(wirePos2).getValue(BlockStateProperties.POWER);
        helper.assertTrue(unpowered1 == 0 && unpowered2 == 0,
                "FF_FAULT: Expected wire power to return to 0 after removing power source, got ("
                        + unpowered1 + ", " + unpowered2 + ")");

        // Place repeater at (5,2,4) with FACING=EAST (input at EAST=(6,2,4), output at WEST=(4,2,4)=wirePos2)
        BlockState repeaterState = repeaterBlock.defaultBlockState()
                .setValue(DiodeBlock.FACING, Direction.EAST)
                .setValue(RepeaterBlock.DELAY, 4)
                .setValue(RepeaterBlock.POWERED, false);
        arena.setBlock(repeaterPos, repeaterState);

        arena.setBlock(furnacePos, furnaceBlock);
        FurnaceBlockEntity furnaceInit = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(furnaceInit != null, "FF_FAULT: Missing FurnaceBlockEntity in compat_alternate_current");
        furnaceInit.setItem(0, new ItemStack(Items.RAW_IRON, 16));
        furnaceInit.setItem(1, new ItemStack(Items.COAL, 16));

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        AtomicReference<CompoundTag> frozenFurnaceSnap = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "FF_FAULT: Missing furnace before freeze");
                    CompoundTag snap = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(snap.getIntOr("lit_time_remaining", 0) > 0
                                    && snap.getIntOr("cooking_time_spent", 0) > 0,
                            "FF_FAULT: Furnace failed to start cooking before freeze: " + snap);

                    // Place redstone_block at repeaterInputPos -> schedules 8-gt repeater tick, then immediately freeze
                    arena.setBlock(repeaterInputPos, redstoneBlock);
                    helper.assertTrue(level.getBlockTicks().hasScheduledTick(repeaterPos, repeaterBlock),
                            "FF_FAULT: Placing redstone_block at repeater input must schedule a repeater block tick");

                    control.isolate(level, box);
                    control.freeze(level, box);
                    frozenFurnaceSnap.set(furnace.saveWithoutMetadata(level.registryAccess()));
                })
                .thenExecuteAfter(40, () -> {
                    boolean repeaterPowered = level.getBlockState(repeaterPos).getValue(RepeaterBlock.POWERED);
                    int wirePowerWhileFrozen = level.getBlockState(wirePos2).getValue(BlockStateProperties.POWER);
                    helper.assertFalse(repeaterPowered,
                            "FF_FAULT: Repeater scheduled tick fired while box was frozen");
                    helper.assertTrue(wirePowerWhileFrozen == 0,
                            "FF_FAULT: Redstone wire power changed while box was frozen: " + wirePowerWhileFrozen);

                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "FF_FAULT: Missing furnace after 40 frozen ticks");
                    CompoundTag after40 = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(after40.equals(frozenFurnaceSnap.get()),
                            "FF_FAULT: Furnace NBT mutated while frozen: before="
                                    + frozenFurnaceSnap.get() + " after=" + after40);

                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    boolean repeaterPoweredAfter = level.getBlockState(repeaterPos).getValue(RepeaterBlock.POWERED);
                    int wire2After = level.getBlockState(wirePos2).getValue(BlockStateProperties.POWER);
                    int wire1After = level.getBlockState(wirePos1).getValue(BlockStateProperties.POWER);
                    helper.assertTrue(repeaterPoweredAfter,
                            "FF_FAULT: Preserved repeater tick did not fire within 20 ticks after unfreeze");
                    helper.assertTrue(wire2After == 15 && wire1After == 14,
                            "FF_FAULT: Alternate Current wire did not receive power after repeater unfreeze, got ("
                                    + wire2After + ", " + wire1After + ")");

                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "FF_FAULT: Missing furnace after unfreeze");
                    CompoundTag resumedSnap = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertFalse(resumedSnap.equals(frozenFurnaceSnap.get()),
                            "FF_FAULT: Furnace did not resume cooking within 20 ticks after unfreeze");

                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    private static Block requireBlock(GameTestHelper helper, String namespace, String path) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        Optional<Block> opt = BuiltInRegistries.BLOCK.getOptional(id);
        if (opt.isEmpty()) {
            helper.fail("Missing expected registered block: " + id);
            throw new IllegalStateException("Unreachable");
        }
        return opt.get();
    }

    private static SealControl requireControl(GameTestHelper helper) {
        Optional<SealControl> control = FFServices.control();
        if (control.isEmpty()) {
            helper.fail("FF_FAULT: SealControl not registered");
            throw new IllegalStateException("Unreachable");
        }
        return control.get();
    }

    private static SamplingService requireSampling(GameTestHelper helper) {
        Optional<SamplingService> sampling = FFServices.sampling();
        if (sampling.isEmpty()) {
            helper.fail("FF_FAULT: SamplingService not registered");
            throw new IllegalStateException("Unreachable");
        }
        return sampling.get();
    }

    private static PortLedgerAccess requirePort(GameTestHelper helper, ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof PortLedgerAccess port) {
            return port;
        }
        helper.fail("FF_FAULT: Expected PortLedgerAccess at " + pos);
        throw new IllegalStateException("Unreachable");
    }

    private static void configurePipezExtracting(
            GameTestHelper helper,
            ServerLevel level,
            Block pipeBlock,
            BlockPos pipePos,
            Direction extractSide) {
        try {
            Method setExtracting = pipeBlock.getClass().getMethod(
                    "setExtracting", Level.class, BlockPos.class, Direction.class, boolean.class);
            setExtracting.invoke(pipeBlock, level, pipePos, extractSide, true);
            Class<?> pipeTeClass = Class.forName(
                    "de.maxhenkel.pipez.blocks.tileentity.PipeTileEntity",
                    true,
                    pipeBlock.getClass().getClassLoader());
            Method markPipesDirty = pipeTeClass.getMethod("markPipesDirty", Level.class, BlockPos.class);
            markPipesDirty.invoke(null, level, pipePos);
        } catch (ReflectiveOperationException e) {
            helper.fail("Failed to configure pipez:item_pipe extracting side at " + pipePos + ": " + e);
        }
    }

    private static void runBlastLineSamplingToConvergence(
            GameTestHelper helper,
            SingleChunkArena arena,
            SamplingService sampling,
            ServerLevel level,
            SingleChunkArena.BlastLine line,
            Runnable perTickFeed) {
        SealBox initialBox = line.box().withState(SealState.PREWARM);
        SealDataAccess.upsert(level, initialBox);

        AtomicBoolean running = new AtomicBoolean(false);
        AtomicReference<SamplingSession> sessionRef = new AtomicReference<>();
        AtomicReference<SamplingStepResult> terminalRef = new AtomicReference<>();

        helper.onEachTick(() -> {
            perTickFeed.run();
            arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 64);

            if (!running.get()) {
                return;
            }
            SamplingSession session = sessionRef.get();
            if (session == null) {
                return;
            }
            SealBox currentBox = SealDataAccess.boxByController(level, line.controllerPos()).orElse(initialBox);
            SamplingStepResult step = session.tick(level, currentBox);
            if (step instanceof SamplingStepResult.Prewarming(int permille)) {
                SealDataAccess.upsert(level, currentBox.withState(SealState.PREWARM).withSamplingProgress(permille));
            } else if (step instanceof SamplingStepResult.Sampling(int permille)) {
                SealDataAccess.upsert(level, currentBox.withState(SealState.SAMPLING).withSamplingProgress(permille));
            } else if (step.isTerminal()) {
                terminalRef.set(step);
                running.set(false);
            }
        });

        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    PortLedgerAccess inPort = requirePort(helper, level, line.inputPortPos());
                    PortLedgerAccess outPort = requirePort(helper, level, line.outputPortPos());
                    inPort.resetLedger();
                    outPort.resetLedger();
                    SealBox startBox = line.box().withState(SealState.PREWARM);
                    SealDataAccess.upsert(level, startBox);
                    sessionRef.set(sampling.createSession(startBox));
                    running.set(true);
                })
                .thenWaitUntil(() -> helper.assertTrue(terminalRef.get() != null,
                        "SamplingSession did not reach a terminal result yet"))
                .thenExecute(() -> {
                    SamplingStepResult terminal = terminalRef.get();
                    if (terminal instanceof SamplingStepResult.Rejected(var diag)) {
                        helper.fail("FF_FAULT: Expected Converged recipe, but SamplingSession rejected with " + diag);
                    }
                    if (!(terminal instanceof SamplingStepResult.Converged(Recipe recipe))) {
                        helper.fail("FF_FAULT: Unexpected SamplingStepResult: " + terminal);
                        return;
                    }

                    ItemResource ironOre = ItemResource.of(Items.IRON_ORE);
                    ItemResource ironIngot = ItemResource.of(Items.IRON_INGOT);
                    long oreIn = recipe.inputs().getOrDefault(ironOre, 0L);
                    long ingotOut = recipe.outputs().getOrDefault(ironIngot, 0L);

                    helper.assertTrue(oreIn > 0L,
                            "FF_FAULT: Converged recipe inputs must contain iron_ore, got: " + recipe.inputs());
                    helper.assertTrue(ingotOut > 0L,
                            "FF_FAULT: Converged recipe outputs must contain iron_ingot, got: " + recipe.outputs());

                    double outPer100Ticks = ingotOut * 100.0 / recipe.ticks();
                    double inPer100Ticks = oreIn * 100.0 / recipe.ticks();
                    double tol = FFConfig.tolerance();
                    helper.assertTrue(Math.abs(outPer100Ticks - 1.0) <= tol + 1e-6,
                            "FF_FAULT: Expected ~1.0 iron_ingot / 100gt within tolerance " + tol
                                    + ", got " + outPer100Ticks + " (recipe=" + recipe + ")");
                    helper.assertTrue(Math.abs(inPer100Ticks - 1.0) <= tol + 1e-6,
                            "FF_FAULT: Expected ~1.0 iron_ore / 100gt within tolerance " + tol
                                    + ", got " + inPer100Ticks + " (recipe=" + recipe + ")");

                    SealDataAccess.remove(level, line.controllerPos());
                })
                .thenSucceed();
    }
}
