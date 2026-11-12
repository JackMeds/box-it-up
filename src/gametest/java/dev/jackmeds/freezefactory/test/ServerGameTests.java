package dev.jackmeds.freezefactory.test;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealQuery;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Track A server acceptance tests ({@code server_*}, 7 tests — PLAN §2.1, §2.3, §2.4, §5.3).
 */
public final class ServerGameTests {
    private ServerGameTests() {
    }

    private static SealControl requireControl(GameTestHelper helper) {
        Optional<SealControl> control = FFServices.control();
        if (control.isEmpty()) {
            helper.fail("SealControl not registered");
            throw new IllegalStateException("Unreachable");
        }
        return control.get();
    }

    /** 1) {@code server_furnace_frozen}: furnace + hopper inside box freeze for 60 gt and resume within 20 gt. */
    public static void furnaceFrozen(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 5, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos furnacePos = arena.pos(4, 2, 4);
        BlockPos hopperPos = arena.pos(4, 3, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(furnacePos, Blocks.FURNACE);
        arena.placeHopper(hopperPos, Direction.DOWN);

        FurnaceBlockEntity furnaceInit = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        HopperBlockEntity hopperInit = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        helper.assertTrue(furnaceInit != null && hopperInit != null, "Missing furnace or hopper BE");
        furnaceInit.setItem(0, new ItemStack(Items.RAW_IRON, 4));
        furnaceInit.setItem(1, new ItemStack(Items.COAL, 16));
        hopperInit.setItem(0, new ItemStack(Items.RAW_IRON, 16));

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        AtomicReference<CompoundTag> frozenSnapshot = new AtomicReference<>();
        AtomicInteger hopperItemsAtFreeze = new AtomicInteger();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    HopperBlockEntity hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
                    helper.assertTrue(furnace != null && hopper != null, "Missing furnace/hopper before freeze");
                    CompoundTag snap = furnace.saveWithoutMetadata(level.registryAccess());
                    int lit = snap.getIntOr("lit_time_remaining", 0);
                    int cook = snap.getIntOr("cooking_time_spent", 0);
                    helper.assertTrue(lit > 0 && cook > 0,
                            "Furnace failed to ignite and start cooking before freeze (lit=" + lit + ", cook=" + cook + ")");

                    control.isolate(level, box);
                    control.freeze(level, box);

                    frozenSnapshot.set(furnace.saveWithoutMetadata(level.registryAccess()));
                    hopperItemsAtFreeze.set(SingleChunkArena.countAllItems(hopper));
                })
                .thenExecuteAfter(60, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    HopperBlockEntity hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
                    helper.assertTrue(furnace != null && hopper != null, "Missing furnace/hopper after freeze window");
                    CompoundTag after60 = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(after60.equals(frozenSnapshot.get()),
                            "Furnace BE snapshot mutated while frozen: before=" + frozenSnapshot.get() + " after=" + after60);
                    int hopperNow = SingleChunkArena.countAllItems(hopper);
                    helper.assertTrue(hopperNow == hopperItemsAtFreeze.get(),
                            "In-box hopper item count changed while frozen: expected=" + hopperItemsAtFreeze.get() + " got=" + hopperNow);

                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace after unfreeze");
                    CompoundTag resumed = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertFalse(resumed.equals(frozenSnapshot.get()),
                            "Furnace BE snapshot did not advance 20 ticks after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /** 2) {@code server_ticker_cold_path}: SealQuery#isFrozen / isTickerReplaced and D3 controller/port exclusion. */
    public static void tickerColdPath(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 4, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos furnacePos = arena.pos(4, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(furnacePos, Blocks.FURNACE);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);

        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    SealQuery query = FFServices.query();
                    helper.assertFalse(query.isFrozen(level, furnacePos), "Furnace should not be frozen initially");
                    helper.assertFalse(query.isTickerReplaced(level, furnacePos), "Ticker should not be replaced initially");

                    control.isolate(level, box);
                    control.freeze(level, box);

                    SealQuery afterFreeze = FFServices.query();
                    helper.assertTrue(afterFreeze.isFrozen(level, furnacePos), "isFrozen(furnacePos) must be true when frozen");
                    helper.assertTrue(afterFreeze.isTickerReplaced(level, furnacePos),
                            "isTickerReplaced(furnacePos) must be true when frozen");
                    helper.assertFalse(afterFreeze.isFrozen(level, controllerPos), "D3: controller must never be frozen");
                    helper.assertFalse(afterFreeze.isFrozen(level, inputPortPos), "D3: input_port must never be frozen");
                    helper.assertFalse(afterFreeze.isFrozen(level, outputPortPos), "D3: output_port must never be frozen");

                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);

                    SealQuery afterUnfreeze = FFServices.query();
                    helper.assertFalse(afterUnfreeze.isFrozen(level, furnacePos), "isFrozen must be false after unfreeze");
                    helper.assertFalse(afterUnfreeze.isTickerReplaced(level, furnacePos),
                            "isTickerReplaced must be false after unfreeze");
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /** 3) {@code server_scheduled_ticks_preserved}: pending water spread is paused during freeze and fires after unfreeze. */
    public static void scheduledTicksPreserved(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 4, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 7);
        BlockPos waterPos = arena.pos(4, 2, 4);
        BlockPos flowTargetPos = arena.pos(5, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);

        // Build a sealed 2-cell stone basin inside the box so water can only flow from waterPos to flowTargetPos
        arena.setBlock(arena.pos(4, 1, 4), Blocks.STONE);
        arena.setBlock(arena.pos(5, 1, 4), Blocks.STONE);
        arena.setBlock(arena.pos(3, 2, 4), Blocks.STONE);
        arena.setBlock(arena.pos(4, 2, 3), Blocks.STONE);
        arena.setBlock(arena.pos(4, 2, 5), Blocks.STONE);
        arena.setBlock(arena.pos(6, 2, 4), Blocks.STONE);
        arena.setBlock(arena.pos(5, 2, 3), Blocks.STONE);
        arena.setBlock(arena.pos(5, 2, 5), Blocks.STONE);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);

        // Place water source (schedules 5-tick fluid spread) and immediately isolate + freeze
        arena.setBlock(waterPos, Blocks.WATER);
        helper.assertTrue(level.getBlockState(flowTargetPos).isAir(), "Flow target must start as air");
        helper.assertTrue(level.getFluidTicks().hasScheduledTick(waterPos, Fluids.WATER),
                "Placing water should have scheduled a pending fluid tick");

        control.isolate(level, box);
        control.freeze(level, box);

        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(level.getBlockState(flowTargetPos).isAir() && level.getFluidState(flowTargetPos).isEmpty(),
                            "Water spread into adjacent block while frozen");
                    control.unfreeze(level, controllerPos);
                    control.deisolate(level, controllerPos);
                })
                .thenExecuteAfter(20, () -> {
                    helper.assertFalse(level.getFluidState(flowTargetPos).isEmpty(),
                            "Preserved water fluid tick did not execute within 20 ticks after unfreeze");
                    arena.setBlock(waterPos, Blocks.AIR);
                    arena.setBlock(flowTargetPos, Blocks.AIR);
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /** 4) {@code server_isolation_blocks_external}: external hopper blocked while internal hopper transfers normally. */
    public static void isolationBlocksExternal(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(3, 1, 2);
        BlockPos inputPortPos = arena.pos(7, 4, 2);
        BlockPos outputPortPos = arena.pos(7, 1, 6);

        // Surface chest targeted by an external hopper at x=2 (outside [3..7])
        BlockPos surfaceChestPos = arena.pos(3, 2, 4);
        BlockPos externalHopperPos = arena.pos(2, 2, 4);

        // Internal hopper -> internal chest pair strictly inside box (at x=5, separated from surfaceChest so not a double chest)
        BlockPos internalChestPos = arena.pos(5, 2, 4);
        BlockPos internalHopperPos = arena.pos(5, 3, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(surfaceChestPos, Blocks.CHEST);
        arena.placeHopper(externalHopperPos, Direction.EAST);
        arena.setBlock(internalChestPos, Blocks.CHEST);
        arena.placeHopper(internalHopperPos, Direction.DOWN);

        // Warm capability lookup before isolation to verify §2.3.3 capability invalidation
        level.getCapability(Capabilities.Item.BLOCK, surfaceChestPos, Direction.WEST);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        control.isolate(level, box);

        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, surfaceChestPos, Direction.WEST) == null,
                "External capability lookup into isolated box must return null");
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, surfaceChestPos, null) == null,
                "Null-side capability lookup on isolated member must return null");

        HopperBlockEntity extHopper = (HopperBlockEntity) level.getBlockEntity(externalHopperPos);
        HopperBlockEntity intHopper = (HopperBlockEntity) level.getBlockEntity(internalHopperPos);
        helper.assertTrue(extHopper != null && intHopper != null, "Missing hopper BEs");
        extHopper.setItem(0, new ItemStack(Items.IRON_INGOT, 16));
        intHopper.setItem(0, new ItemStack(Items.GOLD_INGOT, 16));

        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    HopperBlockEntity extH = (HopperBlockEntity) level.getBlockEntity(externalHopperPos);
                    ChestBlockEntity surfC = (ChestBlockEntity) level.getBlockEntity(surfaceChestPos);
                    HopperBlockEntity intH = (HopperBlockEntity) level.getBlockEntity(internalHopperPos);
                    ChestBlockEntity intC = (ChestBlockEntity) level.getBlockEntity(internalChestPos);
                    helper.assertTrue(extH != null && surfC != null && intH != null && intC != null, "Missing container BEs");

                    int extRemaining = SingleChunkArena.countItem(extH, Items.IRON_INGOT);
                    int leakedIn = SingleChunkArena.countItem(surfC, Items.IRON_INGOT);
                    helper.assertTrue(extRemaining == 16 && leakedIn == 0,
                            "External hopper bypassed isolation: remaining=" + extRemaining + ", leaked=" + leakedIn);

                    int internalMoved = SingleChunkArena.countItem(intC, Items.GOLD_INGOT);
                    helper.assertTrue(internalMoved > 0,
                            "Internal hopper -> internal chest transfer was blocked during PREWARM isolation");

                    control.deisolate(level, controllerPos);
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /** 5) {@code server_protection}: piston push into box cancelled & TNT explosion next to box leaves box intact. */
    public static void protection(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);

        BlockPos pistonTargetPos = arena.pos(3, 2, 4);
        BlockPos pistonPushDestPos = arena.pos(4, 2, 4);
        BlockPos pistonPos = arena.pos(2, 2, 4);
        BlockPos redstonePos = arena.pos(1, 2, 4);

        BlockPos tntTargetPos = arena.pos(6, 2, 4);
        BlockPos tntFloorPos = arena.pos(7, 1, 4);
        BlockPos tntPos = arena.pos(7, 2, 4);
        BlockPos externalWitnessPos = arena.pos(8, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(pistonTargetPos, Blocks.GLASS);
        arena.setBlock(tntTargetPos, Blocks.GLASS);
        arena.setBlock(tntFloorPos, Blocks.STONE);
        arena.setBlock(externalWitnessPos, Blocks.GLASS);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        control.isolate(level, box);

        // ① Activate external piston pushing EAST into pistonTargetPos
        arena.setBlock(pistonPos, Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST));
        arena.setBlock(redstonePos, Blocks.REDSTONE_BLOCK);

        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(level.getBlockState(pistonTargetPos).is(Blocks.GLASS),
                            "Protected block inside box was moved or destroyed by external piston");
                    helper.assertTrue(level.getBlockState(pistonPushDestPos).isAir(),
                            "Piston pushed block into interior position");

                    // ② Spawn PrimedTnt right next to box at tntPos (between tntTargetPos in-box and externalWitnessPos out-of-box)
                    PrimedTnt tnt = new PrimedTnt(level, tntPos.getX() + 0.5, tntPos.getY(), tntPos.getZ() + 0.5, null);
                    tnt.setDeltaMovement(Vec3.ZERO);
                    tnt.setFuse(5);
                    level.addFreshEntity(tnt);
                })
                .thenExecuteAfter(12, () -> {
                    helper.assertTrue(level.getBlockState(externalWitnessPos).isAir(),
                            "External witness glass should have been destroyed by TNT explosion");
                    helper.assertTrue(level.getBlockState(tntTargetPos).is(Blocks.GLASS),
                            "Protected glass inside box was destroyed by TNT explosion");
                    helper.assertTrue(level.getBlockState(pistonTargetPos).is(Blocks.GLASS),
                            "Protected glass on opposite face was damaged");
                    helper.assertTrue(level.getBlockState(controllerPos).is(FFRegistry.CONTROLLER.get()),
                            "Controller block was destroyed by explosion");
                    helper.assertTrue(level.getBlockState(inputPortPos).is(FFRegistry.INPUT_PORT.get()),
                            "Input port was destroyed by explosion");
                    helper.assertTrue(level.getBlockState(outputPortPos).is(FFRegistry.OUTPUT_PORT.get()),
                            "Output port was destroyed by explosion");

                    control.deisolate(level, controllerPos);
                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /** 6) {@code server_audit_leak}: external hopper pointing at surface furnace triggers BOUNDARY_LEAK at furnacePos. */
    public static void auditLeak(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos surfaceFurnacePos = arena.pos(3, 2, 4);
        BlockPos externalHopperPos = arena.pos(2, 2, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(surfaceFurnacePos, Blocks.FURNACE);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        Optional<RejectDiagnostic> cleanAudit = control.auditBoundary(level, box);
        helper.assertTrue(cleanAudit.isEmpty(), "Clean box should pass boundary audit, got: " + cleanAudit);

        arena.placeHopper(externalHopperPos, Direction.EAST);
        Optional<RejectDiagnostic> leakAudit = control.auditBoundary(level, box);
        helper.assertTrue(leakAudit.isPresent(), "External hopper pointing at surface furnace must fail auditBoundary");
        helper.assertTrue(leakAudit.get().reason() == RejectReason.BOUNDARY_LEAK,
                "Expected BOUNDARY_LEAK, got: " + leakAudit.get().reason());
        helper.assertTrue(leakAudit.get().positions().contains(surfaceFurnacePos),
                "RejectDiagnostic positions " + leakAudit.get().positions() + " must contain surface furnace " + surfaceFurnacePos);

        helper.succeed();
    }

    /** 7) {@code server_box_validation}: verifies OUT_OF_BOUNDS, CROSS_CHUNK, PORTS_NOT_ON_SURFACE, PORTS_NOT_FOUND, OVERLAP, ENTITY_PRESENT, BLACKLISTED_BLOCK. */
    public static void boxValidation(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        // ① Span 17 along Y -> OUT_OF_BOUNDS
        Optional<RejectDiagnostic> oob = control.validateBox(
                level, arena.pos(2, 0, 2), arena.pos(5, 16, 2), arena.pos(5, 0, 5));
        helper.assertTrue(oob.isPresent() && oob.get().reason() == RejectReason.OUT_OF_BOUNDS,
                "Expected OUT_OF_BOUNDS for 17-block span, got: " + oob);

        // ② Cross-chunk along X (edge length = 3 <= 16, straddling chunk maxX / maxX+1) -> CROSS_CHUNK
        int chunkEdgeX = arena.chunkPos().getMaxBlockX();
        int y = arena.baseY() + 1;
        int z = arena.baseZ() + 2;
        Optional<RejectDiagnostic> cross = control.validateBox(
                level,
                new BlockPos(chunkEdgeX - 1, y, z),
                new BlockPos(chunkEdgeX + 1, y + 2, z),
                new BlockPos(chunkEdgeX - 1, y, z + 2));
        helper.assertTrue(cross.isPresent() && cross.get().reason() == RejectReason.CROSS_CHUNK,
                "Expected CROSS_CHUNK for cross-chunk box, got: " + cross);

        // ③ Controller strictly in interior of [2..6, 1..5, 2..6] -> PORTS_NOT_ON_SURFACE
        Optional<RejectDiagnostic> notSurface = control.validateBox(
                level, arena.pos(4, 3, 4), arena.pos(2, 1, 2), arena.pos(6, 5, 6));
        helper.assertTrue(notSurface.isPresent() && notSurface.get().reason() == RejectReason.PORTS_NOT_ON_SURFACE,
                "Expected PORTS_NOT_ON_SURFACE when controller is strictly interior, got: " + notSurface);

        // ④ Missing output_port & duplicate unbound input_port -> PORTS_NOT_FOUND via validateAndCreateBox
        BlockPos ctrlPos = arena.pos(2, 1, 2);
        BlockPos inPos = arena.pos(5, 4, 2);
        BlockPos outPos = arena.pos(5, 1, 5);
        BlockPos extraInPos = arena.pos(7, 2, 5);

        arena.setBlock(ctrlPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inPos, true, Direction.WEST);
        ValidationResult missingOut = control.validateAndCreateBox(level, ctrlPos);
        helper.assertTrue(!missingOut.isOk() && missingOut.error() != null
                        && missingOut.error().reason() == RejectReason.PORTS_NOT_FOUND,
                "Expected PORTS_NOT_FOUND when output_port is missing, got: " + missingOut);

        arena.placePort(outPos, false, Direction.WEST);
        arena.placePort(extraInPos, true, Direction.WEST);
        ValidationResult extraIn = control.validateAndCreateBox(level, ctrlPos);
        helper.assertTrue(!extraIn.isOk() && extraIn.error() != null
                        && extraIn.error().reason() == RejectReason.PORTS_NOT_FOUND,
                "Expected PORTS_NOT_FOUND when 2 unbound input_ports exist in chunk, got: " + extraIn);

        arena.setBlock(extraInPos, Blocks.AIR);
        ValidationResult validRes = control.validateAndCreateBox(level, ctrlPos);
        helper.assertTrue(validRes.isOk() && validRes.box() != null && validRes.box().state() == SealState.AUDIT,
                "Expected valid box in AUDIT state, got: " + validRes);

        // ⑤ Overlapping registered box -> OVERLAP
        SealBox otherBox = SealBox.fromThreePoints(arena.pos(4, 1, 4), arena.pos(7, 4, 4), arena.pos(7, 1, 7))
                .withState(SealState.PREWARM);
        SealDataAccess.upsert(level, otherBox);
        Optional<RejectDiagnostic> overlap = control.validateBox(level, ctrlPos, inPos, outPos);
        helper.assertTrue(overlap.isPresent() && overlap.get().reason() == RejectReason.OVERLAP,
                "Expected OVERLAP against registered intersecting box, got: " + overlap);
        SealDataAccess.remove(level, otherBox.controllerPos());

        // ⑥ Non-player entity inside box -> ENTITY_PRESENT
        ArmorStand stand = new ArmorStand(level, ctrlPos.getX() + 1.5, ctrlPos.getY() + 1.0, ctrlPos.getZ() + 1.5);
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        Optional<RejectDiagnostic> entityDiag = control.validateBox(level, ctrlPos, inPos, outPos);
        stand.discard();
        helper.assertTrue(entityDiag.isPresent() && entityDiag.get().reason() == RejectReason.ENTITY_PRESENT,
                "Expected ENTITY_PRESENT when ArmorStand is inside box, got: " + entityDiag);

        // ⑦ Blacklisted block (minecraft:beacon in freezefactory:seal_blacklist) inside box -> BLACKLISTED_BLOCK
        BlockPos beaconPos = arena.pos(3, 2, 3);
        arena.setBlock(beaconPos, Blocks.BEACON);
        Optional<RejectDiagnostic> blacklistDiag = control.validateBox(level, ctrlPos, inPos, outPos);
        arena.setBlock(beaconPos, Blocks.AIR);
        helper.assertTrue(blacklistDiag.isPresent()
                        && blacklistDiag.get().reason() == RejectReason.BLACKLISTED_BLOCK
                        && blacklistDiag.get().positions().contains(beaconPos),
                "Expected BLACKLISTED_BLOCK containing beaconPos, got: " + blacklistDiag);

        helper.succeed();
    }
}
