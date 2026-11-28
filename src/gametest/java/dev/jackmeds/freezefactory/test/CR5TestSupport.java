package dev.jackmeds.freezefactory.test;

import com.mojang.authlib.GameProfile;
import dev.jackmeds.freezefactory.api.ChunkSealData;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintExporter;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;
import snownee.jade.api.AccessorImpl;
import snownee.jade.api.BlockAccessor;

/**
 * Shared opaque-box test infrastructure for CR-5 headless GameTests (TEST_INFRA.md §3.3).
 */
public final class CR5TestSupport {
    private CR5TestSupport() {
    }

    public static final Recipe IRON_SMELT_RECIPE = new Recipe(
            Map.of(ItemResource.of(Items.RAW_IRON), 1L),
            Map.of(ItemResource.of(Items.IRON_INGOT), 1L),
            100L);

    public static final Recipe IRON_ORE_RECIPE = new Recipe(
            Map.of(ItemResource.of(Items.IRON_ORE), 1L),
            Map.of(ItemResource.of(Items.IRON_INGOT), 1L),
            100L);

    public record FurnaceChestLine(
            BlockPos controllerPos,
            BlockPos inputPortPos,
            Direction inputOuterSide,
            BlockPos inHopperPos,
            BlockPos furnacePos,
            BlockPos outHopperPos,
            BlockPos chestPos,
            BlockPos outputPortPos,
            Direction outputOuterSide,
            SealBox box) {
    }

    public record MinimalBox(
            BlockPos controllerPos,
            BlockPos inputPortPos,
            BlockPos outputPortPos,
            SealBox box) {
    }

    public record CommandOutcome(boolean callbackSuccess, int returnValue) {
        public boolean success() {
            return callbackSuccess && returnValue > 0;
        }
    }

    public record DecodedAssemblerJade(
            AssemblerBlockEntity.Mode mode,
            boolean hasBlueprint,
            String blueprintLabel,
            long suppliedCount,
            long requiredCount,
            boolean bomReady,
            boolean hasBoxedOutput,
            List<ResourceCount> missing) {
    }

    /**
     * Builds a 3x4x3 furnace + hopper + chest line completely inside {@code arena}:
     * controller (2,1,2), input_port (3,4,3) DOWN -> in_hopper (3,3,3) DOWN -> furnace (3,2,3) ->
     * out_hopper (3,1,3) EAST -> chest (4,1,3); output_port (4,1,4) NORTH.
     */
    public static FurnaceChestLine buildFurnaceChestLine(SingleChunkArena arena) {
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(3, 4, 3);
        BlockPos inHopperPos = arena.pos(3, 3, 3);
        BlockPos furnacePos = arena.pos(3, 2, 3);
        BlockPos outHopperPos = arena.pos(3, 1, 3);
        BlockPos chestPos = arena.pos(4, 1, 3);
        BlockPos outputPortPos = arena.pos(4, 1, 4);

        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.DOWN);
        arena.placeHopper(inHopperPos, Direction.DOWN);
        arena.setBlock(furnacePos, Blocks.FURNACE);
        arena.placeHopper(outHopperPos, Direction.EAST);
        arena.setBlock(chestPos, Blocks.CHEST);
        arena.placePort(outputPortPos, false, Direction.NORTH);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        return new FurnaceChestLine(
                controllerPos,
                inputPortPos,
                Direction.UP,
                inHopperPos,
                furnacePos,
                outHopperPos,
                chestPos,
                outputPortPos,
                Direction.SOUTH,
                box);
    }

    /** Builds the smallest valid 1x1x3 box: controller (dx,dy,dz), input_port (dx,dy,dz+1), output_port (dx,dy,dz+2). */
    public static MinimalBox buildMinimal1x1x3(SingleChunkArena arena, int dx, int dy, int dz) {
        BlockPos ctrl = arena.pos(dx, dy, dz);
        BlockPos inPort = arena.pos(dx, dy, dz + 1);
        BlockPos outPort = arena.pos(dx, dy, dz + 2);
        arena.setBlock(ctrl, FFRegistry.CONTROLLER.get());
        arena.placePort(inPort, true, Direction.SOUTH);
        arena.placePort(outPort, false, Direction.NORTH);
        return new MinimalBox(ctrl, inPort, outPort, SealBox.fromThreePoints(ctrl, inPort, outPort));
    }

    /** Seals the controller immediately via {@link ControllerBlockEntity#sealForBenchmark}. */
    public static ControllerBlockEntity sealController(
            GameTestHelper helper,
            ServerLevel level,
            BlockPos controllerPos,
            Recipe recipe) {
        ControllerBlockEntity ctrl = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        helper.assertTrue(ctrl != null, "Missing ControllerBlockEntity at " + controllerPos);
        boolean ok = ctrl.sealForBenchmark(level, recipe);
        helper.assertTrue(ok, "sealForBenchmark failed at " + controllerPos);
        return ctrl;
    }

    /**
     * Capturing {@link ServerPlayer} subclass that records both chat and overlay ({@code sendOverlayMessage} delegates
     * to {@code sendSystemMessage(msg, true)} in MC 26.3) without requiring a live {@code connection}.
     */
    public static ServerPlayer makeCapturingServerPlayer(
            GameTestHelper helper,
            GameType gameType,
            List<Component> capturedMessages) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(
                level.getServer(),
                level,
                new GameProfile(UUID.randomUUID(), "cr5-test-player"),
                ClientInformation.createDefault()) {
            @Override
            public GameType gameMode() {
                return gameType;
            }

            @Override
            public boolean isClientAuthoritative() {
                return false;
            }

            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
                if (capturedMessages != null) {
                    capturedMessages.add(message);
                }
            }
        };
        gameType.updatePlayerAbilities(player.getAbilities());
        return player;
    }

    public static void enableSilentFast() {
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

    public static void useBlockAt(GameTestHelper helper, BlockPos absolutePos, Player player) {
        useBlockAt(helper, absolutePos, player, InteractionHand.MAIN_HAND);
    }

    public static void useBlockAt(GameTestHelper helper, BlockPos absolutePos, Player player, InteractionHand hand) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.NORTH, absolutePos, true);
        useBlockWithHit(helper, absolutePos, player, hit, hand);
    }

    public static void useBlockTopFace(GameTestHelper helper, BlockPos absolutePos, Player player) {
        useBlockTopFace(helper, absolutePos, player, InteractionHand.MAIN_HAND);
    }

    public static void useBlockTopFace(GameTestHelper helper, BlockPos absolutePos, Player player, InteractionHand hand) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);
        useBlockWithHit(helper, absolutePos, player, hit, hand);
    }

    /**
     * Mirrors {@code ServerPlayerGameMode.useItemOn} 1:1 ({@code CommonHooks.onRightClickBlock},
     * {@code onItemUseFirst}, {@code suppressUsingBlock}, {@code TryEmptyHandInteraction} main-hand guard,
     * Creative stack count preservation, and {@code heldItemTransformedTo} handling).
     */
    public static void useBlockWithHit(
            GameTestHelper helper,
            BlockPos absolutePos,
            Player player,
            BlockHitResult hitResult,
            InteractionHand hand) {
        ServerLevel level = helper.getLevel();
        BlockState blockState = level.getBlockState(absolutePos);
        if (!blockState.getBlock().isEnabled(level.enabledFeatures())) {
            return;
        }

        PlayerInteractEvent.RightClickBlock event = CommonHooks.onRightClickBlock(player, hand, absolutePos, hitResult);
        if (event.isCanceled()) {
            return;
        }

        ItemStack held = player.getItemInHand(hand);
        UseOnContext context = new UseOnContext(player, hand, hitResult);
        if (event.getUseItem() != TriState.FALSE) {
            InteractionResult firstResult = held.onItemUseFirst(context);
            if (firstResult != InteractionResult.PASS) {
                return;
            }
        }

        boolean haveSomethingInOurHands = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
        boolean suppressUsingBlock = (player.isSecondaryUseActive() && haveSomethingInOurHands)
                && !(player.getMainHandItem().doesSneakBypassUse(level, absolutePos, player)
                        && player.getOffhandItem().doesSneakBypassUse(level, absolutePos, player));
        if (event.getUseBlock().isTrue() || (event.getUseBlock().isDefault() && !suppressUsingBlock)) {
            InteractionResult itemInteractionResult = blockState.useItemOn(
                    player.getItemInHand(hand), level, player, hand, hitResult);
            if (itemInteractionResult.consumesAction()) {
                return;
            }
            if (itemInteractionResult instanceof InteractionResult.TryEmptyHandInteraction
                    && hand == InteractionHand.MAIN_HAND
                    && blockState.useWithoutItem(level, player, hitResult).consumesAction()) {
                return;
            }
        }

        ItemStack currentHeld = player.getItemInHand(hand);
        if (event.getUseItem().isTrue() || (!currentHeld.isEmpty() && !player.getCooldowns().isOnCooldown(currentHeld))) {
            if (event.getUseItem().isFalse()) {
                return;
            }
            if (player.hasInfiniteMaterials()) {
                int count = currentHeld.getCount();
                currentHeld.useOn(context);
                currentHeld.setCount(count);
            } else {
                InteractionResult useResult = currentHeld.useOn(context);
                if (useResult instanceof InteractionResult.Success success) {
                    ItemStack transformed = success.heldItemTransformedTo();
                    if (transformed != null && transformed != currentHeld) {
                        player.setItemInHand(hand, transformed);
                    }
                }
            }
        }
    }

    public static ItemStack captureBlueprintInHand(
            GameTestHelper helper,
            BlockPos controllerPos,
            Player player) {
        ItemStack blank = new ItemStack(FFRegistry.BLUEPRINT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, blank);
        useBlockAt(helper, controllerPos, player);
        ItemStack held = player.getMainHandItem();
        helper.assertTrue(BlueprintItem.isImprinted(held), "Expected held blueprint to become imprinted");
        return held;
    }

    public static ItemStack packFactoryInHand(
            GameTestHelper helper,
            BlockPos controllerPos,
            Player player) {
        ItemStack emptyBox = new ItemStack(FFRegistry.PACKAGED_FACTORY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, emptyBox);
        useBlockAt(helper, controllerPos, player);
        ItemStack held = player.getMainHandItem();
        helper.assertTrue(PackagedFactoryItem.isBoxed(held), "Expected held packaged_factory to become boxed");
        return held;
    }

    /** Manually builds blocks from {@code data} rotated by {@code rotation} around {@code worldMin}. */
    public static void buildFromBlueprintData(
            ServerLevel level,
            FactoryBlueprintData data,
            BlockPos worldMin,
            Rotation rotation) {
        BlockPos size = data.size();
        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    BlockState canonical = data.stateAt(x, y, z);
                    BlockPos targetPos = worldMin.offset(
                            FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rotation));
                    BlockState placed = rotation == Rotation.NONE
                            ? canonical
                            : canonical.rotate(level, targetPos, rotation);
                    level.setBlock(targetPos, placed, Block.UPDATE_ALL);
                }
            }
        }
    }

    public static void setBlockEntityCustomName(
            ServerLevel level,
            BlockPos pos,
            Item blockItem,
            String customName) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            throw new IllegalStateException("Missing BlockEntity at " + pos);
        }
        ItemStack named = new ItemStack(blockItem);
        named.set(DataComponents.CUSTOM_NAME, Component.literal(customName));
        be.applyComponentsFromItemStack(named);
        be.setChanged();
    }

    public static void setItemCustomName(ItemStack stack, String name) {
        stack.applyComponents(DataComponentPatch.builder()
                .set(DataComponents.CUSTOM_NAME, Component.literal(name))
                .build());
    }

    public static CommandOutcome runCommand(
            MinecraftServer server,
            CommandSourceStack source,
            String command) {
        AtomicBoolean ok = new AtomicBoolean(false);
        AtomicInteger val = new AtomicInteger(0);
        CommandResultCallback cb = (success, returnValue) -> {
            ok.set(success);
            val.set(returnValue);
        };
        server.getCommands().performPrefixedCommand(source.withCallback(cb), command);
        return new CommandOutcome(ok.get(), val.get());
    }

    public static IPayloadContext createPayloadContext(ServerPlayer player) {
        return (IPayloadContext) Proxy.newProxyInstance(
                IPayloadContext.class.getClassLoader(),
                new Class<?>[]{IPayloadContext.class},
                (proxy, method, args) -> "player".equals(method.getName()) ? player : null);
    }

    public static BlockAccessor createJadeBlockAccessor(
            ServerLevel level,
            Player player,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity,
            @Nullable CompoundTag serverData,
            boolean showDetails) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        return new TestJadeBlockAccessor(level, player, pos, state, blockEntity, serverData, hit, showDetails);
    }

    private static final class TestJadeBlockAccessor extends AccessorImpl<BlockHitResult> implements BlockAccessor {
        private final BlockPos pos;
        private final BlockState state;
        private final @Nullable BlockEntity blockEntity;

        TestJadeBlockAccessor(
                ServerLevel level,
                Player player,
                BlockPos pos,
                BlockState state,
                @Nullable BlockEntity blockEntity,
                @Nullable CompoundTag serverData,
                BlockHitResult hit,
                boolean showDetails) {
            super(level, player, serverData, () -> hit, true, showDetails);
            this.pos = pos.immutable();
            this.state = state;
            this.blockEntity = blockEntity;
        }

        @Override
        public Block getBlock() {
            return state.getBlock();
        }

        @Override
        public BlockState getBlockState() {
            return state;
        }

        @Override
        public @Nullable BlockEntity getBlockEntity() {
            return blockEntity;
        }

        @Override
        public BlockPos getPosition() {
            return pos;
        }

        @Override
        public Direction getSide() {
            return getHitResult().getDirection();
        }

        @Override
        public ItemStack getPickedResult() {
            return new ItemStack(state.getBlock());
        }

        @Override
        public boolean verifyData(CompoundTag data) {
            return true;
        }

        @Override
        public @Nullable Object getTarget() {
            return blockEntity;
        }
    }

    public static DecodedAssemblerJade decodeAssemblerJade(RegistryAccess registries, Tag rawTag) {
        if (!(rawTag instanceof ByteArrayTag byteArrayTag)) {
            throw new AssertionError("Expected ByteArrayTag for ff_assembler, got " + rawTag);
        }
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(byteArrayTag.getAsByteArray()), registries);
        try {
            int modeIdx = ByteBufCodecs.VAR_INT.decode(buf);
            AssemblerBlockEntity.Mode[] modes = AssemblerBlockEntity.Mode.values();
            AssemblerBlockEntity.Mode mode = modes[Math.clamp(modeIdx, 0, modes.length - 1)];
            boolean hasBp = ByteBufCodecs.BOOL.decode(buf);
            String bpLabel = ByteBufCodecs.STRING_UTF8.decode(buf);
            long supplied = ByteBufCodecs.VAR_LONG.decode(buf);
            long required = ByteBufCodecs.VAR_LONG.decode(buf);
            boolean bomReady = ByteBufCodecs.BOOL.decode(buf);
            boolean hasOut = ByteBufCodecs.BOOL.decode(buf);
            List<ResourceCount> missing = ResourceCount.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            return new DecodedAssemblerJade(mode, hasBp, bpLabel, supplied, required, bomReady, hasOut, missing);
        } finally {
            buf.release();
        }
    }

    public static boolean containsTranslatableKey(List<Component> messages, String expectedKey) {
        for (Component c : messages) {
            if (containsTranslatableKey(c, expectedKey)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasDirectTranslatableKey(List<Component> messages, String expectedKey) {
        for (Component c : messages) {
            if (c.getContents() instanceof TranslatableContents tc && expectedKey.equals(tc.getKey())) {
                return true;
            }
        }
        return false;
    }

    public static void onTestFinish(GameTestHelper helper, Runnable cleanup) {
        AtomicBoolean ran = new AtomicBoolean(false);
        Runnable once = () -> {
            if (ran.compareAndSet(false, true)) {
                try {
                    cleanup.run();
                } catch (RuntimeException ignored) {
                }
            }
        };
        helper.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo testInfo) {
            }

            @Override
            public void testPassed(GameTestInfo testInfo, GameTestRunner runner) {
                once.run();
            }

            @Override
            public void testFailed(GameTestInfo testInfo, GameTestRunner runner) {
                once.run();
            }

            @Override
            public void testAddedForRerun(GameTestInfo original, GameTestInfo copy, GameTestRunner runner) {
                copy.addListener(this);
            }
        });
    }

    public static boolean containsTranslatableKey(Component component, String expectedKey) {
        if (component.getContents() instanceof TranslatableContents tc) {
            if (expectedKey.equals(tc.getKey())) {
                return true;
            }
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component argComp && containsTranslatableKey(argComp, expectedKey)) {
                    return true;
                }
            }
        }
        for (Component sibling : component.getSiblings()) {
            if (containsTranslatableKey(sibling, expectedKey)) {
                return true;
            }
        }
        return false;
    }

    public static void collectTranslatableKeys(Component component, List<String> out) {
        if (component.getContents() instanceof TranslatableContents tc) {
            out.add(tc.getKey());
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component argComp) {
                    collectTranslatableKeys(argComp, out);
                }
            }
        }
        for (Component sibling : component.getSiblings()) {
            collectTranslatableKeys(sibling, out);
        }
    }

    private static final int ADJACENT_BAND_Z = 1_000_000;
    private static final int ADJACENT_CHUNK_STRIDE = 5; // >= 5 keeps 5x5 prepareEntityTickingChunk rings disjoint
    private static final AtomicInteger ADJACENT_CHUNK_SEQ = new AtomicInteger(0);

    public static ChunkPos allocateAdjacentSingleChunk(
            GameTestHelper helper,
            ServerLevel level,
            ChunkPos primary) {
        int seq = ADJACENT_CHUNK_SEQ.getAndIncrement();
        int adjZ = primary.z() > -990_000
                ? -ADJACENT_BAND_Z - seq * ADJACENT_CHUNK_STRIDE
                : ADJACENT_BAND_Z + seq * ADJACENT_CHUNK_STRIDE;
        ChunkPos adj = new ChunkPos(primary.x(), adjZ);
        helper.assertTrue(level.getWorldBorder().isWithinBounds(adj),
                "Allocated chunk " + adj + " outside world border");

        level.setChunkForced(adj.x(), adj.z(), true);
        level.getServer().managedBlock(() ->
                level.shouldTickBlocksAt(adj.pack())
                && level.getChunkSource().isPositionTicking(adj.pack())
                && level.isPositionEntityTicking(adj.getWorldPosition()));
        level.waitForEntities(adj, 0);
        if (!level.areEntitiesActuallyLoadedAndTicking(adj) || !level.shouldTickBlocksAt(adj.pack())) {
            helper.fail("Allocated chunk " + adj + " failed to reach block/entity ticking readiness");
        }

        int baseY = helper.absolutePos(BlockPos.ZERO).getY();
        clearChunkColumn(level, adj, Math.max(level.getMinY() + 1, baseY - 6),
                Math.min(level.getMaxY() - 1, baseY + 10));
        SealDataAccess.write(level.getChunk(adj.x(), adj.z()), ChunkSealData.EMPTY);
        return adj;
    }

    public static void cleanupAdjacentChunk(ServerLevel level, ChunkPos adj, int minY, int maxY) {
        clearChunkColumn(level, adj, minY, maxY);
        SealDataAccess.write(level.getChunk(adj.x(), adj.z()), ChunkSealData.EMPTY);
        level.setChunkForced(adj.x(), adj.z(), false);
    }

    public static void clearChunkColumn(ServerLevel level, ChunkPos chunkPos, int minY, int maxY) {
        int minX = chunkPos.getMinBlockX();
        int maxX = chunkPos.getMaxBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int maxZ = chunkPos.getMaxBlockZ();
        for (BlockPos p : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (!level.getBlockState(p).isAir()) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        AABB box = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) {
            e.discard();
        }
    }

    public static void cleanupBox(ServerLevel level, BlockPos controllerPos) {
        FFServices.control().ifPresent(c -> {
            c.unfreeze(level, controllerPos);
            c.deisolate(level, controllerPos);
        });
        SealDataAccess.remove(level, controllerPos);
    }

    public static void cleanupExports(String... safeIds) {
        Path dir = BlueprintExporter.exportDirectory();
        for (String id : safeIds) {
            try {
                Files.deleteIfExists(dir.resolve(id + ".json"));
            } catch (IOException ignored) {
            }
        }
    }

    public static void deleteDirectoryRecursively(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    /**
     * Manages a temporary datapack directory under {@code world/datapacks/<packName>} with automatic reload and
     * restoration on {@link #close()}.
     */
    public static final class TempDatapack implements AutoCloseable {
        private final MinecraftServer server;
        private final Path packDir;
        private final String packId;
        private final List<String> originalSelected;

        private TempDatapack(MinecraftServer server, Path packDir, String packId, List<String> originalSelected) {
            this.server = server;
            this.packDir = packDir;
            this.packId = packId;
            this.originalSelected = originalSelected;
        }

        public static TempDatapack install(MinecraftServer server, String packName, Map<String, String> relativeFiles) {
            Path datapackRoot = server.getWorldPath(LevelResource.DATAPACK_DIR);
            Path packDir = datapackRoot.resolve(packName);
            deleteDirectoryRecursively(packDir);

            PackFormat fmt = SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA);
            int major = fmt.major();
            String mcmeta = """
                    {
                      "pack": {
                        "description": "CR5 Temp Test Pack",
                        "min_format": [%d, 0],
                        "max_format": [%d, 999]
                      }
                    }
                    """.formatted(major, major);

            List<String> original = List.copyOf(server.getPackRepository().getSelectedIds());
            try {
                Files.createDirectories(packDir);
                Files.writeString(packDir.resolve("pack.mcmeta"), mcmeta, StandardCharsets.UTF_8);
                for (Map.Entry<String, String> e : relativeFiles.entrySet()) {
                    Path target = packDir.resolve(e.getKey());
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, e.getValue(), StandardCharsets.UTF_8);
                }
            } catch (IOException ex) {
                deleteDirectoryRecursively(packDir);
                throw new RuntimeException("Failed to create temp datapack " + packName, ex);
            }

            String packId = "file/" + packName;
            PackRepository repo = server.getPackRepository();
            repo.reload();
            Set<String> selected = new LinkedHashSet<>(original);
            selected.add(packId);
            server.reloadResources(selected).join();
            return new TempDatapack(server, packDir, packId, original);
        }

        public void updateFilesAndReload(Map<String, String> relativeFiles, Collection<String> deleteRelativePaths) {
            try {
                for (String del : deleteRelativePaths) {
                    Files.deleteIfExists(packDir.resolve(del));
                }
                for (Map.Entry<String, String> e : relativeFiles.entrySet()) {
                    Path target = packDir.resolve(e.getKey());
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, e.getValue(), StandardCharsets.UTF_8);
                }
            } catch (IOException ex) {
                throw new RuntimeException("Failed to update temp datapack", ex);
            }
            PackRepository repo = server.getPackRepository();
            repo.reload();
            Set<String> selected = new LinkedHashSet<>(originalSelected);
            selected.add(packId);
            server.reloadResources(selected).join();
        }

        @Override
        public void close() {
            deleteDirectoryRecursively(packDir);
            PackRepository repo = server.getPackRepository();
            repo.reload();
            server.reloadResources(originalSelected).join();
        }
    }

    /** Finds a {@link ChunkPos} whose entire 16x16 footprint lies inside {@code bounds}. */
    public static ChunkPos findFullChunkInsideBounds(GameTestHelper helper, BoundingBox bounds) {
        int minCx = bounds.minX() >> 4;
        int maxCx = bounds.maxX() >> 4;
        int minCz = bounds.minZ() >> 4;
        int maxCz = bounds.maxZ() >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                ChunkPos candidate = new ChunkPos(cx, cz);
                if (candidate.getMinBlockX() >= bounds.minX()
                        && candidate.getMaxBlockX() <= bounds.maxX()
                        && candidate.getMinBlockZ() >= bounds.minZ()
                        && candidate.getMaxBlockZ() <= bounds.maxZ()) {
                    return candidate;
                }
            }
        }
        helper.fail("No full 16x16 chunk fits inside test bounds " + bounds);
        throw new IllegalStateException("Unreachable");
    }

    public static void stockFurnace(ServerLevel level, BlockPos pos, Item inputItem, int inputCount, Item fuelItem, int fuelCount) {
        FurnaceBlockEntity furnace = (FurnaceBlockEntity) level.getBlockEntity(pos);
        if (furnace == null) {
            throw new IllegalStateException("Missing FurnaceBlockEntity at " + pos);
        }
        if (inputCount > 0) {
            furnace.setItem(0, new ItemStack(inputItem, inputCount));
        }
        if (fuelCount > 0) {
            furnace.setItem(1, new ItemStack(fuelItem, fuelCount));
        }
        furnace.setChanged();
    }

    public static void stockChest(ServerLevel level, BlockPos pos, int slot, ItemStack stack) {
        ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(pos);
        if (chest == null) {
            throw new IllegalStateException("Missing ChestBlockEntity at " + pos);
        }
        chest.setItem(slot, stack);
        chest.setChanged();
    }

    public static List<String> recipeOutputNames(ItemStack blueprint) {
        FactoryBlueprintData data = BlueprintItem.getBlueprintData(blueprint);
        if (data == null) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        data.bom().forEach(rc -> names.add(rc.resource().getItem().toString()));
        return names;
    }
}
