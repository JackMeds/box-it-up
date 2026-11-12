package dev.jackmeds.freezefactory.test;

import dev.jackmeds.freezefactory.api.BlackBoxExecutor;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Stage 2 end-to-end integration acceptance tests ({@code e2e_*}, 4 tests — PLAN §2.2, §2.8, §5.3).
 */
public final class E2EGameTests {
    private E2EGameTests() {
    }

    private static SealControl requireControl(GameTestHelper helper) {
        Optional<SealControl> control = FFServices.control();
        if (control.isEmpty()) {
            helper.fail("SealControl not registered");
            throw new IllegalStateException("Unreachable");
        }
        return control.get();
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

    /**
     * 12) {@code e2e_full_flow}: right-click controller -> AUDIT -> PREWARM -> SAMPLING -> SEALED -> 200 ticks black-box
     * execution matches {@code recipeRate * 200 ± (1 + tolerance)} while in-box blast furnace snapshot remains frozen.
     */
    public static void fullFlow(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        requireSampling(helper);
        requireExecutorFactory(helper);
        ServerLevel level = arena.level();

        SingleChunkArena.BlastLine line = arena.buildBlastFurnaceLine();
        BlastFurnaceBlockEntity initFurnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
        helper.assertTrue(initFurnace != null, "Missing BlastFurnaceBlockEntity");
        initFurnace.setItem(0, new ItemStack(Items.IRON_ORE, 32));
        initFurnace.setItem(1, new ItemStack(Items.COAL_BLOCK, 64));

        for (int i = 0; i < 9; i++) {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);
        }

        AtomicBoolean activated = new AtomicBoolean(false);
        AtomicBoolean inSealedWindow = new AtomicBoolean(false);
        AtomicBoolean completedWindow = new AtomicBoolean(false);
        AtomicInteger sealedTicks = new AtomicInteger(0);
        AtomicInteger sealedOutputIngots = new AtomicInteger(0);
        AtomicReference<CompoundTag> furnaceSnapAtSeal = new AtomicReference<>();
        AtomicReference<SealBox> sealedBoxRef = new AtomicReference<>();

        helper.onEachTick(() -> {
            arena.insertCapability(line.inputPortPos(), line.inputOuterSide(), Items.IRON_ORE, 64);

            if (!activated.get() || completedWindow.get()) {
                arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 64);
                return;
            }

            Optional<SealBox> optBox = FFServices.query().boxByController(level, line.controllerPos());
            if (optBox.isPresent() && optBox.get().state() == SealState.REJECTED) {
                helper.fail("Controller unexpectedly entered REJECTED during e2e_full_flow: " + optBox.get().rejectDiagnostic());
                return;
            }

            if (!inSealedWindow.get()) {
                if (optBox.isPresent() && optBox.get().state() == SealState.SEALED) {
                    // Clear any pre-SEALED ingots still sitting in output_port before starting the T=200 window
                    arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 576);
                    BlastFurnaceBlockEntity furnaceAtSeal = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
                    helper.assertTrue(furnaceAtSeal != null, "Missing BlastFurnaceBlockEntity upon entering SEALED");
                    helper.assertTrue(FFServices.query().isFrozen(level, line.furnacePos()),
                            "Blast furnace must be frozen in SEALED state");
                    helper.assertTrue(optBox.get().activeRecipe().isPresent(),
                            "SEALED SealBox must carry a non-empty activeRecipe");

                    furnaceSnapAtSeal.set(furnaceAtSeal.saveWithoutMetadata(level.registryAccess()));
                    sealedBoxRef.set(optBox.get());
                    inSealedWindow.set(true);
                } else {
                    arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 64);
                }
                return;
            }

            int tickInSealed = sealedTicks.incrementAndGet();
            int pulled = arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 64);
            sealedOutputIngots.addAndGet(pulled);
            if (tickInSealed >= 200) {
                completedWindow.set(true);
            }
        });

        helper.startSequence()
                .thenExecuteAfter(10, () -> {
                    helper.useBlock(helper.relativePos(line.controllerPos()));
                    activated.set(true);
                })
                .thenWaitUntil(() -> helper.assertTrue(completedWindow.get(),
                        "Waiting for AUDIT -> PREWARM -> SAMPLING -> SEALED + 200 ticks"))
                .thenExecute(() -> {
                    int remaining = arena.extractCapability(line.outputPortPos(), line.outputOuterSide(), Items.IRON_INGOT, 576);
                    int totalProduced = sealedOutputIngots.addAndGet(remaining);

                    SealBox sealedBox = FFServices.query()
                            .boxByController(level, line.controllerPos())
                            .orElse(sealedBoxRef.get());
                    helper.assertTrue(sealedBox != null && sealedBox.state() == SealState.SEALED,
                            "Box must remain in SEALED state after 200 ticks, got: " + sealedBox);
                    Recipe recipe = sealedBox.activeRecipe().orElse(null);
                    helper.assertTrue(recipe != null, "Missing activeRecipe on SEALED box");

                    long recipeIngots = recipe.outputs().getOrDefault(ItemResource.of(Items.IRON_INGOT), 0L);
                    helper.assertTrue(recipeIngots > 0L, "Active recipe outputs must contain iron_ingot: " + recipe);

                    double expected = recipeIngots * 200.0 / recipe.ticks();
                    double allowedDelta = 1.0 + FFConfig.tolerance();
                    helper.assertTrue(Math.abs(totalProduced - expected) <= allowedDelta + 1e-6,
                            "SEALED 200-tick output out of range: produced=" + totalProduced
                                    + ", expected=" + expected + " ± " + allowedDelta + " (recipe=" + recipe + ")");

                    BlastFurnaceBlockEntity afterFurnace = (BlastFurnaceBlockEntity) level.getBlockEntity(line.furnacePos());
                    helper.assertTrue(afterFurnace != null, "Missing BlastFurnaceBlockEntity after SEALED window");
                    CompoundTag snapAfter200 = afterFurnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(snapAfter200.equals(furnaceSnapAtSeal.get()),
                            "In-box BlastFurnace state/inventory mutated during SEALED execution: atSeal="
                                    + furnaceSnapAtSeal.get() + " after200=" + snapAfter200);

                    control.unfreeze(level, line.controllerPos());
                    control.deisolate(level, line.controllerPos());
                    SealDataAccess.remove(level, line.controllerPos());
                })
                .thenSucceed();
    }

    /**
     * 13) {@code e2e_bypass_rejected}: external hopper bypassing ports directly into surface furnace causes controller
     * activation to enter {@code REJECTED} with {@code RejectReason.BOUNDARY_LEAK}.
     */
    public static void bypassRejected(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        requireControl(helper);
        requireSampling(helper);
        requireExecutorFactory(helper);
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
        arena.placeHopper(externalHopperPos, Direction.EAST);

        helper.useBlock(helper.relativePos(controllerPos));

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    Optional<SealBox> boxOpt = FFServices.throughput().inspect(level, controllerPos);
                    if (boxOpt.isEmpty()) {
                        boxOpt = FFServices.query().boxByController(level, controllerPos);
                    }

                    SealState actualState = null;
                    RejectDiagnostic actualDiag = null;
                    if (boxOpt.isPresent()) {
                        actualState = boxOpt.get().state();
                        actualDiag = boxOpt.get().rejectDiagnostic().orElse(null);
                    } else {
                        BlockEntity ctrlBe = level.getBlockEntity(controllerPos);
                        helper.assertTrue(ctrlBe != null, "Missing controller BlockEntity at " + controllerPos);
                        CompoundTag nbt = ctrlBe.saveWithoutMetadata(level.registryAccess());
                        actualState = nbt.read("last_state", SealState.CODEC).orElse(null);
                        actualDiag = nbt.read("last_diagnostic", RejectDiagnostic.CODEC).orElse(null);
                    }

                    helper.assertTrue(actualState == SealState.REJECTED,
                            "Expected controller/box state REJECTED on boundary leak, got: " + actualState);
                    helper.assertTrue(actualDiag != null && actualDiag.reason() == RejectReason.BOUNDARY_LEAK,
                            "Expected RejectReason.BOUNDARY_LEAK, got: " + actualDiag);
                    helper.assertTrue(actualDiag.positions().contains(surfaceFurnacePos),
                            "Expected BOUNDARY_LEAK positions " + actualDiag.positions() + " to contain " + surfaceFurnacePos);
                    helper.assertFalse(FFServices.query().isIsolated(level, surfaceFurnacePos),
                            "Rejected box must not leave surface furnace isolated");
                    helper.assertFalse(FFServices.query().isFrozen(level, surfaceFurnacePos),
                            "Rejected box must not freeze surface furnace");

                    SealDataAccess.remove(level, controllerPos);
                })
                .thenSucceed();
    }

    /**
     * 14) {@code e2e_controller_removed}: removing the controller block via {@code setBlock(AIR)} while {@code SEALED}
     * triggers lossless unsealing and the lit furnace resumes cooking within 20 ticks.
     */
    public static void controllerRemoved(GameTestHelper helper) {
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

        FurnaceBlockEntity initFurnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(initFurnace != null, "Missing FurnaceBlockEntity");
        initFurnace.setItem(0, new ItemStack(Items.RAW_IRON, 16));
        initFurnace.setItem(1, new ItemStack(Items.COAL, 16));

        Recipe recipe = new Recipe(
                Map.of(ItemResource.of(Items.RAW_IRON), 1L),
                Map.of(ItemResource.of(Items.IRON_INGOT), 1L),
                200L);
        SealBox sealedBox = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos)
                .withState(SealState.SEALED)
                .withRecipe(recipe);

        AtomicReference<CompoundTag> frozenSnapRef = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace before sealing");
                    CompoundTag snap = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(snap.getIntOr("lit_time_remaining", 0) > 0
                                    && snap.getIntOr("cooking_time_spent", 0) > 0,
                            "Furnace must be lit and actively cooking before sealing");

                    SealDataAccess.upsert(level, sealedBox);
                    control.isolate(level, sealedBox);
                    control.freeze(level, sealedBox);

                    helper.assertTrue(FFServices.query().isFrozen(level, furnacePos),
                            "Furnace must be frozen after isolate + freeze");
                    frozenSnapRef.set(furnace.saveWithoutMetadata(level.registryAccess()));
                })
                .thenExecuteAfter(10, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace while sealed");
                    helper.assertTrue(furnace.saveWithoutMetadata(level.registryAccess()).equals(frozenSnapRef.get()),
                            "Furnace state changed while SEALED before controller removal");

                    // Remove controller via setBlock(AIR) (§2.8.4 / Brief #19 item 14)
                    level.setBlock(controllerPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

                    helper.assertFalse(FFServices.query().isFrozen(level, furnacePos),
                            "Removing controller must immediately unfreeze furnace");
                    helper.assertFalse(FFServices.query().isIsolated(level, furnacePos),
                            "Removing controller must immediately deisolate furnace");
                    helper.assertTrue(FFServices.query().boxByController(level, controllerPos).isEmpty(),
                            "Removing controller must remove box entry from ChunkSealData");
                })
                .thenExecuteAfter(20, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace after controller removal");
                    CompoundTag resumedSnap = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertFalse(resumedSnap.equals(frozenSnapRef.get()),
                            "Furnace cooking progress did not resume within 20 ticks after controller removal");

                    int totalIron = SingleChunkArena.countItem(furnace, Items.RAW_IRON)
                            + SingleChunkArena.countItem(furnace, Items.IRON_INGOT);
                    helper.assertTrue(totalIron == 16,
                            "Lossless unseal violated: expected 16 total raw_iron+iron_ingot, got " + totalIron);
                })
                .thenSucceed();
    }

    /**
     * 15) {@code e2e_dangling_reconcile}: {@code SealDataAccess.upsert} writes a {@code SEALED} box whose
     * {@code controllerPos} is air and freezes an in-box furnace; {@code reconcileChunk} cleans up the ghost seal and
     * restores the furnace.
     */
    public static void danglingReconcile(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();
        SingleChunkArena arena = SingleChunkArena.prepare(helper);
        SealControl control = requireControl(helper);
        ServerLevel level = arena.level();

        BlockPos danglingControllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 4, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos furnacePos = arena.pos(4, 2, 4);

        // Intentionally leave danglingControllerPos as AIR (no controller block placed)
        arena.setBlock(danglingControllerPos, Blocks.AIR);
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        arena.setBlock(furnacePos, Blocks.FURNACE);

        FurnaceBlockEntity initFurnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
        helper.assertTrue(initFurnace != null, "Missing FurnaceBlockEntity");
        initFurnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        initFurnace.setItem(1, new ItemStack(Items.COAL, 8));

        SealBox danglingBox = SealBox.fromThreePoints(danglingControllerPos, inputPortPos, outputPortPos)
                .withState(SealState.SEALED);
        AtomicReference<CompoundTag> frozenSnapRef = new AtomicReference<>();

        helper.startSequence()
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(level.getBlockState(danglingControllerPos).isAir(),
                            "danglingControllerPos must remain AIR");
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace before dangling freeze");

                    SealDataAccess.upsert(level, danglingBox);
                    control.isolate(level, danglingBox);
                    control.freeze(level, danglingBox);
                    if (SealDataAccess.boxByController(level, danglingControllerPos).isEmpty()) {
                        SealDataAccess.upsert(level, danglingBox);
                    }

                    helper.assertTrue(FFServices.query().isFrozen(level, furnacePos),
                            "Furnace must be frozen before reconcileChunk");
                    frozenSnapRef.set(furnace.saveWithoutMetadata(level.registryAccess()));

                    control.reconcileChunk(level, level.getChunkAt(danglingControllerPos));

                    helper.assertTrue(SealDataAccess.boxByController(level, danglingControllerPos).isEmpty(),
                            "reconcileChunk must purge dangling SealBox entry whose controllerPos is AIR");
                    helper.assertFalse(FFServices.query().isFrozen(level, furnacePos),
                            "reconcileChunk must unfreeze furnace of purged dangling SealBox");
                    helper.assertFalse(FFServices.query().isTickerReplaced(level, furnacePos),
                            "reconcileChunk must restore original BlockEntity ticker");
                    helper.assertFalse(FFServices.query().isIsolated(level, furnacePos),
                            "reconcileChunk must clear isolation on purged dangling SealBox");
                })
                .thenExecuteAfter(20, () -> {
                    FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(furnacePos);
                    helper.assertTrue(furnace != null, "Missing furnace after reconcileChunk");
                    CompoundTag afterSnap = furnace.saveWithoutMetadata(level.registryAccess());
                    helper.assertFalse(afterSnap.equals(frozenSnapRef.get()),
                            "Furnace did not resume cooking within 20 ticks after reconcileChunk");
                })
                .thenSucceed();
    }
}
