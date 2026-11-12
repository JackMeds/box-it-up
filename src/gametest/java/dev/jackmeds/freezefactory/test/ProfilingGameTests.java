package dev.jackmeds.freezefactory.test;

import dev.jackmeds.freezefactory.api.BlackBoxExecutor;
import dev.jackmeds.freezefactory.api.ConservationResult;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SamplingSession;
import dev.jackmeds.freezefactory.api.SamplingStepResult;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Track B profiling &amp; black-box executor acceptance tests ({@code profiling_*}, 4 tests — PLAN §2.5, §5.3).
 * Independent of Track A ({@code SealControl}) and S2 controller state machine.
 */
public final class ProfilingGameTests {
    private ProfilingGameTests() {
    }

    private static SamplingService requireSampling(GameTestHelper helper) {
        Optional<SamplingService> sampling = FFServices.sampling();
        if (sampling.isEmpty()) {
            helper.fail("SamplingService not registered");
            throw new IllegalStateException("Unreachable");
        }
        return sampling.get();
    }

    private static BlackBoxExecutor.Factory requireExecutorFactory(GameTestHelper helper) {
        Optional<BlackBoxExecutor.Factory> factory = FFServices.executorFactory();
        if (factory.isEmpty()) {
            helper.fail("BlackBoxExecutor.Factory not registered");
            throw new IllegalStateException("Unreachable");
        }
        return factory.get();
    }

    private static PortLedgerAccess requirePort(GameTestHelper helper, ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof PortLedgerAccess port) {
            return port;
        }
        helper.fail("Expected PortLedgerAccess at " + pos);
        throw new IllegalStateException("Unreachable");
    }

    /** 8) {@code profiling_recipe_positive}: blast furnace line converges to ~1 iron_ingot / 100 gt within tolerance. */
    public static void recipePositive(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SamplingService sampling = requireSampling(helper);
        ServerLevel level = arena.level();

        SingleChunkArena.BlastLine line = arena.buildBlastFurnaceLine();
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
        helper.assertTrue(furnace != null, "Missing BlastFurnaceBlockEntity");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 32));
        furnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));

        // Pre-fill input_port buffer so it is never empty (0 starved ticks)
        for (int i = 0; i < 9; i++) {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        }

        SealBox initialBox = line.box().withState(SealState.PREWARM);
        SealDataAccess.upsert(level, initialBox);

        AtomicBoolean running = new AtomicBoolean(false);
        AtomicReference<SamplingSession> sessionRef = new AtomicReference<>();
        AtomicReference<SamplingStepResult> terminalRef = new AtomicReference<>();

        helper.onEachTick(() -> {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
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
                        helper.fail("Expected Converged recipe, but SamplingSession rejected with " + diag);
                    }
                    if (!(terminal instanceof SamplingStepResult.Converged(Recipe recipe))) {
                        helper.fail("Unexpected SamplingStepResult: " + terminal);
                        return;
                    }

                    ItemResource ironOre = ItemResource.of(Items.IRON_ORE);
                    ItemResource ironIngot = ItemResource.of(Items.IRON_INGOT);
                    long oreIn = recipe.inputs().getOrDefault(ironOre, 0L);
                    long ingotOut = recipe.outputs().getOrDefault(ironIngot, 0L);

                    helper.assertTrue(oreIn > 0L, "Converged recipe inputs must contain iron_ore, got: " + recipe.inputs());
                    helper.assertTrue(ingotOut > 0L, "Converged recipe outputs must contain iron_ingot, got: " + recipe.outputs());

                    double outPer100Ticks = ingotOut * 100.0 / recipe.ticks();
                    double inPer100Ticks = oreIn * 100.0 / recipe.ticks();
                    double tol = FFConfig.tolerance();
                    helper.assertTrue(Math.abs(outPer100Ticks - 1.0) <= tol + 1e-6,
                            "Expected ~1.0 iron_ingot / 100gt within tolerance " + tol + ", got " + outPer100Ticks + " (recipe=" + recipe + ")");
                    helper.assertTrue(Math.abs(inPer100Ticks - 1.0) <= tol + 1e-6,
                            "Expected ~1.0 iron_ore / 100gt within tolerance " + tol + ", got " + inPer100Ticks + " (recipe=" + recipe + ")");

                    SealDataAccess.remove(level, line.controllerPos());
                })
                .thenSucceed();
    }

    /** 9) {@code profiling_recipe_negative_prestuffed}: pre-stuffed 32 iron_ingot with no ore fed -> NO_NET_OUTPUT. */
    public static void recipeNegativePrestuffed(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SamplingService sampling = requireSampling(helper);
        ServerLevel level = arena.level();

        SingleChunkArena.BlastLine line = arena.buildBlastFurnaceLine();
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
        HopperBlockEntity inHopper = (HopperBlockEntity) level.getBlockEntity(line.inHopperPos());
        helper.assertTrue(furnace != null && inHopper != null, "Missing BlastFurnace or input hopper");

        // Pre-stuff 32 iron ingots in output slot; fill input side with non-smeltable cobblestone so input_port is not starved
        furnace.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 32));
        for (int slot = 0; slot < inHopper.getContainerSize(); slot++) {
            inHopper.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        for (int i = 0; i < 4; i++) {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.COBBLESTONE, 64);
        }

        // First verify conservation math directly on pre-stuffed drain: Out = 20, In = 0, S0 = 32, S1 = 12 => P = 0 -> NO_NET_OUTPUT
        ItemResource ironIngot = ItemResource.of(Items.IRON_INGOT);
        ConservationResult directCheck = sampling.computeConservation(
                Map.of(),
                Map.of(ironIngot, 20L),
                Map.of(ironIngot, 32L),
                Map.of(ironIngot, 12L),
                FFConfig.windowTicks());
        helper.assertTrue(!directCheck.isOk() && directCheck.rejectReason().orElse(null) == RejectReason.NO_NET_OUTPUT,
                "computeConservation must reject pre-stuffed zero-net transfer with NO_NET_OUTPUT, got: " + directCheck);

        // Now run the live SamplingSession while hoppers drain the 32 pre-stuffed iron ingots into output_port
        SealBox initialBox = line.box().withState(SealState.PREWARM);
        SealDataAccess.upsert(level, initialBox);
        SamplingSession session = sampling.createSession(initialBox);
        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<SamplingStepResult> terminalRef = new AtomicReference<>();

        helper.onEachTick(() -> {
            arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 64);
            if (!running.get()) {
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
                .thenWaitUntil(() -> helper.assertTrue(terminalRef.get() != null,
                        "Pre-stuffed SamplingSession did not terminate yet"))
                .thenExecute(() -> {
                    SamplingStepResult terminal = terminalRef.get();
                    if (!(terminal instanceof SamplingStepResult.Rejected(var diag))) {
                        helper.fail("Pre-stuffed line must be Rejected, but got: " + terminal);
                        return;
                    }
                    helper.assertTrue(diag.reason() == RejectReason.NO_NET_OUTPUT,
                            "Expected RejectReason.NO_NET_OUTPUT for pre-stuffed furnace, got: " + diag);
                    SealDataAccess.remove(level, line.controllerPos());
                })
                .thenSucceed();
    }

    /** 10) {@code profiling_executor_atomic}: insufficient input, blocked output rollback, and exact 3-cycle transfer. */
    public static void executorAtomic(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        BlackBoxExecutor.Factory factory = requireExecutorFactory(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(5, 3, 2);
        BlockPos outputPortPos = arena.pos(5, 1, 5);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);

        ItemResource ironOre = ItemResource.of(Items.IRON_ORE);
        ItemResource ironIngot = ItemResource.of(Items.IRON_INGOT);
        ItemResource cobble = ItemResource.of(Items.COBBLESTONE);

        // Recipe: every 20 ticks (pollTicks=20), consumes 2 iron_ore -> produces 2 iron_ingot
        Recipe recipe = new Recipe(Map.of(ironOre, 2L), Map.of(ironIngot, 2L), 20L);
        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos)
                .withState(SealState.SEALED)
                .withRecipe(recipe);
        SealDataAccess.upsert(level, box);

        PortLedgerAccess inPort = requirePort(helper, level, inputPortPos);
        PortLedgerAccess outPort = requirePort(helper, level, outputPortPos);
        ResourceHandler<ItemResource> inBuf = inPort.getBufferHandler();
        ResourceHandler<ItemResource> outBuf = outPort.getBufferHandler();

        BlackBoxExecutor executor = factory.create(recipe);

        // ① Only 1 iron_ore in input_port (< 2 required): tickPoll returns false, buffers untouched
        try (Transaction tx = Transaction.openRoot()) {
            inBuf.insert(ironOre, 1, tx);
            tx.commit();
        }
        boolean pollInit = executor.tickPoll(level, box, 1000L);
        boolean pollInsufficient = executor.tickPoll(level, box, 1020L);
        helper.assertFalse(pollInit, "tickPoll with 1 iron_ore at t=1000 must return false");
        helper.assertFalse(pollInsufficient, "tickPoll with 1 iron_ore at t=1020 must return false");
        helper.assertTrue(SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE) == 1L,
                "Insufficient input must leave 1 iron_ore untouched in input_port");
        helper.assertTrue(SingleChunkArena.countHandlerItem(outBuf, Items.IRON_INGOT) == 0L,
                "Insufficient input must produce 0 iron_ingot in output_port");

        // ② Fill input_port to 64 iron_ore, jam all 9 slots of output_port with 64 cobblestone: rollback, 64 iron_ore intact
        try (Transaction tx = Transaction.openRoot()) {
            inBuf.insert(ironOre, 63, tx);
            for (int slot = 0; slot < outBuf.size(); slot++) {
                outBuf.insert(slot, cobble, 64, tx);
            }
            tx.commit();
        }
        helper.assertTrue(SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE) == 64L, "Setup: expected 64 iron_ore");

        boolean pollBlocked = executor.tickPoll(level, box, 1040L);
        helper.assertFalse(pollBlocked, "tickPoll with full output_port must return false (transactional rollback)");
        long oreAfterBlocked = SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE);
        helper.assertTrue(oreAfterBlocked == 64L,
                "Blocked output must roll back input extraction completely: expected 64 iron_ore, got " + oreAfterBlocked);
        helper.assertTrue(SingleChunkArena.countHandlerItem(outBuf, Items.IRON_INGOT) == 0L,
                "Blocked output must contain 0 iron_ingot");

        // ③ Clear cobblestone from output_port, advance 3 poll cycles (+20 gt each): deducts 6 iron_ore, produces 6 iron_ingot
        try (Transaction tx = Transaction.openRoot()) {
            for (int slot = 0; slot < outBuf.size(); slot++) {
                outBuf.extract(slot, cobble, 64, tx);
            }
            tx.commit();
        }

        boolean c1 = executor.tickPoll(level, box, 1060L);
        boolean c2 = executor.tickPoll(level, box, 1080L);
        boolean c3 = executor.tickPoll(level, box, 1100L);
        helper.assertTrue(c1 && c2 && c3,
                "Expected all 3 unblocked poll cycles to commit true, got: " + c1 + ", " + c2 + ", " + c3);

        long finalOre = SingleChunkArena.countHandlerItem(inBuf, Items.IRON_ORE);
        long finalIngots = SingleChunkArena.countHandlerItem(outBuf, Items.IRON_INGOT);
        helper.assertTrue(finalOre == 58L,
                "Expected exactly 6 iron_ore deducted (64 -> 58), got: " + finalOre);
        helper.assertTrue(finalIngots == 6L,
                "Expected exactly 6 iron_ingot produced, got: " + finalIngots);

        SealDataAccess.remove(level, controllerPos);
        helper.succeed();
    }

    /** 11) {@code profiling_ledger_counts}: k=7 iron_ore pushed via input_port & m=5 iron_ingot inserted via output_port inner face. */
    public static void ledgerCounts(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(2, 2, 3);
        BlockPos inBoxChestPos = arena.pos(3, 2, 3);
        BlockPos outputPortPos = arena.pos(5, 1, 5);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        // input_port FACING = EAST (points into inBoxChest at (3,2,3)); WEST is outer face
        arena.placePort(inputPortPos, true, Direction.EAST);
        arena.setBlock(inBoxChestPos, Blocks.CHEST);
        // output_port FACING = WEST (points into box at (4,1,5)); EAST is outer face
        arena.placePort(outputPortPos, false, Direction.WEST);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos).withState(SealState.PREWARM);
        SealDataAccess.upsert(level, box);

        int insertedIn = arena.insertCapability(inputPortPos, Direction.WEST, Items.IRON_ORE, 7);
        helper.assertTrue(insertedIn == 7, "Expected to insert 7 iron_ore into input_port outer face, got " + insertedIn);

        int insertedOut = arena.insertCapability(outputPortPos, Direction.WEST, Items.IRON_INGOT, 5);
        helper.assertTrue(insertedOut == 5, "Expected to insert 5 iron_ingot into output_port inner face, got " + insertedOut);

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    PortLedgerAccess inLedger = requirePort(helper, level, inputPortPos);
                    PortLedgerAccess outLedger = requirePort(helper, level, outputPortPos);
                    ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(inBoxChestPos);
                    helper.assertTrue(chest != null, "Missing in-box ChestBlockEntity");

                    long recordedIn = inLedger.getLedgerCounts().getOrDefault(ItemResource.of(Items.IRON_ORE), 0L);
                    long recordedOut = outLedger.getLedgerCounts().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L);
                    int inChest = SingleChunkArena.countItem(chest, Items.IRON_ORE);

                    helper.assertTrue(inChest == 7,
                            "Expected 7 iron_ore pushed into in-box chest, got " + inChest);
                    helper.assertTrue(recordedIn == 7L,
                            "Expected input_port ledger count for iron_ore == 7, got " + recordedIn);
                    helper.assertTrue(recordedOut == 5L,
                            "Expected output_port ledger count for iron_ingot == 5, got " + recordedOut);

                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }
}
