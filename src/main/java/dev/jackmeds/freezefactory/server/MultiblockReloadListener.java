package dev.jackmeds.freezefactory.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.MultiblockService;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.compat.kubejs.KubeJSBridge;
import dev.jackmeds.freezefactory.network.SyncMultiblocksPayload;
import dev.jackmeds.freezefactory.profiling.MultiRecipeExecutorImpl;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.resource.ListenerKey;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server-side datapack hot-reload listener for {@code data/<ns>/freezefactory/multiblocks/<id>.json} (CR-5, R2.3, R3.1).
 * Uses {@link AddServerReloadListenersEvent#addRetainedListener} with {@link ListenerKey} for per-server atomic
 * reload isolation. During {@link #prepare}/{@link #apply}, only raw {@link JsonElement} trees are captured because
 * {@code PendingTags} and {@code PendingComponents} are not yet bound. Full {@link MultiblockDefinition#CODEC}
 * decoding, {@code #tag} resolution via {@link HolderLookup.RegistryLookup#get(TagKey)},
 * {@link KubeJSBridge#collectOnReload}, and dynamic tag compilation run lazily or on post-bind server events
 * ({@link DefaultDataComponentsBoundEvent}, {@link ServerStartedEvent}, {@link OnDatapackSyncEvent}).
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class MultiblockReloadListener extends SimpleJsonResourceReloadListener<JsonElement> {
    private static final Logger LOGGER = LoggerFactory.getLogger(MultiblockReloadListener.class);
    private static final String DIRECTORY = "freezefactory/multiblocks";

    public static final ListenerKey<MultiblockReloadListener> LISTENER_KEY =
            ListenerKey.create(Identifier.fromNamespaceAndPath(FFLang.MODID, "multiblocks"));

    public static final MultiblockService SERVICE = new ServiceImpl();

    private static final ConcurrentHashMap<Identifier, MultiblockDefinition> DYNAMIC_RAW = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Identifier, CompiledMultiblock> DYNAMIC_COMPILED = new ConcurrentHashMap<>();
    private static volatile HolderLookup.@Nullable RegistryLookup<Block> lastBlockLookup;
    private static volatile @Nullable ReloadableServerResources pendingServerResources;
    private static volatile HolderLookup.@Nullable Provider pendingRegistries;
    private static volatile HolderLookup.@Nullable Provider lastBoundRegistries;
    private static volatile boolean tagsAndComponentsBound = false;
    private static volatile boolean dynamicDirty = false;

    private volatile Map<Identifier, JsonElement> rawJson = Map.of();
    private volatile long rawGeneration = 0L;
    private volatile long compiledGeneration = -1L;
    private volatile boolean compiled = false;
    private volatile Map<Identifier, CompiledMultiblock> loaded = Map.of();

    public MultiblockReloadListener() {
        super(ExtraCodecs.JSON, FileToIdConverter.json(DIRECTORY));
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddServerReloadListenersEvent event) {
        event.addRetainedListener(LISTENER_KEY, new MultiblockReloadListener());
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent.ServerDataLoad event) {
        // Note: TagsUpdatedEvent.ServerDataLoad fires after PendingTags::apply but BEFORE PendingComponents::apply.
        // Record the reload context so DefaultDataComponentsBoundEvent(SERVER_DATA_LOAD) can compile once both are bound.
        pendingServerResources = event.getServerResources();
        pendingRegistries = event.getRegistries();
        dynamicDirty = !DYNAMIC_RAW.isEmpty();
    }

    @SubscribeEvent
    public static void onDefaultDataComponentsBound(DefaultDataComponentsBoundEvent event) {
        if (event.getUpdateCause() != DefaultDataComponentsBoundEvent.UpdateCause.SERVER_DATA_LOAD) {
            return;
        }
        ReloadableServerResources resources = pendingServerResources;
        HolderLookup.Provider registries = pendingRegistries;
        pendingServerResources = null;
        pendingRegistries = null;
        if (registries == null) {
            return;
        }
        tagsAndComponentsBound = true;
        lastBoundRegistries = registries;
        if (resources != null) {
            try {
                MultiblockReloadListener listener = resources.getListener(LISTENER_KEY);
                listener.ensureCompiled(registries);
            } catch (IllegalArgumentException ignored) {
            }
        }
        refreshDynamicTags(registries);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        tagsAndComponentsBound = true;
        lastBoundRegistries = server.registryAccess();
        MultiblockReloadListener listener = getListener(server);
        if (listener != null) {
            listener.ensureCompiled(server.registryAccess());
        }
        refreshDynamicTags(server.registryAccess());
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        MinecraftServer server = event.getPlayerList().getServer();
        if (server != null) {
            tagsAndComponentsBound = true;
            lastBoundRegistries = server.registryAccess();
            MultiblockReloadListener listener = getListener(server);
            if (listener != null) {
                listener.ensureCompiled(server.registryAccess());
            }
            refreshDynamicTags(server.registryAccess());
            Map<Identifier, FactoryBlueprintData> hydratedPresets = new LinkedHashMap<>();
            for (Identifier id : SERVICE.getAllDefinitions(server).keySet()) {
                SERVICE.hydrateBlueprint(server, id).ifPresent(bp -> hydratedPresets.put(id, bp));
            }
            SyncMultiblocksPayload syncPayload = new SyncMultiblocksPayload(hydratedPresets);
            event.getRelevantPlayers().forEach(player -> {
                hydratePlayerInventory(server, player);
                if (player.connection != null && player.connection.hasChannel(SyncMultiblocksPayload.TYPE)) {
                    PacketDistributor.sendToPlayer(player, syncPayload);
                }
            });
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        pendingServerResources = null;
        pendingRegistries = null;
        lastBoundRegistries = null;
        lastBlockLookup = null;
        tagsAndComponentsBound = false;
        dynamicDirty = !DYNAMIC_RAW.isEmpty();
    }

    private static void hydratePlayerInventory(MinecraftServer server, ServerPlayer player) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(FFRegistry.BLUEPRINT.get())) {
                SERVICE.hydrateBlueprintStack(server, stack);
            }
        }
    }

    public static void refreshDynamicTags(HolderLookup.@Nullable Provider registries) {
        HolderLookup.RegistryLookup<Block> blockLookup = registries == null
                ? null
                : registries.lookup(Registries.BLOCK).orElse(null);
        if (blockLookup != null) {
            lastBlockLookup = blockLookup;
        }
        if (!tagsAndComponentsBound || blockLookup == null) {
            dynamicDirty = !DYNAMIC_RAW.isEmpty();
            return;
        }
        for (Map.Entry<Identifier, MultiblockDefinition> entry : DYNAMIC_RAW.entrySet()) {
            DYNAMIC_COMPILED.put(entry.getKey(), compileDefinition(entry.getValue(), blockLookup));
        }
        DYNAMIC_COMPILED.keySet().retainAll(DYNAMIC_RAW.keySet());
        dynamicDirty = false;
    }

    public static @Nullable MultiblockReloadListener getListener(@Nullable MinecraftServer server) {
        if (server == null) {
            return null;
        }
        try {
            return server.getServerResources().managers().getListener(LISTENER_KEY);
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return null;
        }
    }

    @Override
    protected void apply(
            Map<Identifier, JsonElement> preparations,
            ResourceManager resourceManager,
            ProfilerFiller profiler) {
        synchronized (this) {
            this.rawJson = Map.copyOf(preparations);
            this.rawGeneration++;
            this.compiled = false;
            this.loaded = Map.of();
        }
        dynamicDirty = !DYNAMIC_RAW.isEmpty();
    }

    public void ensureCompiled(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        ensureCompiled(server.registryAccess());
    }

    public void ensureCompiled(HolderLookup.Provider registries) {
        Objects.requireNonNull(registries, "registries");
        long targetGen = this.rawGeneration;
        if (this.compiled && this.compiledGeneration == targetGen) {
            return;
        }
        synchronized (this) {
            targetGen = this.rawGeneration;
            if (this.compiled && this.compiledGeneration == targetGen) {
                return;
            }
            Map<Identifier, JsonElement> snapshot = this.rawJson;
            HolderLookup.RegistryLookup<Block> blockLookup = registries.lookupOrThrow(Registries.BLOCK);
            lastBlockLookup = blockLookup;
            lastBoundRegistries = registries;
            tagsAndComponentsBound = true;

            DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
            TreeMap<Identifier, MultiblockDefinition> merged =
                    new TreeMap<>(Comparator.comparing(Identifier::toString));

            List<Map.Entry<Identifier, JsonElement>> sortedEntries = new ArrayList<>(snapshot.entrySet());
            sortedEntries.sort(Map.Entry.comparingByKey(Comparator.comparing(Identifier::toString)));
            for (Map.Entry<Identifier, JsonElement> entry : sortedEntries) {
                Identifier fileId = entry.getKey();
                JsonElement json = entry.getValue();
                try {
                    DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(ops, json);
                    if (parsed.error().isPresent()) {
                        LOGGER.error("[FreezeFactory] Failed to parse multiblock '{}': {}",
                                fileId, parsed.error().get().message());
                        continue;
                    }
                    MultiblockDefinition def = parsed.result().orElseThrow();
                    Identifier resolvedId = def.id().orElse(fileId);
                    MultiblockDefinition normalized = def.id().isPresent() ? def : def.withId(resolvedId);
                    MultiblockDefinition previous = merged.put(resolvedId, normalized);
                    if (previous != null) {
                        LOGGER.warn("[FreezeFactory] Duplicate multiblock id '{}' from '{}' overwrites earlier definition",
                                resolvedId, fileId);
                    }
                } catch (RuntimeException ex) {
                    LOGGER.error("[FreezeFactory] Exception parsing multiblock '{}'", fileId, ex);
                }
            }

            Map<Identifier, MultiblockDefinition> kubeJsDefs = KubeJSBridge.collectOnReload(registries);
            for (Map.Entry<Identifier, MultiblockDefinition> entry : kubeJsDefs.entrySet()) {
                MultiblockDefinition def = entry.getValue();
                Identifier resolvedId = def.id().orElse(entry.getKey());
                merged.put(resolvedId, def.id().isPresent() ? def : def.withId(resolvedId));
            }

            Map<Identifier, CompiledMultiblock> nextCompiled = new LinkedHashMap<>(merged.size());
            for (Map.Entry<Identifier, MultiblockDefinition> entry : merged.entrySet()) {
                nextCompiled.put(entry.getKey(), compileDefinition(entry.getValue(), blockLookup));
            }
            this.loaded = Collections.unmodifiableMap(nextCompiled);
            this.compiledGeneration = targetGen;
            this.compiled = true;
            LOGGER.info("[FreezeFactory] Loaded {} multiblock definition(s)", nextCompiled.size());
        }
    }

    private record ResolvedTag(Set<Block> blockSet, List<Block> sortedBlocks) {
        static final ResolvedTag EMPTY = new ResolvedTag(Set.of(), List.of());
    }

    record CompiledMultiblock(
            MultiblockDefinition definition,
            Map<TagKey<Block>, ResolvedTag> resolvedTags,
            boolean sealable,
            @Nullable BlockPos controllerOffset,
            @Nullable BlockPos inputPortOffset,
            @Nullable BlockPos outputPortOffset) {
    }

    private static CompiledMultiblock compileDefinition(
            MultiblockDefinition def,
            HolderLookup.@Nullable RegistryLookup<Block> blockLookup) {
        Map<TagKey<Block>, ResolvedTag> tags = new HashMap<>();
        for (MultiblockDefinition.BlockMatcher matcher : def.key().values()) {
            matcher.tag().ifPresent(tagKey -> tags.computeIfAbsent(tagKey, k -> resolveTag(k, blockLookup)));
        }

        Block controllerBlock = FFRegistry.CONTROLLER.get();
        Block inputPortBlock = FFRegistry.INPUT_PORT.get();
        Block outputPortBlock = FFRegistry.OUTPUT_PORT.get();

        BlockPos controllerOffset = null;
        BlockPos inputPortOffset = null;
        BlockPos outputPortOffset = null;
        int controllerCount = 0;
        int inputPortCount = 0;
        int outputPortCount = 0;

        BlockPos size = def.size();
        for (int y = 0; y < size.getY(); y++) {
            List<String> layer = def.pattern().get(y);
            for (int z = 0; z < size.getZ(); z++) {
                String row = layer.get(z);
                for (int x = 0; x < size.getX(); x++) {
                    char ch = row.charAt(x);
                    if (ch == ' ' && !def.key().containsKey(' ')) {
                        continue;
                    }
                    MultiblockDefinition.BlockMatcher matcher = def.key().get(ch);
                    if (matcher == null) {
                        continue;
                    }
                    if (matchesBlockIgnoringProps(matcher, controllerBlock, tags)) {
                        controllerCount++;
                        controllerOffset = new BlockPos(x, y, z);
                    }
                    if (matchesBlockIgnoringProps(matcher, inputPortBlock, tags)) {
                        inputPortCount++;
                        inputPortOffset = new BlockPos(x, y, z);
                    }
                    if (matchesBlockIgnoringProps(matcher, outputPortBlock, tags)) {
                        outputPortCount++;
                        outputPortOffset = new BlockPos(x, y, z);
                    }
                }
            }
        }

        boolean sealable = controllerCount == 1 && inputPortCount == 1 && outputPortCount == 1;
        if (!sealable) {
            LOGGER.warn("[FreezeFactory] Multiblock '{}' does not contain exactly 1 controller ({}), "
                            + "1 input_port ({}), and 1 output_port ({}); sealing & hydration disabled",
                    def.id().map(Identifier::toString).orElse("<unnamed>"),
                    controllerCount, inputPortCount, outputPortCount);
        }
        return new CompiledMultiblock(
                def,
                Collections.unmodifiableMap(tags),
                sealable,
                controllerOffset,
                inputPortOffset,
                outputPortOffset);
    }

    private static ResolvedTag resolveTag(
            TagKey<Block> tagKey,
            HolderLookup.@Nullable RegistryLookup<Block> blockLookup) {
        List<Block> blocks = new ArrayList<>();
        if (blockLookup != null) {
            Optional<HolderSet.Named<Block>> named = blockLookup.get(tagKey);
            if (named.isPresent() && named.get().isBound()) {
                named.get().stream().map(holder -> holder.value()).forEach(blocks::add);
            }
        } else {
            Optional<HolderSet.Named<Block>> named = BuiltInRegistries.BLOCK.get(tagKey);
            if (named.isPresent() && named.get().isBound()) {
                named.get().stream().map(holder -> holder.value()).forEach(blocks::add);
            }
        }
        if (blocks.isEmpty()) {
            return ResolvedTag.EMPTY;
        }
        blocks.sort(Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString()));
        List<Block> distinct = blocks.stream().distinct().toList();
        return new ResolvedTag(Set.copyOf(distinct), distinct);
    }

    private static boolean matchesBlockIgnoringProps(
            MultiblockDefinition.BlockMatcher matcher,
            Block target,
            Map<TagKey<Block>, ResolvedTag> tags) {
        if (matcher.blockId().isPresent()) {
            return BuiltInRegistries.BLOCK.getKey(target).equals(matcher.blockId().get());
        }
        if (matcher.tag().isPresent()) {
            TagKey<Block> tag = matcher.tag().get();
            ResolvedTag resolved = tags.get(tag);
            if (resolved != null) {
                return resolved.blockSet().contains(target);
            }
            return target.defaultBlockState().is(tag);
        }
        return false;
    }

    private static boolean matchesCell(
            MultiblockDefinition.BlockMatcher matcher,
            BlockState canonicalState,
            Map<TagKey<Block>, ResolvedTag> resolvedTags) {
        boolean blockMatches;
        if (matcher.tag().isPresent()) {
            TagKey<Block> tag = matcher.tag().get();
            ResolvedTag resolved = resolvedTags.get(tag);
            blockMatches = resolved != null
                    ? resolved.blockSet().contains(canonicalState.getBlock())
                    : canonicalState.is(tag);
        } else if (matcher.blockId().isPresent()) {
            blockMatches = BuiltInRegistries.BLOCK.getKey(canonicalState.getBlock()).equals(matcher.blockId().get());
        } else {
            blockMatches = false;
        }
        if (!blockMatches) {
            return false;
        }
        return matcher.properties().map(pred -> pred.matches(canonicalState)).orElse(true);
    }

    private static final class ServiceImpl implements MultiblockService {
        private @Nullable MultiblockReloadListener ensureReady(@Nullable MinecraftServer server) {
            MultiblockReloadListener listener = getListener(server);
            if (server != null) {
                HolderLookup.Provider registries = server.registryAccess();
                if (listener != null) {
                    listener.ensureCompiled(registries);
                }
                if (dynamicDirty || DYNAMIC_COMPILED.size() != DYNAMIC_RAW.size()) {
                    tagsAndComponentsBound = true;
                    lastBoundRegistries = registries;
                    refreshDynamicTags(registries);
                }
            } else if (tagsAndComponentsBound && lastBoundRegistries != null
                    && (dynamicDirty || DYNAMIC_COMPILED.size() != DYNAMIC_RAW.size())) {
                refreshDynamicTags(lastBoundRegistries);
            }
            return listener;
        }

        private TreeMap<Identifier, CompiledMultiblock> effectiveMap(@Nullable MinecraftServer server) {
            TreeMap<Identifier, CompiledMultiblock> combined = new TreeMap<>(Comparator.comparing(Identifier::toString));
            MultiblockReloadListener listener = ensureReady(server);
            if (listener != null) {
                combined.putAll(listener.loaded);
            }
            combined.putAll(DYNAMIC_COMPILED);
            return combined;
        }

        @Override
        public Optional<MultiblockDefinition> getDefinition(@Nullable MinecraftServer server, Identifier id) {
            Objects.requireNonNull(id, "id");
            MultiblockReloadListener listener = ensureReady(server);
            CompiledMultiblock dyn = DYNAMIC_COMPILED.get(id);
            if (dyn != null) {
                return Optional.of(dyn.definition());
            }
            MultiblockDefinition dynRaw = DYNAMIC_RAW.get(id);
            if (dynRaw != null) {
                return Optional.of(dynRaw);
            }
            if (listener != null) {
                CompiledMultiblock compiled = listener.loaded.get(id);
                if (compiled != null) {
                    return Optional.of(compiled.definition());
                }
            }
            return Optional.empty();
        }

        @Override
        public Map<Identifier, MultiblockDefinition> getAllDefinitions(@Nullable MinecraftServer server) {
            TreeMap<Identifier, CompiledMultiblock> combined = effectiveMap(server);
            Map<Identifier, MultiblockDefinition> result = new LinkedHashMap<>(combined.size());
            combined.forEach((id, compiled) -> result.put(id, compiled.definition()));
            if (DYNAMIC_COMPILED.size() != DYNAMIC_RAW.size()) {
                DYNAMIC_RAW.forEach(result::putIfAbsent);
            }
            return Collections.unmodifiableMap(result);
        }

        @Override
        public Optional<MatchResult> matchAtController(ServerLevel level, BlockPos controllerPos) {
            Objects.requireNonNull(level, "level");
            Objects.requireNonNull(controllerPos, "controllerPos");
            if (!level.getBlockState(controllerPos).is(FFRegistry.CONTROLLER.get())) {
                return Optional.empty();
            }
            for (CompiledMultiblock compiled : effectiveMap(level.getServer()).values()) {
                Optional<MatchResult> match = matchCompiled(level, controllerPos, compiled, null);
                if (match.isPresent()) {
                    return match;
                }
            }
            return Optional.empty();
        }

        @Override
        public Optional<MatchResult> matchDefinitionAtController(
                ServerLevel level,
                BlockPos controllerPos,
                Identifier id) {
            Objects.requireNonNull(level, "level");
            Objects.requireNonNull(controllerPos, "controllerPos");
            Objects.requireNonNull(id, "id");
            if (!level.getBlockState(controllerPos).is(FFRegistry.CONTROLLER.get())) {
                return Optional.empty();
            }
            CompiledMultiblock compiled = effectiveMap(level.getServer()).get(id);
            if (compiled == null) {
                return Optional.empty();
            }
            return matchCompiled(level, controllerPos, compiled, null);
        }

        @Override
        public Optional<BlockPos> findFirstMismatch(ServerLevel level, BlockPos controllerPos, Identifier id) {
            Objects.requireNonNull(level, "level");
            Objects.requireNonNull(controllerPos, "controllerPos");
            Objects.requireNonNull(id, "id");
            CompiledMultiblock compiled = effectiveMap(level.getServer()).get(id);
            if (compiled == null || !compiled.sealable()) {
                return Optional.empty();
            }
            BlockPos[] firstMismatchOut = new BlockPos[1];
            Optional<MatchResult> match = matchCompiled(level, controllerPos, compiled, firstMismatchOut);
            if (match.isPresent()) {
                return Optional.empty();
            }
            return Optional.ofNullable(firstMismatchOut[0]);
        }

        private static Optional<MatchResult> matchCompiled(
                ServerLevel level,
                BlockPos controllerPos,
                CompiledMultiblock compiled,
                BlockPos @Nullable [] bestMismatchOut) {
            if (!compiled.sealable()
                    || compiled.controllerOffset() == null
                    || compiled.inputPortOffset() == null
                    || compiled.outputPortOffset() == null) {
                return Optional.empty();
            }
            MultiblockDefinition def = compiled.definition();
            BlockPos size = def.size();
            int sx = size.getX();
            int sy = size.getY();
            int sz = size.getZ();
            boolean spaceUnmapped = !def.key().containsKey(' ');

            int bestMatchedCells = -1;
            BlockPos bestMismatch = null;

            for (Rotation rot : Rotation.values()) {
                BlockPos rotController = FactoryBlueprintData.rotateOffset(compiled.controllerOffset(), size, rot);
                BlockPos worldMin = controllerPos.subtract(rotController);
                BlockPos rotSize = FactoryBlueprintData.rotatedSize(size, rot);
                BlockPos worldMax = worldMin.offset(rotSize.getX() - 1, rotSize.getY() - 1, rotSize.getZ() - 1);

                int matchedCells = 0;
                BlockPos mismatch = null;
                for (int y = 0; y < sy && mismatch == null; y++) {
                    List<String> layer = def.pattern().get(y);
                    for (int z = 0; z < sz && mismatch == null; z++) {
                        String row = layer.get(z);
                        for (int x = 0; x < sx; x++) {
                            char ch = row.charAt(x);
                            BlockPos worldPos = worldMin.offset(
                                    FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rot));
                            BlockState worldState = level.getBlockState(worldPos);
                            if (ch == ' ' && spaceUnmapped) {
                                if (!worldState.isAir()) {
                                    mismatch = worldPos.immutable();
                                    break;
                                }
                                matchedCells++;
                                continue;
                            }
                            MultiblockDefinition.BlockMatcher matcher = def.key().get(ch);
                            if (matcher == null) {
                                mismatch = worldPos.immutable();
                                break;
                            }
                            BlockState canonicalState = rot == Rotation.NONE
                                    ? worldState
                                    : worldState.rotate(level, worldPos, rot.getInverse());
                            if (!matchesCell(matcher, canonicalState, compiled.resolvedTags())) {
                                mismatch = worldPos.immutable();
                                break;
                            }
                            matchedCells++;
                        }
                    }
                }
                if (mismatch == null) {
                    BlockPos inputPos = worldMin.offset(
                            FactoryBlueprintData.rotateOffset(compiled.inputPortOffset(), size, rot));
                    BlockPos outputPos = worldMin.offset(
                            FactoryBlueprintData.rotateOffset(compiled.outputPortOffset(), size, rot));
                    return Optional.of(new MatchResult(
                            def, rot, worldMin, worldMax, controllerPos, inputPos, outputPos));
                }
                if (matchedCells > bestMatchedCells) {
                    bestMatchedCells = matchedCells;
                    bestMismatch = mismatch;
                }
            }
            if (bestMismatchOut != null && bestMismatchOut.length > 0) {
                bestMismatchOut[0] = bestMismatch;
            }
            return Optional.empty();
        }

        @Override
        public Optional<FactoryBlueprintData> hydrateBlueprint(@Nullable MinecraftServer server, Identifier id) {
            Objects.requireNonNull(id, "id");
            CompiledMultiblock compiled = effectiveMap(server).get(id);
            if (compiled == null) {
                return Optional.empty();
            }
            return hydrateCompiled(compiled);
        }

        @Override
        public boolean hydrateBlueprintStack(@Nullable MinecraftServer server, ItemStack stack) {
            if (stack.isEmpty() || !stack.is(FFRegistry.BLUEPRINT.get())) {
                return false;
            }
            if (stack.has(FFRegistry.FACTORY_BLUEPRINT.get())) {
                return false;
            }
            Identifier presetId = stack.get(FFRegistry.BLUEPRINT_ID.get());
            if (presetId == null) {
                return false;
            }
            Optional<FactoryBlueprintData> data = hydrateBlueprint(server, presetId);
            if (data.isEmpty()) {
                return false;
            }
            stack.set(FFRegistry.FACTORY_BLUEPRINT.get(), data.get());
            return true;
        }

        @Override
        public void registerDynamic(MultiblockDefinition definition) {
            Objects.requireNonNull(definition, "definition");
            DataResult<MultiblockDefinition> validated = MultiblockDefinition.validate(definition);
            if (validated.error().isPresent()) {
                throw new IllegalArgumentException(validated.error().get().message());
            }
            Identifier id = definition.id().orElseThrow(() ->
                    new IllegalArgumentException("Dynamic MultiblockDefinition must declare an id"));
            DYNAMIC_RAW.put(id, definition);
            HolderLookup.RegistryLookup<Block> lookup = lastBlockLookup;
            if (tagsAndComponentsBound && lookup != null) {
                DYNAMIC_COMPILED.put(id, compileDefinition(definition, lookup));
            } else {
                DYNAMIC_COMPILED.remove(id);
                dynamicDirty = true;
            }
        }

        @Override
        public boolean unregisterDynamic(Identifier id) {
            Objects.requireNonNull(id, "id");
            boolean removed = DYNAMIC_RAW.remove(id) != null;
            DYNAMIC_COMPILED.remove(id);
            return removed;
        }

        @Override
        public void clearDynamic() {
            DYNAMIC_RAW.clear();
            DYNAMIC_COMPILED.clear();
            dynamicDirty = false;
        }

        private static Optional<FactoryBlueprintData> hydrateCompiled(CompiledMultiblock compiled) {
            if (!compiled.sealable()
                    || compiled.controllerOffset() == null
                    || compiled.inputPortOffset() == null
                    || compiled.outputPortOffset() == null) {
                return Optional.empty();
            }
            MultiblockDefinition def = compiled.definition();
            BlockPos size = def.size();
            int sx = size.getX();
            int sy = size.getY();
            int sz = size.getZ();
            boolean spaceUnmapped = !def.key().containsKey(' ');

            Map<BlockState, Integer> paletteMap = new LinkedHashMap<>();
            List<BlockState> palette = new ArrayList<>();
            List<Integer> stateIndices = new ArrayList<>(sx * sy * sz);
            Map<ItemResource, Long> bomCounts = new LinkedHashMap<>();

            Direction inputFacing = Direction.NORTH;
            Direction outputFacing = Direction.NORTH;

            for (int y = 0; y < sy; y++) {
                List<String> layer = def.pattern().get(y);
                for (int z = 0; z < sz; z++) {
                    String row = layer.get(z);
                    for (int x = 0; x < sx; x++) {
                        char ch = row.charAt(x);
                        BlockState state;
                        if (ch == ' ' && spaceUnmapped) {
                            state = Blocks.AIR.defaultBlockState();
                        } else {
                            MultiblockDefinition.BlockMatcher matcher = def.key().get(ch);
                            if (matcher == null) {
                                return Optional.empty();
                            }
                            Optional<BlockState> resolved = resolveDefaultState(matcher, compiled.resolvedTags());
                            if (resolved.isEmpty()) {
                                return Optional.empty();
                            }
                            state = resolved.get();
                        }

                        if (compiled.inputPortOffset().getX() == x
                                && compiled.inputPortOffset().getY() == y
                                && compiled.inputPortOffset().getZ() == z
                                && state.hasProperty(PortBlock.FACING)) {
                            inputFacing = state.getValue(PortBlock.FACING);
                        }
                        if (compiled.outputPortOffset().getX() == x
                                && compiled.outputPortOffset().getY() == y
                                && compiled.outputPortOffset().getZ() == z
                                && state.hasProperty(PortBlock.FACING)) {
                            outputFacing = state.getValue(PortBlock.FACING);
                        }

                        Integer idx = paletteMap.get(state);
                        if (idx == null) {
                            idx = palette.size();
                            palette.add(state);
                            paletteMap.put(state, idx);
                        }
                        stateIndices.add(idx);

                        if (!state.isAir()) {
                            Item item = state.getBlock().asItem();
                            if (item != Items.AIR) {
                                bomCounts.merge(ItemResource.of(item), 1L, Long::sum);
                            }
                        }
                    }
                }
            }

            List<ResourceCount> bom = new ArrayList<>(bomCounts.size());
            bomCounts.forEach((res, cnt) -> bom.add(new ResourceCount(res, cnt)));
            Recipe recipe = MultiRecipeExecutorImpl.summarizeItemRecipe(def.recipes());
            return Optional.of(new FactoryBlueprintData(
                    def.id(),
                    Optional.empty(),
                    size,
                    compiled.controllerOffset(),
                    compiled.inputPortOffset(),
                    inputFacing,
                    compiled.outputPortOffset(),
                    outputFacing,
                    palette,
                    stateIndices,
                    bom,
                    recipe,
                    def.defaultDisplayStyle()));
        }

        private static Optional<BlockState> resolveDefaultState(
                MultiblockDefinition.BlockMatcher matcher,
                Map<TagKey<Block>, ResolvedTag> resolvedTags) {
            Block block = null;
            if (matcher.blockId().isPresent()) {
                Identifier blockId = matcher.blockId().get();
                if (!BuiltInRegistries.BLOCK.containsKey(blockId)) {
                    return Optional.empty();
                }
                block = BuiltInRegistries.BLOCK.getValue(blockId);
            } else if (matcher.tag().isPresent()) {
                TagKey<Block> tag = matcher.tag().get();
                ResolvedTag resolved = resolvedTags.get(tag);
                if (resolved != null && !resolved.sortedBlocks().isEmpty()) {
                    block = resolved.sortedBlocks().getFirst();
                } else {
                    List<Block> fallback = new ArrayList<>();
                    for (var holder : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) {
                        fallback.add(holder.value());
                    }
                    if (!fallback.isEmpty()) {
                        fallback.sort(Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString()));
                        block = fallback.getFirst();
                    }
                }
            }
            if (block == null) {
                return Optional.empty();
            }
            BlockState state = block.defaultBlockState();
            if (matcher.properties().isPresent()) {
                JsonElement encoded = StatePropertiesPredicate.CODEC
                        .encodeStart(JsonOps.INSTANCE, matcher.properties().get())
                        .result()
                        .orElse(null);
                if (encoded instanceof JsonObject obj) {
                    for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                        Property<?> prop = state.getBlock().getStateDefinition().getProperty(entry.getKey());
                        if (prop == null) {
                            continue;
                        }
                        String valStr = null;
                        if (entry.getValue().isJsonPrimitive()) {
                            valStr = entry.getValue().getAsString();
                        } else if (entry.getValue().isJsonObject()
                                && entry.getValue().getAsJsonObject().has("min")) {
                            valStr = entry.getValue().getAsJsonObject().get("min").getAsString();
                        }
                        if (valStr != null) {
                            state = applyPropertyValue(state, prop, valStr);
                        }
                    }
                }
            }
            return Optional.of(state);
        }

        private static <T extends Comparable<T>> BlockState applyPropertyValue(
                BlockState state,
                Property<T> prop,
                String valueName) {
            return prop.getValue(valueName).map(v -> state.setValue(prop, v)).orElse(state);
        }
    }
}
