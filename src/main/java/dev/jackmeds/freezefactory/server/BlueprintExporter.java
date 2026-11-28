package dev.jackmeds.freezefactory.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.loading.FMLPaths;
import org.jspecify.annotations.Nullable;

/**
 * Server-side exporter for {@code /biu blueprint export <id>} and {@code /freezefactory blueprint export <id>} (CR-5, R3.3).
 * Resolves `(a)` targeted or nearby SEALED controller -> `(b)` held imprinted blueprint -> `(c)` loaded datapack
 * multiblock definition, and writes pretty-printed JSON to {@code config/freezefactory/exported_blueprints/<id>.json}.
 */
public final class BlueprintExporter {
    public static final Pattern SAFE_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}$");
    private static final String SYMBOL_POOL =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*+-=~?_";
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public record ExportResult(boolean success, String displayPath, String errorMessage) {
        public static ExportResult ok(String displayPath) {
            return new ExportResult(true, displayPath, "");
        }

        public static ExportResult fail(String errorMessage) {
            return new ExportResult(false, "", errorMessage == null ? "unknown error" : errorMessage);
        }
    }

    private BlueprintExporter() {
    }

    public static Optional<String> sanitizeExportId(@Nullable String rawId) {
        if (rawId == null) {
            return Optional.empty();
        }
        String trimmed = rawId.trim();
        if (trimmed.isEmpty() || trimmed.contains("..") || trimmed.indexOf('\0') >= 0) {
            return Optional.empty();
        }
        if (!SAFE_ID_PATTERN.matcher(trimmed).matches()) {
            return Optional.empty();
        }
        return Optional.of(trimmed.toLowerCase(Locale.ROOT));
    }

    public static Path exportDirectory() {
        return FMLPaths.CONFIGDIR.get()
                .resolve(FFLang.MODID)
                .resolve("exported_blueprints")
                .toAbsolutePath()
                .normalize();
    }

    public static Path resolveExportFile(String safeId) {
        String normalized = sanitizeExportId(safeId).orElseThrow(() ->
                new IllegalArgumentException("Unsafe export id: " + safeId));
        if (!normalized.equals(safeId)) {
            throw new IllegalArgumentException("Export id must be normalized lowercase safe id: " + safeId);
        }
        Path dir = exportDirectory();
        Path file = dir.resolve(normalized + ".json").toAbsolutePath().normalize();
        if (!file.startsWith(dir) || !dir.equals(file.getParent())) {
            throw new IllegalArgumentException("Export path escaped target directory: " + file);
        }
        return file;
    }

    public static Optional<MultiblockDefinition> resolveForExport(CommandSourceStack source, String safeId) {
        Objects.requireNonNull(source, "source");
        ServerLevel level = source.getLevel();
        ServerPlayer player = source.getPlayer();

        // (a) Targeted or nearby SEALED controller
        Optional<SealBox> sealedBox = findTargetSealedBox(level, source, player);
        if (sealedBox.isPresent()) {
            Optional<MultiblockDefinition> fromSealed = fromSealedBox(level, sealedBox.get(), safeId);
            if (fromSealed.isPresent()) {
                return fromSealed;
            }
        }

        // (b) Held imprinted BlueprintItem
        if (player != null) {
            for (ItemStack held : List.of(player.getMainHandItem(), player.getOffhandItem())) {
                if (!held.isEmpty() && held.getItem() instanceof BlueprintItem && BlueprintItem.isImprinted(held)) {
                    FactoryBlueprintData data = BlueprintItem.getBlueprintData(held);
                    if (data != null) {
                        Optional<MultiblockDefinition> fromData = fromBlueprintData(data, safeId);
                        if (fromData.isPresent()) {
                            return fromData;
                        }
                    }
                    Identifier presetId = BlueprintItem.getBlueprintId(held);
                    if (presetId != null) {
                        Optional<MultiblockDefinition> preset = FFServices.multiblocks()
                                .flatMap(ms -> ms.getDefinition(source.getServer(), presetId));
                        if (preset.isPresent()) {
                            return preset;
                        }
                    }
                }
            }
        }

        // (c) Loaded datapack/KubeJS multiblock definition
        if (FFServices.multiblocks().isPresent()) {
            var service = FFServices.multiblocks().get();
            Identifier exactId = Identifier.fromNamespaceAndPath(FFLang.MODID, safeId);
            Optional<MultiblockDefinition> exact = service.getDefinition(source.getServer(), exactId);
            if (exact.isPresent()) {
                return exact;
            }
            for (Map.Entry<Identifier, MultiblockDefinition> entry : service.getAllDefinitions(source.getServer()).entrySet()) {
                if (entry.getKey().getPath().equals(safeId)) {
                    return Optional.of(entry.getValue());
                }
            }
        }

        return Optional.empty();
    }

    private static Optional<SealBox> findTargetSealedBox(
            ServerLevel level,
            CommandSourceStack source,
            @Nullable ServerPlayer player) {
        if (player != null) {
            HitResult hit = player.pick(Math.max(5.0D, player.blockInteractionRange()), 1.0F, false);
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos hitPos = bhr.getBlockPos();
                Optional<SealBox> byCtrl = SealDataAccess.boxByController(level, hitPos)
                        .filter(b -> b.state() == SealState.SEALED);
                if (byCtrl.isPresent()) {
                    return byCtrl;
                }
                Optional<SealBox> byPos = SealDataAccess.boxAt(level, hitPos)
                        .filter(b -> b.state() == SealState.SEALED);
                if (byPos.isPresent()) {
                    return byPos;
                }
            }
        }
        BlockPos origin = BlockPos.containing(source.getPosition());
        ChunkPos originChunk = ChunkPos.containing(origin);
        SealBox closest = null;
        double bestDistSq = 64.0D;
        for (int cx = originChunk.x() - 1; cx <= originChunk.x() + 1; cx++) {
            for (int cz = originChunk.z() - 1; cz <= originChunk.z() + 1; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (SealBox box : SealDataAccess.get(chunk).boxes()) {
                    if (box.state() != SealState.SEALED) {
                        continue;
                    }
                    double dSq = box.controllerPos().distSqr(origin);
                    if (dSq <= bestDistSq) {
                        bestDistSq = dSq;
                        closest = box;
                    }
                }
            }
        }
        return Optional.ofNullable(closest);
    }

    public static Optional<MultiblockDefinition> fromSealedBox(ServerLevel level, SealBox box, String safeId) {
        List<MultiblockDefinition.MultiRecipeEntry> recipes = List.of();
        boolean allowUnseal = true;
        if (level.getBlockEntity(box.controllerPos()) instanceof ControllerBlockEntity ctrl) {
            allowUnseal = ctrl.isAllowUnsealToBlocks();
            if (!ctrl.getActiveMultiRecipes().isEmpty()) {
                recipes = ctrl.getActiveMultiRecipes();
            } else if (ctrl.getMultiblockId().isPresent()) {
                Optional<MultiblockDefinition> live = FFServices.multiblocks()
                        .flatMap(ms -> ms.getDefinition(level.getServer(), ctrl.getMultiblockId().get()));
                if (live.isPresent()) {
                    recipes = live.get().recipes();
                    allowUnseal = live.get().allowUnsealToBlocks();
                }
            }
        }
        if (recipes.isEmpty() && box.activeRecipe().isPresent()) {
            recipes = List.of(MultiblockDefinition.MultiRecipeEntry.fromItemRecipe(box.activeRecipe().get()));
        }
        if (recipes.isEmpty()) {
            return Optional.empty();
        }
        int sx = box.sizeX();
        int sy = box.sizeY();
        int sz = box.sizeZ();
        PatternBuildResult built = buildPatternFromStates(
                sx, sy, sz,
                (x, y, z) -> level.getBlockState(new BlockPos(box.minX() + x, box.minY() + y, box.minZ() + z)));
        if (built == null) {
            return Optional.empty();
        }
        return Optional.of(new MultiblockDefinition(
                Optional.of(Identifier.fromNamespaceAndPath(FFLang.MODID, safeId)),
                built.pattern(),
                built.key(),
                recipes,
                box.displayStyle(),
                allowUnseal,
                Map.of()));
    }

    public static Optional<MultiblockDefinition> fromBlueprintData(FactoryBlueprintData data, String safeId) {
        BlockPos size = data.size();
        PatternBuildResult built = buildPatternFromStates(
                size.getX(), size.getY(), size.getZ(),
                data::stateAt);
        if (built == null) {
            return Optional.empty();
        }
        return Optional.of(new MultiblockDefinition(
                Optional.of(data.blueprintId().orElseGet(() -> Identifier.fromNamespaceAndPath(FFLang.MODID, safeId))),
                built.pattern(),
                built.key(),
                List.of(MultiblockDefinition.MultiRecipeEntry.fromItemRecipe(data.recipe())),
                data.displayStyle() != null ? data.displayStyle() : SealDisplayStyle.MONOCHROME,
                true,
                Map.of()));
    }

    public static ExportResult exportToFile(
            CommandSourceStack source,
            String safeId,
            MultiblockDefinition definition) {
        Path exportFile;
        try {
            exportFile = resolveExportFile(safeId);
        } catch (IllegalArgumentException ex) {
            return ExportResult.fail(ex.getMessage());
        }
        MultiblockDefinition normalized = definition.id().isPresent()
                ? definition
                : definition.withId(Identifier.fromNamespaceAndPath(FFLang.MODID, safeId));

        DynamicOps<JsonElement> ops = source.getServer() != null
                ? RegistryOps.create(JsonOps.INSTANCE, source.getServer().registryAccess())
                : JsonOps.INSTANCE;
        DataResult<JsonElement> encoded = MultiblockDefinition.CODEC.encodeStart(ops, normalized);
        if (encoded.error().isPresent()) {
            return ExportResult.fail(encoded.error().get().message());
        }
        String json = PRETTY_GSON.toJson(encoded.result().orElseThrow()) + "\n";
        try {
            Files.createDirectories(exportFile.getParent());
            Files.writeString(exportFile, json, StandardCharsets.UTF_8);
            return ExportResult.ok("config/" + FFLang.MODID + "/exported_blueprints/" + safeId + ".json");
        } catch (IOException ex) {
            return ExportResult.fail(ex.getMessage());
        }
    }

    @FunctionalInterface
    private interface StateLookup {
        BlockState at(int x, int y, int z);
    }

    private record PatternBuildResult(
            List<List<String>> pattern,
            Map<Character, MultiblockDefinition.BlockMatcher> key) {
    }

    private static @Nullable PatternBuildResult buildPatternFromStates(
            int sx,
            int sy,
            int sz,
            StateLookup lookup) {
        Map<MultiblockDefinition.BlockMatcher, Character> reverseKey = new LinkedHashMap<>();
        Map<Character, MultiblockDefinition.BlockMatcher> key = new LinkedHashMap<>();
        List<List<String>> layers = new ArrayList<>(sy);
        int nextSymbolIdx = 0;

        for (int y = 0; y < sy; y++) {
            List<String> rows = new ArrayList<>(sz);
            for (int z = 0; z < sz; z++) {
                StringBuilder row = new StringBuilder(sx);
                for (int x = 0; x < sx; x++) {
                    BlockState state = lookup.at(x, y, z);
                    if (state.isAir()) {
                        row.append(' ');
                        continue;
                    }
                    MultiblockDefinition.BlockMatcher matcher = matcherForState(state);
                    Character sym = reverseKey.get(matcher);
                    if (sym == null) {
                        if (nextSymbolIdx >= SYMBOL_POOL.length()) {
                            return null;
                        }
                        sym = SYMBOL_POOL.charAt(nextSymbolIdx++);
                        reverseKey.put(matcher, sym);
                        key.put(sym, matcher);
                    }
                    row.append(sym);
                }
                rows.add(row.toString());
            }
            layers.add(rows);
        }
        return new PatternBuildResult(layers, key);
    }

    private static MultiblockDefinition.BlockMatcher matcherForState(BlockState state) {
        Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        BlockState defaultState = state.getBlock().defaultBlockState();
        StatePropertiesPredicate.Builder predBuilder = StatePropertiesPredicate.Builder.properties();
        boolean hasProps = false;
        for (Property.Value<?> propVal : state.getValues().toList()) {
            Property<?> prop = propVal.property();
            if (prop == BlockStateProperties.LIT
                    || prop == BlockStateProperties.OPEN
                    || prop == BlockStateProperties.TRIGGERED
                    || prop == BlockStateProperties.CRAFTING
                    || prop == BlockStateProperties.POWERED) {
                continue;
            }
            boolean differs = !Objects.equals(propVal.value(), defaultState.getValue(prop));
            boolean isOrientation = prop == BlockStateProperties.FACING
                    || prop == BlockStateProperties.HORIZONTAL_FACING
                    || prop == BlockStateProperties.FACING_HOPPER
                    || prop == BlockStateProperties.AXIS
                    || prop == BlockStateProperties.ORIENTATION
                    || prop == PortBlock.FACING;
            if (differs || isOrientation) {
                predBuilder.hasProperty(prop, propVal.valueName());
                hasProps = true;
            }
        }
        if (!hasProps) {
            return MultiblockDefinition.BlockMatcher.ofBlock(blockId);
        }
        return new MultiblockDefinition.BlockMatcher(Optional.of(blockId), Optional.empty(), predBuilder.build());
    }
}
