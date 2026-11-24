package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.platform.Window;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.io.File;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Automated showcase &amp; English real-game screenshot capture hook (CR-4).
 * <p>
 * Active ONLY when {@code -Dfreezefactory.showcase=true} or {@code FF_SHOWCASE=1}. Captures 10 crisp 1280x720 English
 * screenshots covering the new 3D SVG-designed blocks, preview, laser sampling, 4 signature display styles, silent
 * auto-takeover + wrench overlay, lossless wake-on-touch GUI, and all 4 mod items + English tooltip.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID, value = Dist.CLIENT)
public final class ClientShowcaseHook {
    private static final Logger LOGGER = LoggerFactory.getLogger("FreezeFactory/Showcase");
    private static final boolean ENABLED =
            Boolean.getBoolean("freezefactory.showcase") || "1".equals(System.getenv("FF_SHOWCASE"));

    private enum Stage {
        WAIT_MENU,
        CREATE_WORLD,
        WAIT_INGAME,
        SETUP_SCENE,
        SHOT_1_HERO_PREPARE,
        SHOT_1_HERO_CAPTURE,
        SHOT_2_PREVIEW_PREPARE,
        SHOT_2_PREVIEW_CAPTURE,
        ACTIVATE_MANUAL,
        WAIT_SAMPLING,
        SHOT_3_SAMPLING_PREPARE,
        SHOT_3_SAMPLING_CAPTURE,
        WAIT_SEALED,
        SHOT_4_MONO_PREPARE,
        SHOT_4_MONO_CAPTURE,
        SHOT_5_ARMORED_PREPARE,
        SHOT_5_ARMORED_CAPTURE,
        SHOT_6_BARRIER_PREPARE,
        SHOT_6_BARRIER_CAPTURE,
        SHOT_7_GLINT_PREPARE,
        SHOT_7_GLINT_CAPTURE,
        WAIT_SILENT,
        SHOT_8_SILENT_PREPARE,
        SHOT_8_SILENT_CAPTURE,
        SHOT_9_WAKE_GUI_OPEN,
        SHOT_9_WAKE_GUI_CAPTURE,
        SHOT_10_INV_OPEN,
        SHOT_10_INV_CAPTURE,
        WAIT_WRITE,
        DONE
    }

    private static Stage stage = Stage.WAIT_MENU;
    private static int stageTicks;
    private static int totalTicks;
    private static volatile boolean sceneReady;
    private static volatile @Nullable String pendingCaptureFile;
    private static volatile boolean captureInFlight;
    private static volatile int capturesCompleted;

    private static BlockPos heroCenter = BlockPos.ZERO;
    private static BlockPos manualOrigin = BlockPos.ZERO;
    private static BlockPos manualCtrl = BlockPos.ZERO;
    private static BlockPos manualInPort = BlockPos.ZERO;
    private static BlockPos manualOutPort = BlockPos.ZERO;
    private static BlockPos silentClusterFurnace = BlockPos.ZERO;
    private static BlockPos silentSingleFurnace = BlockPos.ZERO;
    private static BlockPos silentIdleFurnace = BlockPos.ZERO;
    private static BlockPos silentExemptFurnace = BlockPos.ZERO;

    private static @Nullable Vec3 lockedEyePos;
    private static @Nullable Vec3 lockedLookTarget;

    private ClientShowcaseHook() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED || stage == Stage.DONE) {
            return;
        }
        totalTicks++;
        if (totalTicks > 5500) {
            LOGGER.error("FF_SHOWCASE timeout at stage {}", stage);
            stage = Stage.DONE;
            Minecraft.getInstance().stop();
            return;
        }
        if (pendingCaptureFile != null || captureInFlight) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        keepCameraLocked(mc);
        stageTicks++;

        switch (stage) {
            case WAIT_MENU -> handleWaitMenu(mc);
            case CREATE_WORLD -> { /* async load */ }
            case WAIT_INGAME -> handleWaitIngame(mc);
            case SETUP_SCENE -> handleSetupScene(mc);
            case SHOT_1_HERO_PREPARE -> {
                if (stageTicks == 1) {
                    selectHotbarAndView(mc, new ItemStack(FFRegistry.SEAL_WRENCH.get()),
                            new Vec3(heroCenter.getX() + 0.5, heroCenter.getY() + 1.85, heroCenter.getZ() - 3.3),
                            new Vec3(heroCenter.getX() + 0.5, heroCenter.getY() + 0.55, heroCenter.getZ() + 0.5));
                }
                if (stageTicks >= 32) {
                    requestShot("01_controller_and_ports.png");
                    transition(Stage.SHOT_1_HERO_CAPTURE);
                }
            }
            case SHOT_1_HERO_CAPTURE -> transition(Stage.SHOT_2_PREVIEW_PREPARE);
            case SHOT_2_PREVIEW_PREPARE -> {
                if (stageTicks == 1) {
                    selectHotbarAndView(mc, new ItemStack(FFRegistry.CONTROLLER_ITEM.get()),
                            new Vec3(manualOrigin.getX() + 2.2, manualOrigin.getY() + 4.4, manualOrigin.getZ() + 0.8),
                            Vec3.atCenterOf(manualOrigin.offset(6, 1, 5)));
                }
                if (stageTicks >= 30) {
                    requestShot("02_manual_preview_3d.png");
                    transition(Stage.SHOT_2_PREVIEW_CAPTURE);
                }
            }
            case SHOT_2_PREVIEW_CAPTURE -> transition(Stage.ACTIVATE_MANUAL);
            case ACTIVATE_MANUAL -> handleActivateManual(mc);
            case WAIT_SAMPLING -> handleWaitSampling(mc);
            case SHOT_3_SAMPLING_PREPARE -> {
                if (stageTicks == 1) {
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() + 0.5, manualCtrl.getY() + 1.8, manualCtrl.getZ() - 3.0),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 14) {
                    requestShot("03_manual_sampling_laser.png");
                    transition(Stage.SHOT_3_SAMPLING_CAPTURE);
                }
            }
            case SHOT_3_SAMPLING_CAPTURE -> transition(Stage.WAIT_SEALED);
            case WAIT_SEALED -> handleWaitSealed(mc);
            case SHOT_4_MONO_PREPARE -> {
                if (stageTicks == 1) {
                    setManualStyle(mc, SealDisplayStyle.MONOCHROME);
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() - 1.6, manualCtrl.getY() + 1.9, manualCtrl.getZ() - 3.3),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 36) {
                    requestShot("04_style_monochrome.png");
                    transition(Stage.SHOT_4_MONO_CAPTURE);
                }
            }
            case SHOT_4_MONO_CAPTURE -> transition(Stage.SHOT_5_ARMORED_PREPARE);
            case SHOT_5_ARMORED_PREPARE -> {
                if (stageTicks == 1) {
                    setManualStyle(mc, SealDisplayStyle.ARMORED_CTM);
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() - 1.6, manualCtrl.getY() + 1.8, manualCtrl.getZ() - 3.1),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 34) {
                    requestShot("05_style_armored_ctm.png");
                    transition(Stage.SHOT_5_ARMORED_CAPTURE);
                }
            }
            case SHOT_5_ARMORED_CAPTURE -> transition(Stage.SHOT_6_BARRIER_PREPARE);
            case SHOT_6_BARRIER_PREPARE -> {
                if (stageTicks == 1) {
                    setManualStyle(mc, SealDisplayStyle.BARRIER_FORCEFIELD);
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() - 1.6, manualCtrl.getY() + 1.9, manualCtrl.getZ() - 3.3),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 34) {
                    requestShot("06_style_barrier_field.png");
                    transition(Stage.SHOT_6_BARRIER_CAPTURE);
                }
            }
            case SHOT_6_BARRIER_CAPTURE -> transition(Stage.SHOT_7_GLINT_PREPARE);
            case SHOT_7_GLINT_PREPARE -> {
                if (stageTicks == 1) {
                    setManualStyle(mc, SealDisplayStyle.GLINT_OVERLAY);
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() - 1.6, manualCtrl.getY() + 1.9, manualCtrl.getZ() - 3.3),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 34) {
                    requestShot("07_style_glint_overlay.png");
                    transition(Stage.SHOT_7_GLINT_CAPTURE);
                }
            }
            case SHOT_7_GLINT_CAPTURE -> transition(Stage.WAIT_SILENT);
            case WAIT_SILENT -> handleWaitSilent(mc);
            case SHOT_8_SILENT_PREPARE -> {
                if (stageTicks == 1) {
                    selectHotbarAndView(mc, new ItemStack(FFRegistry.SEAL_WRENCH.get()),
                            new Vec3(silentClusterFurnace.getX() + 2.6, silentClusterFurnace.getY() + 1.3,
                                    silentClusterFurnace.getZ() - 3.0),
                            Vec3.atCenterOf(silentClusterFurnace));
                }
                if (stageTicks >= 30) {
                    requestShot("08_silent_auto_wrench.png");
                    transition(Stage.SHOT_8_SILENT_CAPTURE);
                }
            }
            case SHOT_8_SILENT_CAPTURE -> transition(Stage.SHOT_9_WAKE_GUI_OPEN);
            case SHOT_9_WAKE_GUI_OPEN -> handleShot9WakeGui(mc);
            case SHOT_9_WAKE_GUI_CAPTURE -> {
                mc.gui.setScreen(null);
                transition(Stage.SHOT_10_INV_OPEN);
            }
            case SHOT_10_INV_OPEN -> handleShot10Inv(mc);
            case SHOT_10_INV_CAPTURE -> {
                mc.gui.setScreen(null);
                transition(Stage.WAIT_WRITE);
            }
            case WAIT_WRITE -> {
                if (capturesCompleted >= 10 || stageTicks >= 80) {
                    LOGGER.info("FF_SHOWCASE_OK captured={}", capturesCompleted);
                    stage = Stage.DONE;
                    mc.stop();
                }
            }
            case DONE -> { }
        }
    }

    @SubscribeEvent
    public static void onRenderFramePost(RenderFrameEvent.Post event) {
        String filename = pendingCaptureFile;
        if (!ENABLED || filename == null || captureInFlight) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.gameRenderer == null || mc.gameRenderer.mainRenderTarget() == null) {
            return;
        }
        pendingCaptureFile = null;
        captureInFlight = true;
        File dir = resolveOutputDir();
        Screenshot.grab(dir, filename, mc.gameRenderer.mainRenderTarget(), 1, msg -> {
            captureInFlight = false;
            capturesCompleted++;
            LOGGER.info("FF_SHOWCASE saved {}: {}", filename, msg.getString());
        });
    }

    private static void setManualStyle(Minecraft mc, SealDisplayStyle style) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                if (server.overworld().getBlockEntity(manualCtrl) instanceof ControllerBlockEntity ctrl) {
                    ctrl.setDisplayStyle(server.overworld(), style);
                }
            });
        }
    }

    private static void handleWaitMenu(Minecraft mc) {
        if (mc.gui.overlay() != null || mc.gui.screen() == null) {
            return;
        }
        if (!(mc.gui.screen() instanceof TitleScreen) && stageTicks < 20) {
            return;
        }
        if (stageTicks < 10) {
            return;
        }
        transition(Stage.CREATE_WORLD);
        String worldName = "biu_showcase_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(
                "BIU Showcase",
                GameType.CREATIVE,
                LevelSettings.DifficultySettings.DEFAULT,
                true,
                WorldDataConfiguration.DEFAULT);
        LOGGER.info("FF_SHOWCASE creating flat creative world {}", worldName);
        mc.createWorldOpenFlows().createFreshLevel(
                worldName,
                settings,
                WorldOptions.testWorldWithRandomSeed(),
                WorldPresets::createTestWorldDimensions,
                mc.gui.screen());
        transition(Stage.WAIT_INGAME);
    }

    private static void handleWaitIngame(Minecraft mc) {
        if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && stageTicks >= 35) {
            transition(Stage.SETUP_SCENE);
        }
    }

    private static void handleSetupScene(Minecraft mc) {
        if (stageTicks > 1) {
            if (sceneReady) {
                transition(Stage.SHOT_1_HERO_PREPARE);
            }
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        sceneReady = false;
        FFConfig.setOverride(FFConfig.Key.PREWARM_TICKS, 30);
        FFConfig.setOverride(FFConfig.Key.WINDOW_TICKS, 100);
        FFConfig.setOverride(FFConfig.Key.MIN_COUNT, 2);
        FFConfig.setOverride(FFConfig.Key.TOLERANCE, 0.25);
        FFConfig.setOverride(FFConfig.Key.MAX_STALL_RATIO, 0.20);
        FFConfig.setOverride(FFConfig.Key.MAX_SAMPLING_TICKS, 600);
        FFConfig.setBooleanOverride(FFConfig.Key.SILENT_ENABLED, true);
        FFConfig.setOverride(FFConfig.Key.SILENT_SCAN_INTERVAL_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.SILENT_IDLE_THRESHOLD_TICKS, 20);
        FFConfig.setOverride(FFConfig.Key.SILENT_ACTIVE_OBSERVE_TICKS, 20);
        FFConfig.setOverride(FFConfig.Key.SILENT_WINDOW_TICKS, 90);
        FFConfig.setOverride(FFConfig.Key.SILENT_MIN_COUNT, 1);
        FFConfig.setOverride(FFConfig.Key.SILENT_L1_PROBE_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.POLL_TICKS, 10);
        FFConfig.setDisplayStyleOverride(SealDisplayStyle.MONOCHROME);

        server.execute(() -> {
            ServerLevel overworld = server.overworld();
            overworld.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            overworld.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
            overworld.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            Optional<Holder<WorldClock>> clock = overworld.dimensionType().defaultClock();
            clock.ifPresent(c -> server.clockManager().setTotalTicks(c, 6000L));

            int baseY = 4;
            ChunkPos heroChunk = new ChunkPos(0, 2);
            BlockPos heroOrigin = new BlockPos(heroChunk.getMinBlockX(), baseY, heroChunk.getMinBlockZ());
            buildCleanPlatform(overworld, heroOrigin.offset(-6, -1, -8), heroOrigin.offset(85, -1, 18));
            buildHeroBlocksShowcase(overworld, heroOrigin);

            ChunkPos manualChunk = new ChunkPos(2, 2);
            manualOrigin = new BlockPos(manualChunk.getMinBlockX(), baseY, manualChunk.getMinBlockZ());
            buildManualBox(overworld, manualOrigin);

            ChunkPos silentChunk = new ChunkPos(4, 2);
            BlockPos silentOrigin = new BlockPos(silentChunk.getMinBlockX(), baseY, silentChunk.getMinBlockZ());
            buildSilentShowcase(overworld, silentOrigin);
            sceneReady = true;
        });
    }

    private static void buildCleanPlatform(ServerLevel level, BlockPos min, BlockPos max) {
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                level.setBlock(new BlockPos(x, min.getY(), z), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int y = min.getY() + 1; y <= min.getY() + 14; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static void buildHeroBlocksShowcase(ServerLevel level, BlockPos o) {
        // Neat sunlit 3-block pedestal display showing SVG-designed 3D Controller, Input Port, and Output Port
        heroCenter = o.offset(6, 1, 6);
        for (int dx = 3; dx <= 9; dx++) {
            level.setBlock(o.offset(dx, 0, 6), Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(o.offset(4, 1, 6), FFRegistry.INPUT_PORT.get().defaultBlockState()
                .setValue(PortBlock.FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        level.setBlock(heroCenter, FFRegistry.CONTROLLER.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(8, 1, 6), FFRegistry.OUTPUT_PORT.get().defaultBlockState()
                .setValue(PortBlock.FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
    }

    private static void buildManualBox(ServerLevel level, BlockPos o) {
        // Placed at x=4..9, y=0..2, z=4..6 inside chunk (2,2) so player at (2, 4.4, 0.8) stays inside chunk (2,2)
        manualCtrl = o.offset(6, 1, 4);
        manualInPort = o.offset(4, 2, 4);
        manualOutPort = o.offset(9, 0, 4);

        for (int x = 6; x <= 7; x++) {
            BlockPos fPos = o.offset(x, 1, 5);
            level.setBlock(fPos, Blocks.BLAST_FURNACE.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(fPos) instanceof Container c) {
                c.setItem(0, new ItemStack(Items.RAW_IRON, 32));
                c.setItem(1, new ItemStack(Items.COAL, 64));
            }
            level.setBlock(o.offset(x, 2, 5), Blocks.HOPPER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);
            level.setBlock(o.offset(x, 0, 5), Blocks.HOPPER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        }

        level.setBlock(o.offset(5, 2, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.SOUTH), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(5, 2, 5), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(6, 2, 5), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);

        level.setBlock(o.offset(8, 0, 5), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(9, 0, 5), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.NORTH), Block.UPDATE_CLIENTS);

        level.setBlock(manualInPort, FFRegistry.INPUT_PORT.get().defaultBlockState()
                .setValue(PortBlock.FACING, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(manualOutPort, FFRegistry.OUTPUT_PORT.get().defaultBlockState()
                .setValue(PortBlock.FACING, Direction.SOUTH), Block.UPDATE_CLIENTS);
        level.setBlock(manualCtrl, FFRegistry.CONTROLLER.get().defaultBlockState(), Block.UPDATE_CLIENTS);

        if (level.getBlockEntity(manualInPort) instanceof PortLedgerAccess port) {
            try (Transaction tx = Transaction.openRoot()) {
                port.getBufferHandler().insert(ItemResource.of(Items.RAW_IRON), 512, tx);
                tx.commit();
            }
        }

        level.setBlock(o.offset(3, 2, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(3, 3, 4), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(o.offset(3, 3, 4)) instanceof Container c) {
            for (int i = 0; i < 6; i++) {
                c.setItem(i, new ItemStack(Items.RAW_IRON, 64));
            }
        }
        level.setBlock(o.offset(10, 0, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(11, 0, 4), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void buildSilentShowcase(ServerLevel level, BlockPos o) {
        silentClusterFurnace = o.offset(3, 1, 4);
        level.setBlock(o.offset(3, 3, 4), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(3, 2, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(2, 2, 4), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(2, 1, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(silentClusterFurnace, Blocks.BLAST_FURNACE.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(3, 0, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(4, 0, 4), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);

        if (level.getBlockEntity(o.offset(3, 3, 4)) instanceof Container oreChest) {
            for (int i = 0; i < 4; i++) oreChest.setItem(i, new ItemStack(Items.RAW_IRON, 64));
        }
        if (level.getBlockEntity(o.offset(2, 2, 4)) instanceof Container fuelChest) {
            for (int i = 0; i < 4; i++) fuelChest.setItem(i, new ItemStack(Items.COAL, 64));
        }
        if (level.getBlockEntity(silentClusterFurnace) instanceof Container fc) {
            fc.setItem(0, new ItemStack(Items.RAW_IRON, 64));
            fc.setItem(1, new ItemStack(Items.COAL, 64));
        }

        silentSingleFurnace = o.offset(6, 0, 4);
        level.setBlock(silentSingleFurnace, Blocks.FURNACE.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(silentSingleFurnace) instanceof Container sf) {
            sf.setItem(0, new ItemStack(Items.RAW_IRON, 32));
            sf.setItem(1, new ItemStack(Items.COAL, 32));
        }

        silentIdleFurnace = o.offset(7, 0, 4);
        level.setBlock(silentIdleFurnace, Blocks.SMOKER.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(8, 0, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);

        silentExemptFurnace = o.offset(9, 0, 4);
        level.setBlock(silentExemptFurnace, Blocks.FURNACE.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        FFServices.silent().toggleExempt(level, silentExemptFurnace);
    }

    private static void handleActivateManual(Minecraft mc) {
        if (stageTicks != 1) {
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().getFirst();
                if (server.overworld().getBlockEntity(manualCtrl) instanceof ControllerBlockEntity ctrl) {
                    ctrl.activate(server.overworld(), sp);
                }
            });
        }
        transition(Stage.WAIT_SAMPLING);
    }

    private static void handleWaitSampling(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        Optional<SealBox> box = FFServices.query().boxByController(server.overworld(), manualCtrl);
        if (box.isPresent() && box.get().state() == SealState.SAMPLING && box.get().samplingProgressPermille() >= 450) {
            transition(Stage.SHOT_3_SAMPLING_PREPARE);
        }
    }

    private static void handleWaitSealed(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        Optional<SealBox> box = FFServices.query().boxByController(server.overworld(), manualCtrl);
        if (box.isPresent() && box.get().state() == SealState.SEALED) {
            transition(Stage.SHOT_4_MONO_PREPARE);
        }
    }

    private static void handleWaitSilent(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        if (stageTicks == 1) {
            selectHotbarAndView(mc, new ItemStack(FFRegistry.SEAL_WRENCH.get()),
                    new Vec3(silentClusterFurnace.getX() + 2.6, silentClusterFurnace.getY() + 1.3,
                            silentClusterFurnace.getZ() - 3.0),
                    Vec3.atCenterOf(silentClusterFurnace));
        }
        boolean clusterReady = FFServices.silent().isSilentFrozen(server.overworld(), silentClusterFurnace);
        boolean singleReady = FFServices.silent().isSilentFrozen(server.overworld(), silentSingleFurnace);
        boolean idleReady = FFServices.silent().isSilentFrozen(server.overworld(), silentIdleFurnace);
        if ((clusterReady && singleReady && idleReady) || stageTicks >= 320) {
            transition(Stage.SHOT_8_SILENT_PREPARE);
        }
    }

    private static void handleShot9WakeGui(Minecraft mc) {
        if (stageTicks == 1) {
            selectHotbarAndView(mc, ItemStack.EMPTY,
                    new Vec3(silentSingleFurnace.getX() + 0.5, silentSingleFurnace.getY() + 0.8,
                            silentSingleFurnace.getZ() - 1.8),
                    Vec3.atCenterOf(silentSingleFurnace));
        } else if (stageTicks == 10 && mc.player != null && mc.gameMode != null) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(silentSingleFurnace), Direction.NORTH,
                    silentSingleFurnace, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        } else if (mc.gui.screen() instanceof AbstractFurnaceScreen<?> && stageTicks >= 24) {
            requestShot("09_silent_wake_gui.png");
            transition(Stage.SHOT_9_WAKE_GUI_CAPTURE);
        }
    }

    private static void handleShot10Inv(Minecraft mc) {
        if (stageTicks == 1 && mc.player != null) {
            lockedEyePos = null;
            lockedLookTarget = null;
            mc.player.getInventory().setItem(0, new ItemStack(FFRegistry.CONTROLLER_ITEM.get()));
            mc.player.getInventory().setItem(1, new ItemStack(FFRegistry.INPUT_PORT_ITEM.get()));
            mc.player.getInventory().setItem(2, new ItemStack(FFRegistry.OUTPUT_PORT_ITEM.get()));
            mc.player.getInventory().setItem(3, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            mc.gui.setScreen(new InventoryScreen(mc.player));
        } else if (mc.gui.screen() instanceof CreativeModeInventoryScreen creative) {
            Window win = mc.getWindow();
            double guiX = creative.getLeftPos() + 9 + 3 * 18 + 8;
            double guiY = creative.getTopPos() + 112 + 8;
            double rawX = guiX * win.getScreenWidth() / Math.max(1, win.getGuiScaledWidth());
            double rawY = guiY * win.getScreenHeight() / Math.max(1, win.getGuiScaledHeight());
            mc.mouseHandler.onMove(win.handle(), rawX, rawY, 0.0, 0.0);
            if (stageTicks >= 16) {
                requestShot("10_items_tooltip.png");
                transition(Stage.SHOT_10_INV_CAPTURE);
            }
        }
    }

    private static void keepCameraLocked(Minecraft mc) {
        if (lockedEyePos == null || lockedLookTarget == null || mc.player == null) {
            return;
        }
        double dx = lockedLookTarget.x - lockedEyePos.x;
        double dy = lockedLookTarget.y - lockedEyePos.y;
        double dz = lockedLookTarget.z - lockedEyePos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));

        LocalPlayer lp = mc.player;
        lp.setNoGravity(true);
        lp.getAbilities().flying = true;
        lp.absSnapTo(lockedEyePos.x, lockedEyePos.y - lp.getEyeHeight(), lockedEyePos.z, yaw, pitch);
        lp.setYHeadRot(yaw);
    }

    private static void selectHotbarAndView(Minecraft mc, ItemStack held, Vec3 eyePos, Vec3 lookTarget) {
        lockedEyePos = eyePos;
        lockedLookTarget = lookTarget;

        double dx = lookTarget.x - eyePos.x;
        double dy = lookTarget.y - eyePos.y;
        double dz = lookTarget.z - eyePos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));

        LocalPlayer lp = mc.player;
        IntegratedServer server = mc.getSingleplayerServer();
        if (lp != null) {
            lp.getInventory().setSelectedSlot(0);
            lp.getInventory().setItem(0, held);
            lp.setNoGravity(true);
            lp.getAbilities().flying = true;
            lp.absSnapTo(eyePos.x, eyePos.y - lp.getEyeHeight(), eyePos.z, yaw, pitch);
            lp.setYHeadRot(yaw);
        }
        if (server != null) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().getFirst();
                sp.getInventory().setSelectedSlot(0);
                sp.getInventory().setItem(0, held.copy());
                sp.setNoGravity(true);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                sp.teleportTo(server.overworld(), eyePos.x, eyePos.y - sp.getEyeHeight(), eyePos.z,
                        Set.of(), yaw, pitch, true);
                sp.lookAt(EntityAnchorArgument.Anchor.EYES, lookTarget);
            });
        }
    }

    private static void requestShot(String filename) {
        pendingCaptureFile = filename;
    }

    private static void transition(Stage next) {
        stage = next;
        stageTicks = 0;
    }

    private static File resolveOutputDir() {
        String prop = System.getenv("FF_SHOWCASE_DIR");
        if (prop == null || prop.isBlank()) {
            prop = System.getProperty("ff.showcase.dir", "docs/screenshots");
        }
        File dir = new File(prop);
        dir.mkdirs();
        return dir;
    }
}
