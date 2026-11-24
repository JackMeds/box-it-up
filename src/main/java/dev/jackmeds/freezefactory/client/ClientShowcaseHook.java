package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SealBox;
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
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Automated showcase &amp; real-game screenshot capture hook (CR-3).
 * <p>
 * Active ONLY when {@code -Dfreezefactory.showcase=true} or {@code FF_SHOWCASE=1}. Never interferes with normal
 * gameplay or {@code smoke-client.sh}. Creates a fresh superflat creative world (surface Y=4), builds bright sunlit
 * manual &amp; silent production demonstrations, and captures 6 native 1280x720 PNGs.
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
        SHOT_1_PREPARE,
        SHOT_1_CAPTURE,
        ACTIVATE_MANUAL,
        WAIT_SAMPLING,
        SHOT_2_PREPARE,
        SHOT_2_CAPTURE,
        WAIT_SEALED,
        SHOT_3_PREPARE,
        SHOT_3_CAPTURE,
        WAIT_SILENT,
        SHOT_4_PREPARE,
        SHOT_4_CAPTURE,
        SHOT_5_OPEN_GUI,
        SHOT_5_CAPTURE,
        SHOT_6_OPEN_INV,
        SHOT_6_CAPTURE,
        WAIT_WRITE,
        DONE
    }

    private static Stage stage = Stage.WAIT_MENU;
    private static int stageTicks;
    private static int totalTicks;
    private static volatile @Nullable String pendingCaptureFile;
    private static volatile boolean captureInFlight;
    private static volatile int capturesCompleted;

    private static BlockPos manualOrigin = BlockPos.ZERO;
    private static BlockPos manualCtrl = BlockPos.ZERO;
    private static BlockPos manualInPort = BlockPos.ZERO;
    private static BlockPos manualOutPort = BlockPos.ZERO;
    private static BlockPos silentClusterFurnace = BlockPos.ZERO;
    private static BlockPos silentSingleFurnace = BlockPos.ZERO;
    private static BlockPos silentIdleFurnace = BlockPos.ZERO;
    private static BlockPos silentExemptFurnace = BlockPos.ZERO;

    private ClientShowcaseHook() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED || stage == Stage.DONE) {
            return;
        }
        totalTicks++;
        if (totalTicks > 4000) {
            LOGGER.error("FF_SHOWCASE timeout at stage {}", stage);
            stage = Stage.DONE;
            Minecraft.getInstance().stop();
            return;
        }
        if (pendingCaptureFile != null || captureInFlight) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        stageTicks++;

        switch (stage) {
            case WAIT_MENU -> handleWaitMenu(mc);
            case CREATE_WORLD -> { /* async load */ }
            case WAIT_INGAME -> handleWaitIngame(mc);
            case SETUP_SCENE -> handleSetupScene(mc);
            case SHOT_1_PREPARE -> {
                if (stageTicks == 1) {
                    // Wide elevated overview showing full manual factory + chunk border + 3D blue/orange arrows
                    selectHotbarAndView(mc, new ItemStack(FFRegistry.CONTROLLER_ITEM.get()),
                            new Vec3(manualOrigin.getX() - 2.2, manualOrigin.getY() + 6.4, manualOrigin.getZ() - 4.0),
                            Vec3.atCenterOf(manualOrigin.offset(6, 1, 4)));
                }
                if (stageTicks >= 45) {
                    requestShot("01_manual_preview.png");
                    transition(Stage.SHOT_1_CAPTURE);
                }
            }
            case SHOT_1_CAPTURE -> transition(Stage.ACTIVATE_MANUAL);
            case ACTIVATE_MANUAL -> handleActivateManual(mc);
            case WAIT_SAMPLING -> handleWaitSampling(mc);
            case SHOT_2_PREPARE -> {
                if (stageTicks == 1) {
                    // Aim directly at manualCtrl from ~3.4 blocks away so Jade triggers cleanly while showing laser plane
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() + 0.5, manualCtrl.getY() + 2.2, manualCtrl.getZ() - 3.2),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 25) {
                    requestShot("02_manual_sampling.png");
                    transition(Stage.SHOT_2_CAPTURE);
                }
            }
            case SHOT_2_CAPTURE -> transition(Stage.WAIT_SEALED);
            case WAIT_SEALED -> handleWaitSealed(mc);
            case SHOT_3_PREPARE -> {
                if (stageTicks == 1) {
                    // Front-north angle within 3.6 blocks of controller: exposes controller, input_port, output_port + Jade 3 lines
                    selectHotbarAndView(mc, ItemStack.EMPTY,
                            new Vec3(manualCtrl.getX() - 1.2, manualCtrl.getY() + 2.1, manualCtrl.getZ() - 3.2),
                            Vec3.atCenterOf(manualCtrl));
                }
                if (stageTicks >= 45) {
                    requestShot("03_manual_sealed_jade.png");
                    transition(Stage.SHOT_3_CAPTURE);
                }
            }
            case SHOT_3_CAPTURE -> transition(Stage.WAIT_SILENT);
            case WAIT_SILENT -> handleWaitSilent(mc);
            case SHOT_4_PREPARE -> {
                if (stageTicks == 1) {
                    // Aim within 3.5 blocks of silentClusterFurnace so Jade shows silent takeover + wrench thermal boxes across L2-B/L2-A/L1/Exempt
                    selectHotbarAndView(mc, new ItemStack(FFRegistry.SEAL_WRENCH.get()),
                            new Vec3(silentClusterFurnace.getX() + 1.8, silentClusterFurnace.getY() + 2.0,
                                    silentClusterFurnace.getZ() - 3.1),
                            Vec3.atCenterOf(silentClusterFurnace));
                }
                if (stageTicks >= 35) {
                    requestShot("04_silent_auto_wrench.png");
                    transition(Stage.SHOT_4_CAPTURE);
                }
            }
            case SHOT_4_CAPTURE -> transition(Stage.SHOT_5_OPEN_GUI);
            case SHOT_5_OPEN_GUI -> handleShot5OpenGui(mc);
            case SHOT_5_CAPTURE -> {
                mc.gui.setScreen(null);
                transition(Stage.SHOT_6_OPEN_INV);
            }
            case SHOT_6_OPEN_INV -> handleShot6OpenInv(mc);
            case SHOT_6_CAPTURE -> {
                mc.gui.setScreen(null);
                transition(Stage.WAIT_WRITE);
            }
            case WAIT_WRITE -> {
                if (capturesCompleted >= 6 || stageTicks >= 80) {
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

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!ENABLED || stage != Stage.SHOT_6_OPEN_INV || stageTicks < 8) {
            return;
        }
        if (event.getScreen() instanceof CreativeModeInventoryScreen creative) {
            // Render Seal Diagnostic Wrench tooltip cleanly above hotbar slot 3 (items 0..3 sit in the bottom hotbar)
            Minecraft mc = Minecraft.getInstance();
            ItemStack wrench = new ItemStack(FFRegistry.SEAL_WRENCH.get());
            int x = creative.getLeftPos() + 68;
            int y = creative.getTopPos() + 114;
            event.getGuiGraphics().setTooltipForNextFrame(mc.font, wrench, x, y);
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
        String worldName = "ff_showcase_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(
                "FF Showcase",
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
        if (stageTicks != 1) {
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        FFConfig.setOverride(FFConfig.Key.PREWARM_TICKS, 40);
        FFConfig.setOverride(FFConfig.Key.WINDOW_TICKS, 80);
        FFConfig.setOverride(FFConfig.Key.MIN_COUNT, 1);
        FFConfig.setOverride(FFConfig.Key.TOLERANCE, 0.35);
        FFConfig.setBooleanOverride(FFConfig.Key.SILENT_ENABLED, true);
        FFConfig.setOverride(FFConfig.Key.SILENT_SCAN_INTERVAL_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.SILENT_IDLE_THRESHOLD_TICKS, 20);
        FFConfig.setOverride(FFConfig.Key.SILENT_ACTIVE_OBSERVE_TICKS, 20);
        FFConfig.setOverride(FFConfig.Key.SILENT_WINDOW_TICKS, 90);
        FFConfig.setOverride(FFConfig.Key.SILENT_MIN_COUNT, 1);
        FFConfig.setOverride(FFConfig.Key.SILENT_L1_PROBE_TICKS, 5);
        FFConfig.setOverride(FFConfig.Key.POLL_TICKS, 10);

        server.execute(() -> {
            ServerLevel overworld = server.overworld();
            overworld.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            overworld.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
            overworld.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            Optional<Holder<WorldClock>> clock = overworld.dimensionType().defaultClock();
            clock.ifPresent(c -> server.clockManager().setTotalTicks(c, 6000L));

            // FLAT_ALL_DIMENSIONS ground surface is Y=4 (bedrock at -64 + 67 sandstone layers)
            int baseY = 4;
            ChunkPos manualChunk = new ChunkPos(2, 2);
            manualOrigin = new BlockPos(manualChunk.getMinBlockX(), baseY, manualChunk.getMinBlockZ());
            buildCleanPlatform(overworld, manualOrigin.offset(-4, -1, -8), manualOrigin.offset(50, -1, 18));
            buildManualBox(overworld, manualOrigin);

            ChunkPos silentChunk = new ChunkPos(4, 2);
            BlockPos silentOrigin = new BlockPos(silentChunk.getMinBlockX(), baseY, silentChunk.getMinBlockZ());
            buildSilentShowcase(overworld, silentOrigin);
        });
        transition(Stage.SHOT_1_PREPARE);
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

    private static void buildManualBox(ServerLevel level, BlockPos o) {
        // Front-north visible box: x 2..9, y 0..3, z 2..6
        // Controller & both ports sit on the north face (z=2) so all 3 cutouts and Jade are clearly visible together!
        manualCtrl = o.offset(5, 1, 2);
        manualInPort = o.offset(2, 3, 2);
        manualOutPort = o.offset(9, 0, 2);

        for (int x = 4; x <= 7; x++) {
            BlockPos fPos = o.offset(x, 1, 4);
            level.setBlock(fPos, Blocks.BLAST_FURNACE.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(fPos) instanceof Container c) {
                c.setItem(0, new ItemStack(Items.RAW_IRON, 32));
                c.setItem(1, new ItemStack(Items.COAL, 32));
            }
            // Top ingredient feed hoppers (y=2,3)
            level.setBlock(o.offset(x, 2, 4), Blocks.HOPPER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);
            level.setBlock(o.offset(x, 3, 4), Blocks.HOPPER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);
            // Bottom extraction hoppers (y=0) pushing east toward collector x=8..9
            level.setBlock(o.offset(x, 0, 4), Blocks.HOPPER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        }
        // Top feed chain from input_port (2,3,2) -> south to (2,3,4) -> east along (3..7,3,4)
        level.setBlock(o.offset(2, 3, 3), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.SOUTH), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(2, 3, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(3, 3, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        for (int x = 4; x <= 6; x++) {
            level.setBlock(o.offset(x, 3, 4), Blocks.HOPPER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        }

        // Bottom output chain from (8,0,4) -> east (9,0,4) -> north (9,0,3) -> output_port (9,0,2)
        level.setBlock(o.offset(8, 0, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(9, 0, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.NORTH), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(9, 0, 3), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.NORTH), Block.UPDATE_CLIENTS);

        // Box corners / shell blocks stay clean; place controller & ports on z=2 north face
        level.setBlock(manualInPort, FFRegistry.INPUT_PORT.get().defaultBlockState()
                .setValue(PortBlock.FACING, Direction.SOUTH), Block.UPDATE_CLIENTS);
        level.setBlock(manualOutPort, FFRegistry.OUTPUT_PORT.get().defaultBlockState()
                .setValue(PortBlock.FACING, Direction.SOUTH), Block.UPDATE_CLIENTS);
        level.setBlock(manualCtrl, FFRegistry.CONTROLLER.get().defaultBlockState(), Block.UPDATE_CLIENTS);

        // External chest feeding input_port from above (2,4,2)
        level.setBlock(o.offset(2, 4, 2), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(2, 5, 2), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(o.offset(2, 5, 2)) instanceof Container c) {
            for (int i = 0; i < 6; i++) {
                c.setItem(i, new ItemStack(Items.RAW_IRON, 64));
            }
        }
        // External chest pulling east out of output_port (10,0,2) -> chest (11,0,2)
        level.setBlock(o.offset(10, 0, 2), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(11, 0, 2), Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void buildSilentShowcase(ServerLevel level, BlockPos o) {
        // 1) L2-B cluster (green): inOreChest(3,3,4)->inOreHopper(3,2,4,DOWN)->BlastFurnace(3,1,4)->outHopper(3,0,4,EAST)->outChest(4,0,4)
        // plus fuel chest(2,2,4)->fuelHopper(2,1,4,EAST)->BlastFurnace(3,1,4)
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

        // 2) L2-A standalone active furnace (green) right beside it
        silentSingleFurnace = o.offset(6, 0, 4);
        level.setBlock(silentSingleFurnace, Blocks.FURNACE.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(silentSingleFurnace) instanceof Container sf) {
            sf.setItem(0, new ItemStack(Items.RAW_IRON, 32));
            sf.setItem(1, new ItemStack(Items.COAL, 32));
        }

        // 3) L1 idle sleeping smoker + hopper (cyan-blue)
        silentIdleFurnace = o.offset(8, 0, 4);
        level.setBlock(silentIdleFurnace, Blocks.SMOKER.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
        level.setBlock(o.offset(9, 0, 4), Blocks.HOPPER.defaultBlockState()
                .setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN), Block.UPDATE_CLIENTS);

        // 4) Wrench-exempt furnace (gold/amber)
        silentExemptFurnace = o.offset(11, 0, 4);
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
            transition(Stage.SHOT_2_PREPARE);
        }
    }

    private static void handleWaitSealed(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        Optional<SealBox> box = FFServices.query().boxByController(server.overworld(), manualCtrl);
        if (box.isPresent() && box.get().state() == SealState.SEALED) {
            transition(Stage.SHOT_3_PREPARE);
        }
    }

    private static void handleWaitSilent(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        if (stageTicks == 1) {
            selectHotbarAndView(mc, new ItemStack(FFRegistry.SEAL_WRENCH.get()),
                    new Vec3(silentClusterFurnace.getX() + 1.8, silentClusterFurnace.getY() + 2.0,
                            silentClusterFurnace.getZ() - 3.1),
                    Vec3.atCenterOf(silentClusterFurnace));
        }
        boolean clusterReady = FFServices.silent().isSilentFrozen(server.overworld(), silentClusterFurnace);
        boolean singleReady = FFServices.silent().isSilentFrozen(server.overworld(), silentSingleFurnace);
        boolean idleReady = FFServices.silent().isSilentFrozen(server.overworld(), silentIdleFurnace);
        if ((clusterReady && singleReady && idleReady) || stageTicks >= 320) {
            transition(Stage.SHOT_4_PREPARE);
        }
    }

    private static void handleShot5OpenGui(Minecraft mc) {
        if (stageTicks == 1) {
            selectHotbarAndView(mc, ItemStack.EMPTY,
                    new Vec3(silentSingleFurnace.getX() + 0.5, silentSingleFurnace.getY() + 0.5,
                            silentSingleFurnace.getZ() - 1.5),
                    Vec3.atCenterOf(silentSingleFurnace));
        } else if (stageTicks == 10 && mc.player != null && mc.gameMode != null) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(silentSingleFurnace), Direction.NORTH,
                    silentSingleFurnace, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        } else if (mc.gui.screen() instanceof AbstractFurnaceScreen<?> && stageTicks >= 24) {
            requestShot("05_silent_wake_gui.png");
            transition(Stage.SHOT_5_CAPTURE);
        }
    }

    private static void handleShot6OpenInv(Minecraft mc) {
        if (stageTicks == 1 && mc.player != null) {
            mc.player.getInventory().setItem(0, new ItemStack(FFRegistry.CONTROLLER_ITEM.get()));
            mc.player.getInventory().setItem(1, new ItemStack(FFRegistry.INPUT_PORT_ITEM.get()));
            mc.player.getInventory().setItem(2, new ItemStack(FFRegistry.OUTPUT_PORT_ITEM.get()));
            mc.player.getInventory().setItem(3, new ItemStack(FFRegistry.SEAL_WRENCH.get()));
            mc.gui.setScreen(new InventoryScreen(mc.player));
        } else if (mc.gui.screen() instanceof CreativeModeInventoryScreen && stageTicks >= 12) {
            requestShot("06_items_tooltip.png");
            transition(Stage.SHOT_6_CAPTURE);
        }
    }

    private static void selectHotbarAndView(Minecraft mc, ItemStack held, Vec3 eyePos, Vec3 lookTarget) {
        LocalPlayer lp = mc.player;
        IntegratedServer server = mc.getSingleplayerServer();
        if (lp != null) {
            lp.getInventory().setSelectedSlot(0);
            lp.getInventory().setItem(0, held);
        }
        if (server != null) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().getFirst();
                sp.getInventory().setSelectedSlot(0);
                sp.getInventory().setItem(0, held.copy());
                sp.teleportTo(server.overworld(), eyePos.x, eyePos.y - sp.getEyeHeight(), eyePos.z, Set.of(), 0f, 0f, true);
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
