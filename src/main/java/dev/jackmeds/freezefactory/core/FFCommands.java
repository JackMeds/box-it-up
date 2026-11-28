package dev.jackmeds.freezefactory.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.jackmeds.freezefactory.api.ChunkSealData;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.SilentQuery;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintExporter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * §1.1 / §2.8.5 operator commands ({@code Commands.LEVEL_GAMEMASTERS}):
 * <ul>
 *   <li>{@code /freezefactory bench <n>} — builds {@code n} standard furnace + hopper production boxes, one per chunk,
 *       next to the executor, for the human MSPT comparison (PLAN §10).</li>
 *   <li>{@code /freezefactory unsealall} — emergency global unseal of every non-INACTIVE box in loaded chunks.</li>
 * </ul>
 */
public final class FFCommands {
    /** Rows of furnaces (furnace z; the fuel line runs at z − 1), furnace x range, in chunk-local coordinates. */
    private static final int[] ROW_Z = {4, 9};
    private static final int FURNACE_MIN_X = 2;
    private static final int FURNACE_MAX_X = 13;
    /** Vertical extent used by a bench box, relative to the base y: floor at −1, output chest at −2, chests up to +6. */
    private static final int CLEAR_HEIGHT = 8;

    private FFCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(buildCommandRoot(FFLang.MODID));
        dispatcher.register(buildCommandRoot("biu"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildCommandRoot(String name) {
        LiteralArgumentBuilder<CommandSourceStack> styleNode = Commands.literal("style");
        for (SealDisplayStyle style : SealDisplayStyle.values()) {
            styleNode.then(Commands.literal(style.getSerializedName())
                    .executes(ctx -> setStyle(ctx, style)));
        }
        return Commands.literal(name)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("bench")
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, 64))
                                .executes(FFCommands::bench)))
                .then(Commands.literal("unsealall")
                        .executes(FFCommands::unsealAll))
                .then(Commands.literal("silent")
                        .then(Commands.literal("status").executes(FFCommands::silentStatus))
                        .then(Commands.literal("wakeall").executes(FFCommands::silentWakeAll)))
                .then(Commands.literal("blueprint")
                        .then(Commands.literal("export")
                                .then(Commands.argument("id", StringArgumentType.greedyString())
                                        .suggests(FFCommands::suggestExportIds)
                                        .executes(FFCommands::exportBlueprint))))
                .then(styleNode);
    }

    // ------------------------------------------------------------------ bench

    private static int bench(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        int requested = IntegerArgumentType.getInteger(context, "n");
        ServerLevel level = source.getLevel();
        BlockPos origin = BlockPos.containing(source.getPosition());
        int baseY = origin.getY();
        if (level.isOutsideBuildHeight(baseY - 2) || level.isOutsideBuildHeight(baseY + CLEAR_HEIGHT)) {
            source.sendFailure(Component.translatable(FFLang.CMD_BENCH_FAILED, "y=" + baseY));
            return 0;
        }
        ChunkPos originChunk = ChunkPos.containing(origin);
        int columns = (int) Math.ceil(Math.sqrt(requested));
        int generated = 0;
        int blockEntities = 0;
        for (int i = 0; i < requested; i++) {
            int cx = originChunk.x() + 1 + (i % columns);
            int cz = originChunk.z() + (i / columns);
            LevelChunk chunk = level.getChunk(cx, cz);
            if (!SealDataAccess.get(chunk).isEmpty()) {
                continue;
            }
            blockEntities += buildBenchBox(level, new ChunkPos(cx, cz), baseY);
            generated++;
        }
        final int done = generated;
        final int bes = blockEntities;
        if (done == 0) {
            source.sendFailure(Component.translatable(FFLang.CMD_BENCH_FAILED, "0/" + requested));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(FFLang.CMD_BENCH_SUCCESS_BES, requested, done, bes), true);
        return done;
    }

    /**
     * One standard production box in a chunk. Layout (chunk-local x/z, y relative to {@code baseY}); the box is the
     * AABB of controller (14,0,10), input_port (14,4,2) and output_port (1,0,2) = x 1..14, y 0..4, z 2..10:
     * <ul>
     *   <li>two rows of 12 furnaces (y=1, z=4 and z=9), preloaded with oak logs (smelted into charcoal, also the
     *       fuel); a feeder hopper above each furnace (top = ingredient) and a fuel hopper on its north side;</li>
     *   <li>ingredient chain (y=3) and fuel chain (y=2) snaking over both rows from the input port; the fuel chain
     *       head pulls from the ingredient chain head;</li>
     *   <li>an extraction hopper under every furnace (y=0) draining west into a collector line (x=1) that ends in the
     *       output port;</li>
     *   <li>outside: three hopper + chest feeders full of oak logs into the input port, one hopper + chest under the
     *       output port.</li>
     * </ul>
     * Returns the number of block entities placed inside the box.
     */
    public static int buildBenchBox(ServerLevel level, ChunkPos chunk, int baseY) {
        Bench b = new Bench(level, chunk.getMinBlockX(), baseY, chunk.getMinBlockZ());
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < CLEAR_HEIGHT; y++) {
                    b.put(x, y, z, Blocks.AIR.defaultBlockState());
                }
                b.put(x, -1, z, Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        int count = 0;
        // furnaces, feeders, fuel hoppers, extraction hoppers
        for (int zf : ROW_Z) {
            for (int x = FURNACE_MIN_X; x <= FURNACE_MAX_X; x++) {
                b.put(x, 1, zf, Blocks.FURNACE.defaultBlockState());
                b.fill(x, 1, zf, 0, 64);
                b.fill(x, 1, zf, 1, 32);
                b.hopper(x, 2, zf, Direction.DOWN);
                b.hopper(x, 1, zf - 1, Direction.SOUTH);
                b.hopper(x, 0, zf, Direction.WEST);
                count += 4;
            }
        }
        // ingredient chain (y=3)
        b.hopper(14, 3, 2, Direction.SOUTH);
        b.hopper(14, 3, 3, Direction.SOUTH);
        b.hopper(14, 3, 4, Direction.WEST);
        count += 3;
        for (int x = FURNACE_MAX_X; x >= FURNACE_MIN_X; x--) {
            b.hopper(x, 3, ROW_Z[0], Direction.WEST);
            count++;
        }
        for (int z = ROW_Z[0]; z < ROW_Z[1]; z++) {
            b.hopper(1, 3, z, Direction.SOUTH);
            count++;
        }
        b.hopper(1, 3, ROW_Z[1], Direction.EAST);
        count++;
        for (int x = FURNACE_MIN_X; x <= FURNACE_MAX_X; x++) {
            b.hopper(x, 3, ROW_Z[1], Direction.EAST);
            count++;
        }
        // fuel chain (y=2), head pulls from the ingredient chain head above it
        b.hopper(14, 2, 2, Direction.SOUTH);
        b.hopper(14, 2, 3, Direction.WEST);
        count += 2;
        for (int x = FURNACE_MAX_X; x >= FURNACE_MIN_X; x--) {
            b.hopper(x, 2, ROW_Z[0] - 1, Direction.WEST);
            count++;
        }
        for (int z = ROW_Z[0] - 1; z < ROW_Z[1] - 1; z++) {
            b.hopper(1, 2, z, Direction.SOUTH);
            count++;
        }
        b.hopper(1, 2, ROW_Z[1] - 1, Direction.EAST);
        count++;
        for (int x = FURNACE_MIN_X; x <= FURNACE_MAX_X; x++) {
            b.hopper(x, 2, ROW_Z[1] - 1, Direction.EAST);
            count++;
        }
        // prime both chain heads so the line starts in steady state
        for (int slot = 0; slot < 5; slot++) {
            b.fill(14, 3, 2, slot, 64);
            b.fill(14, 2, 2, slot, 64);
        }
        // collector (x=1, y=0) into the output port
        for (int z = 3; z <= ROW_Z[1]; z++) {
            b.hopper(1, 0, z, Direction.NORTH);
            count++;
        }
        // control blocks
        b.put(1, 0, 2, FFRegistry.OUTPUT_PORT.get().defaultBlockState().setValue(PortBlock.FACING, Direction.SOUTH));
        b.put(14, 4, 2, FFRegistry.INPUT_PORT.get().defaultBlockState().setValue(PortBlock.FACING, Direction.DOWN));
        b.put(14, 0, 10, FFRegistry.CONTROLLER.get().defaultBlockState());
        count += 3;
        // external supply: three hopper + chest feeders into the input port
        b.hopper(14, 5, 2, Direction.DOWN);
        b.chest(14, 6, 2);
        b.hopper(15, 4, 2, Direction.WEST);
        b.chest(15, 5, 2);
        b.hopper(14, 4, 1, Direction.SOUTH);
        b.chest(14, 5, 1);
        // external collection under the output port
        b.hopper(1, -1, 2, Direction.DOWN);
        b.put(1, -2, 2, Blocks.CHEST.defaultBlockState());
        return count;
    }

    /** Chunk-local block placement helper for {@link #buildBenchBox}. */
    private record Bench(ServerLevel level, int originX, int originY, int originZ) {
        BlockPos at(int x, int y, int z) {
            return new BlockPos(originX + x, originY + y, originZ + z);
        }

        void put(int x, int y, int z, BlockState state) {
            level.setBlock(at(x, y, z), state, Block.UPDATE_CLIENTS);
        }

        void hopper(int x, int y, int z, Direction facing) {
            put(x, y, z, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, facing));
        }

        void chest(int x, int y, int z) {
            put(x, y, z, Blocks.CHEST.defaultBlockState());
            if (level.getBlockEntity(at(x, y, z)) instanceof Container container) {
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    container.setItem(slot, new ItemStack(Items.OAK_LOG, 64));
                }
            }
        }

        void fill(int x, int y, int z, int slot, int count) {
            if (level.getBlockEntity(at(x, y, z)) instanceof Container container && slot < container.getContainerSize()) {
                container.setItem(slot, new ItemStack(Items.OAK_LOG, count));
            }
        }
    }

    // ------------------------------------------------------------------ unsealall

    private static int unsealAll(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Optional<SealControl> control = FFServices.control();
        if (control.isEmpty()) {
            source.sendFailure(Component.translatable(FFLang.CHAT_SERVICE_UNAVAILABLE));
            return 0;
        }
        int unsealed = 0;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            unsealed += unsealLevel(level, control.get());
            FFServices.silent().wakeAll(level);
        }
        final int total = unsealed;
        if (total == 0) {
            source.sendSuccess(() -> Component.translatable(FFLang.CMD_UNSEALALL_NONE), true);
        } else {
            source.sendSuccess(() -> Component.translatable(FFLang.CMD_UNSEALALL_SUCCESS, total), true);
        }
        return total;
    }

    /** Unfreeze → deisolate (state INACTIVE) every non-INACTIVE box of every loaded chunk of {@code level}. */
    static int unsealLevel(ServerLevel level, SealControl control) {
        List<BlockPos> controllers = new ArrayList<>();
        level.getChunkSource().chunkMap.forEachReadyToSendChunk(chunk -> {
            ChunkSealData data = SealDataAccess.get(chunk);
            for (SealBox box : data.boxes()) {
                if (box.state() != SealState.INACTIVE) {
                    controllers.add(box.controllerPos());
                }
            }
        });
        for (BlockPos controllerPos : controllers) {
            control.unfreeze(level, controllerPos);
            control.deisolate(level, controllerPos);
            SealDataAccess.boxByController(level, controllerPos)
                    .filter(b -> b.state() != SealState.INACTIVE)
                    .ifPresent(b -> SealDataAccess.upsert(level, b.withState(SealState.INACTIVE)
                            .withRejectDiagnostic(Optional.empty())));
        }
        return controllers.size();
    }

    // ------------------------------------------------------------------ silent (CR-3)

    private static int silentStatus(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        int l1 = 0, l2Clusters = 0, l2Blocks = 0, exempt = 0;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            SilentQuery.SilentStats st = FFServices.silent().stats(level);
            l1 += st.l1Count();
            l2Clusters += st.l2ClusterCount();
            l2Blocks += st.l2BlockCount();
            exempt += st.exemptCount();
        }
        final int fl1 = l1, fl2c = l2Clusters, fl2b = l2Blocks, fex = exempt;
        source.sendSuccess(() -> Component.translatable(FFLang.CMD_SILENT_STATUS, fl1, fl2c, fl2b, fex), false);
        return fl1 + fl2b;
    }

    private static int silentWakeAll(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        int woken = 0;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            woken += FFServices.silent().wakeAll(level);
        }
        final int total = woken;
        source.sendSuccess(() -> Component.translatable(FFLang.CMD_SILENT_WAKEALL, total), true);
        return total;
    }

    // ------------------------------------------------------------------ display style (CR-4)

    private static int setStyle(CommandContext<CommandSourceStack> context, SealDisplayStyle style) {
        CommandSourceStack source = context.getSource();
        FFConfig.setDisplayStyleOverride(style);
        int updated = 0;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            List<BlockPos> controllers = new ArrayList<>();
            level.getChunkSource().chunkMap.forEachReadyToSendChunk(chunk -> {
                for (SealBox box : SealDataAccess.get(chunk).boxes()) {
                    if (box.displayStyle() != style) {
                        controllers.add(box.controllerPos());
                    }
                }
            });
            for (BlockPos pos : controllers) {
                if (level.getBlockEntity(pos) instanceof ControllerBlockEntity ctrl) {
                    ctrl.setDisplayStyle(level, style);
                    updated++;
                } else {
                    SealDataAccess.boxByController(level, pos)
                            .ifPresent(b -> SealDataAccess.upsert(level, b.withDisplayStyle(style)));
                    updated++;
                }
            }
        }
        final int total = updated;
        source.sendSuccess(() -> Component.translatable(FFLang.CMD_STYLE_APPLIED,
                Component.translatable(style.translationKey()), total), true);
        return Math.max(1, total);
    }

    // ------------------------------------------------------------------ blueprint export (CR-5)

    private static CompletableFuture<Suggestions> suggestExportIds(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        Set<String> suggestions = new LinkedHashSet<>();
        suggestions.add("exported_factory");
        FFServices.multiblocks().ifPresent(service -> service
                .getAllDefinitions(context.getSource().getServer())
                .keySet()
                .forEach(id -> suggestions.add(id.getPath())));
        return SharedSuggestionProvider.suggest(suggestions, builder);
    }

    private static int exportBlueprint(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String rawId = StringArgumentType.getString(context, "id");
        Optional<String> safeIdOpt = BlueprintExporter.sanitizeExportId(rawId);
        if (safeIdOpt.isEmpty()) {
            source.sendFailure(Component.translatable(FFLang.CMD_EXPORT_INVALID_ID, rawId));
            return 0;
        }
        String safeId = safeIdOpt.get();
        Optional<MultiblockDefinition> defOpt = BlueprintExporter.resolveForExport(source, safeId);
        if (defOpt.isEmpty()) {
            source.sendFailure(Component.translatable(FFLang.CMD_EXPORT_NOT_FOUND, safeId));
            return 0;
        }
        BlueprintExporter.ExportResult res = BlueprintExporter.exportToFile(source, safeId, defOpt.get());
        if (!res.success()) {
            source.sendFailure(Component.translatable(FFLang.CMD_EXPORT_FAILED, safeId, res.errorMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(FFLang.CMD_EXPORT_SUCCESS, safeId, res.displayPath()), true);
        return 1;
    }
}
