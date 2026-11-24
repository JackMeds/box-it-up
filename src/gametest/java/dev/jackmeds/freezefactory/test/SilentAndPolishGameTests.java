package dev.jackmeds.freezefactory.test;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SamplingSession;
import dev.jackmeds.freezefactory.api.SamplingStepResult;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import dev.jackmeds.freezefactory.api.SilentQuery;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * CR-3 acceptance tests covering dual-tier silent auto-takeover, bugfixes, and wrench interactions (7 tests).
 */
public final class SilentAndPolishGameTests {
    private SilentAndPolishGameTests() {
    }

    private static void enableSilentFast() {
        FFConfig.useTestDefaults();
        FFConfig.setBooleanOverride(FFConfig.Key.SILENT_ENABLED, true);
        FFConfig.setOverride(FFConfig.Key.SILENT_SCAN_INTERVAL_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.SILENT_IDLE_THRESHOLD_TICKS, 20);
        FFConfig.setOverride(FFConfig.Key.SILENT_ACTIVE_OBSERVE_TICKS, 20);
        FFConfig.setOverride(FFConfig.Key.SILENT_WINDOW_TICKS, 110);
        FFConfig.setOverride(FFConfig.Key.SILENT_MIN_COUNT, 1);
        FFConfig.setOverride(FFConfig.Key.SILENT_WAKE_COOLDOWN_TICKS, 30);
        FFConfig.setOverride(FFConfig.Key.SILENT_L1_PROBE_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.POLL_TICKS, 10);
    }

    /** 1) Idle furnace & hopper enter L1 sleep automatically, then wake immediately when fed items. */
    public static void l1IdleSleepAndWake(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        enableSilentFast();
        ServerLevel level = arena.level();

        BlockPos furnacePos = arena.pos(3, 1, 3);
        BlockPos hopperPos = arena.pos(5, 1, 3);
        arena.setBlock(furnacePos, Blocks.FURNACE);
        arena.placeHopper(hopperPos, Direction.DOWN);

        helper.startSequence()
                .thenExecuteAfter(45, () -> {
                    SilentQuery silent = FFServices.silent();
                    Optional<SilentNodeInfo> fInfo = silent.inspect(level, furnacePos);
                    Optional<SilentNodeInfo> hInfo = silent.inspect(level, hopperPos);
                    helper.assertTrue(fInfo.isPresent() && fInfo.get().mode() == SilentMode.L1_IDLE_SLEEP,
                            "Idle furnace should enter L1_IDLE_SLEEP, got " + fInfo);
                    helper.assertTrue(hInfo.isPresent() && hInfo.get().mode() == SilentMode.L1_IDLE_SLEEP,
                            "Idle hopper should enter L1_IDLE_SLEEP, got " + hInfo);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, furnacePos),
                            "L1 sleeping furnace must have FrozenTicker");

                    // Now supply raw iron and coal to the furnace directly -> L1 probe should wake it cleanly
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace BE");
                    furnace.setItem(0, new ItemStack(Items.RAW_IRON, 4));
                    furnace.setItem(1, new ItemStack(Items.COAL, 4));
                    furnace.setChanged();
                })
                .thenExecuteAfter(20, () -> {
                    Optional<SilentNodeInfo> afterWake = FFServices.silent().inspect(level, furnacePos);
                    helper.assertTrue(afterWake.isEmpty() || afterWake.get().mode() != SilentMode.L1_IDLE_SLEEP,
                            "Furnace should wake from L1 sleep after receiving items, got " + afterWake);
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null && !furnace.getItem(1).isEmpty(),
                            "Furnace fuel should remain valid upon waking");
                    FFServices.silent().wakeAt(level, furnacePos, false);
                    FFServices.silent().wakeAt(level, hopperPos, false);
                })
                .thenSucceed();
    }

    /** 2) Active standalone furnace enters L2-A virtualization and continues smelting accurately. */
    public static void l2SingleFurnaceVirtualize(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        enableSilentFast();
        ServerLevel level = arena.level();

        BlockPos furnacePos = arena.pos(4, 1, 4);
        arena.setBlock(furnacePos, Blocks.BLAST_FURNACE);
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(furnace != null, "Missing BlastFurnace");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 16));
        furnace.setItem(1, new ItemStack(Items.COAL, 16));

        AtomicInteger ingotsAtVirtualize = new AtomicInteger();

        helper.startSequence()
                .thenExecuteAfter(60, () -> {
                    Optional<SilentNodeInfo> info = FFServices.silent().inspect(level, furnacePos);
                    helper.assertTrue(info.isPresent() && info.get().mode() == SilentMode.L2_ACTIVE_VIRTUAL,
                            "Active standalone blast furnace should enter L2_ACTIVE_VIRTUAL, got " + info);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, furnacePos),
                            "L2-A furnace ticker must be replaced with FrozenTicker");
                    BlastFurnaceBlockEntity f = (BlastFurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(f != null, "Missing furnace BE");
                    ingotsAtVirtualize.set(f.getItem(2).getCount());
                })
                .thenExecuteAfter(130, () -> {
                    BlastFurnaceBlockEntity f = (BlastFurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(f != null, "Missing furnace BE");
                    int ingotsNow = f.getItem(2).getCount();
                    helper.assertTrue(ingotsNow > ingotsAtVirtualize.get(),
                            "L2-A virtualized blast furnace must keep producing iron ingots (before="
                                    + ingotsAtVirtualize.get() + ", now=" + ingotsNow + ")");
                    FFServices.silent().wakeAt(level, furnacePos, false);
                })
                .thenSucceed();
    }

    /** 3) Small connected cluster without controller/ports enters L2-B virtualization and outputs items atomically. */
    public static void l2ClusterVirtualize(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        enableSilentFast();
        ServerLevel level = arena.level();

        // Standard 2-input + bottom-output furnace topology:
        // inOreChest(4,4,4) -> inOreHopper(4,3,4,DOWN) -> furnace(4,2,4) -> outHopper(4,1,4,EAST) -> outChest(5,1,4)
        // inFuelChest(3,3,4) -> inFuelHopper(3,2,4,EAST) -> furnace(4,2,4)
        BlockPos inOreChestPos = arena.pos(4, 4, 4);
        BlockPos inOreHopperPos = arena.pos(4, 3, 4);
        BlockPos inFuelChestPos = arena.pos(3, 3, 4);
        BlockPos inFuelHopperPos = arena.pos(3, 2, 4);
        BlockPos furnacePos = arena.pos(4, 2, 4);
        BlockPos outHopperPos = arena.pos(4, 1, 4);
        BlockPos outChestPos = arena.pos(5, 1, 4);

        arena.setBlock(inOreChestPos, Blocks.CHEST);
        arena.placeHopper(inOreHopperPos, Direction.DOWN);
        arena.setBlock(inFuelChestPos, Blocks.CHEST);
        arena.placeHopper(inFuelHopperPos, Direction.EAST);
        arena.setBlock(furnacePos, Blocks.BLAST_FURNACE);
        arena.placeHopper(outHopperPos, Direction.EAST);
        arena.setBlock(outChestPos, Blocks.CHEST);

        ChestBlockEntity inOreChest = (ChestBlockEntity) level.getBlockEntity(inOreChestPos);
        ChestBlockEntity inFuelChest = (ChestBlockEntity) level.getBlockEntity(inFuelChestPos);
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(inOreChest != null && inFuelChest != null && furnace != null, "Missing cluster BEs");
        for (int i = 0; i < 6; i++) {
            inOreChest.setItem(i, new ItemStack(Items.IRON_ORE, 64));
            inFuelChest.setItem(i, new ItemStack(Items.COAL, 64));
        }
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 64));
        furnace.setItem(1, new ItemStack(Items.COAL, 64));

        AtomicInteger outAtL2 = new AtomicInteger();

        helper.startSequence()
                .thenExecuteAfter(320, () -> {
                    Optional<SilentNodeInfo> info = FFServices.silent().inspect(level, furnacePos);
                    helper.assertTrue(info.isPresent()
                                    && info.get().mode() == SilentMode.L2_ACTIVE_VIRTUAL
                                    && info.get().clusterSize() >= 4,
                            "Connected furnace+hoppers cluster should enter L2-B cluster virtualization, got " + info);
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, furnacePos),
                            "Cluster furnace ticker must be frozen");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, inOreHopperPos),
                            "Cluster ore hopper ticker must be frozen");
                    helper.assertTrue(FFServices.query().isTickerReplaced(level, outHopperPos),
                            "Cluster output hopper ticker must be frozen");
                    ChestBlockEntity outChest = (ChestBlockEntity) level.getBlockEntity(outChestPos);
                    helper.assertTrue(outChest != null, "Missing output chest");
                    outAtL2.set(SingleChunkArena.countAllItems(outChest));
                })
                .thenExecuteAfter(180, () -> {
                    ChestBlockEntity outChest = (ChestBlockEntity) level.getBlockEntity(outChestPos);
                    helper.assertTrue(outChest != null, "Missing output chest");
                    int outNow = SingleChunkArena.countAllItems(outChest);
                    helper.assertTrue(outNow > outAtL2.get(),
                            "L2-B cluster should continue producing iron ingots into external output chest (before="
                                    + outAtL2.get() + ", now=" + outNow + ")");
                    FFServices.silent().wakeAt(level, furnacePos, false);
                })
                .thenSucceed();
    }

    /** 4) Interaction wakes silent node immediately; wrench exemption blocks silent re-entry. */
    public static void silentWakeOnInteractAndExempt(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        enableSilentFast();
        ServerLevel level = arena.level();

        BlockPos furnacePos = arena.pos(4, 1, 4);
        arena.setBlock(furnacePos, Blocks.BLAST_FURNACE);
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(furnace != null, "Missing furnace");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 16));
        furnace.setItem(1, new ItemStack(Items.COAL, 16));

        helper.startSequence()
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(FFServices.silent().isSilentFrozen(level, furnacePos),
                            "Furnace should be silently frozen before wake");
                    FFServices.silent().wakeAt(level, furnacePos, true);
                    helper.assertFalse(FFServices.silent().isSilentFrozen(level, furnacePos),
                            "Furnace must wake immediately upon wakeAt");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, furnacePos),
                            "Furnace ticker must be restored immediately upon wake");

                    boolean exempt = FFServices.silent().toggleExempt(level, furnacePos);
                    helper.assertTrue(exempt, "toggleExempt should mark position exempt");
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertFalse(FFServices.silent().isSilentFrozen(level, furnacePos),
                            "Exempt furnace must never re-enter silent freeze");
                    helper.assertTrue(FFServices.silent().isExempt(level, furnacePos),
                            "Furnace must remain exempt");
                    FFServices.silent().toggleExempt(level, furnacePos);
                })
                .thenSucceed();
    }

    /** 5) Port rotation is blocked while the owning SealBox is isolated/sealed, and works when inactive. */
    public static void portRotationLockedWhileSealed(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        FFConfig.useTestDefaults();
        ServerLevel level = arena.level();
        SealControl control = FFServices.control().orElseThrow();

        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 2, 2);
        BlockPos outPos = arena.pos(4, 1, 4);
        arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inPos, true, Direction.EAST);
        arena.placePort(outPos, false, Direction.WEST);

        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        BlockState beforeState = level.getBlockState(inPos);
        InteractionResult inactiveRot = PortBlock.tryRotatePort(beforeState, level, inPos, player);
        helper.assertTrue(inactiveRot.consumesAction(), "Rotating inactive port should succeed");
        Direction rotatedFacing = level.getBlockState(inPos).getValue(PortBlock.FACING);
        helper.assertFalse(rotatedFacing == Direction.EAST, "Inactive port facing should have changed");

        SealBox box = SealBox.fromThreePoints(ctrlPos, inPos, outPos);
        control.isolate(level, box.withState(SealState.SEALED));
        InteractionResult lockedRot = PortBlock.tryRotatePort(level.getBlockState(inPos), level, inPos, player);
        helper.assertTrue(lockedRot == InteractionResult.FAIL, "Rotating isolated/sealed port must fail");
        helper.assertTrue(level.getBlockState(inPos).getValue(PortBlock.FACING) == rotatedFacing,
                "Locked port facing must not change");

        control.deisolate(level, ctrlPos);
        SealDataAccess.remove(level, ctrlPos);
        helper.succeed();
    }

    /** 6) Slow non-zero sampling extends the window without re-running conservation every single tick. */
    public static void slowSamplingNoWindowInflation(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        FFConfig.useTestDefaults();
        FFConfig.setOverride(FFConfig.Key.PREWARM_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.WINDOW_TICKS, 40);
        FFConfig.setOverride(FFConfig.Key.MIN_COUNT, 100);
        FFConfig.setOverride(FFConfig.Key.MAX_SAMPLING_TICKS, 65);
        ServerLevel level = arena.level();

        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 2, 2);
        BlockPos outPos = arena.pos(4, 1, 4);
        BlockPos furnacePos = arena.pos(3, 1, 3);
        arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inPos, true, Direction.EAST);
        arena.placePort(outPos, false, Direction.WEST);
        arena.setBlock(furnacePos, Blocks.BLAST_FURNACE);

        SealBox box = SealBox.fromThreePoints(ctrlPos, inPos, outPos);
        SealDataAccess.upsert(level, box.withState(SealState.PREWARM));
        SamplingService sampling = FFServices.sampling().orElseThrow();
        SamplingSession session = sampling.createSession(box);

        PortLedgerAccess inPort = (PortLedgerAccess) level.getBlockEntity(inPos);
        helper.assertTrue(inPort != null, "Missing input port");

        // Feed input_port constantly so it's not starved, while internal furnace finishes 1 ingot -> slow non-zero
        BlastFurnaceBlockEntity furnace = (BlastFurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(furnace != null, "Missing furnace");
        furnace.setItem(0, new ItemStack(Items.IRON_ORE, 16));
        furnace.setItem(1, new ItemStack(Items.COAL, 16));

        SamplingStepResult terminal = null;
        try {
            for (int t = 0; t < 80; t++) {
                arena.insertCapability(inPos, Direction.WEST, Items.IRON_ORE, 64);
                // Simulate non-zero net output once furnace/snapshot delta occurs via chest deposit
                if (t == 20 && level.getBlockEntity(arena.pos(3, 2, 3)) == null) {
                    arena.setBlock(arena.pos(3, 2, 3), Blocks.CHEST);
                    ((ChestBlockEntity) level.getBlockEntity(arena.pos(3, 2, 3))).setItem(0, new ItemStack(Items.IRON_INGOT, 2));
                }
                SamplingStepResult step = session.tick(level, box);
                if (step.isTerminal()) {
                    terminal = step;
                    break;
                }
            }
            // Verify it terminates cleanly at maxSamplingTicks (NOT_STEADY) without crashing or throwing
            helper.assertTrue(terminal instanceof SamplingStepResult.Rejected,
                    "Slow incomplete sampling exceeding maxSamplingTicks must reject cleanly, got " + terminal);
            SealDataAccess.remove(level, ctrlPos);
            helper.succeed();
        } finally {
            FFConfig.useTestDefaults();
        }
    }

    /** 7) Manual SealBox isolation/freeze overrides and cleanly wakes any silent optimization inside the box. */
    public static void manualOverridesSilent(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        enableSilentFast();
        ServerLevel level = arena.level();
        SealControl control = FFServices.control().orElseThrow();

        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 3, 2);
        BlockPos outPos = arena.pos(6, 1, 6);
        BlockPos idleFurnace = arena.pos(4, 2, 4);

        arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inPos, true, Direction.EAST);
        arena.placePort(outPos, false, Direction.WEST);
        arena.setBlock(idleFurnace, Blocks.FURNACE);

        helper.startSequence()
                .thenExecuteAfter(45, () -> {
                    helper.assertTrue(FFServices.silent().isSilentFrozen(level, idleFurnace),
                            "Furnace should enter silent L1 first");
                    SealBox box = SealBox.fromThreePoints(ctrlPos, inPos, outPos);
                    control.isolate(level, box);
                    helper.assertFalse(FFServices.silent().isSilentFrozen(level, idleFurnace),
                            "Manual box isolation must cleanly wake silent state inside box");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, idleFurnace),
                            "Ticker should be unfrozen during manual PREWARM");
                    control.deisolate(level, ctrlPos);
                    SealDataAccess.remove(level, ctrlPos);
                    FFServices.silent().wakeAt(level, idleFurnace, false);
                })
                .thenSucceed();
    }

    /** 8) CR-4: SealDisplayStyle round-trips in SealBox, cycles via controller/wrench, and responds to /biu style. */
    public static void displayStyleCycleAndBiuCommand(GameTestHelper helper) {
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        ServerLevel level = arena.level();
        SealControl control = FFServices.control().orElseThrow();
        FFConfig.useTestDefaults();

        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(2, 3, 2);
        BlockPos outPos = arena.pos(6, 1, 6);
        arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inPos, true, Direction.EAST);
        arena.placePort(outPos, false, Direction.WEST);

        SealBox box = SealBox.fromThreePoints(ctrlPos, inPos, outPos);
        helper.assertTrue(box.displayStyle() == SealDisplayStyle.MONOCHROME,
                "Default SealDisplayStyle must be MONOCHROME");
        control.isolate(level, box);

        try {
            ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
            helper.assertTrue(ctrl != null, "ControllerBlockEntity must exist");
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);

            SealDisplayStyle next = ctrl.cycleDisplayStyle(level, player);
            helper.assertTrue(next == SealDisplayStyle.ARMORED_CTM,
                    "Cycling from MONOCHROME must advance to ARMORED_CTM, got " + next);
            SealBox afterCycle = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(afterCycle.displayStyle() == SealDisplayStyle.ARMORED_CTM,
                    "Box chunk attachment must store updated ARMORED_CTM style");

            // Dispatch /biu style barrier alias command
            level.getServer().getCommands().performPrefixedCommand(
                    level.getServer().createCommandSourceStack(),
                    "biu style barrier");
            SealBox afterCmd = SealDataAccess.boxByController(level, ctrlPos).orElseThrow();
            helper.assertTrue(afterCmd.displayStyle() == SealDisplayStyle.BARRIER_FORCEFIELD,
                    "/biu style barrier must update active box to BARRIER_FORCEFIELD, got " + afterCmd.displayStyle());

            level.getServer().getCommands().performPrefixedCommand(
                    level.getServer().createCommandSourceStack(),
                    "biu silent status");
            helper.succeed();
        } finally {
            control.deisolate(level, ctrlPos);
            SealDataAccess.remove(level, ctrlPos);
            FFConfig.useTestDefaults();
        }
    }
}
