package dev.jackmeds.freezefactory.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Isolated soft-dependency bridge for KubeJS (CR-5, R3.4).
 * Strictly gated by {@link ModList#isLoaded(String)} with zero compile-time KubeJS imports and zero
 * runtime overhead or classloading when {@code kubejs} is absent.
 */
public final class KubeJSBridge {
    public static final String KUBEJS_MODID = "kubejs";
    private static final Logger LOGGER = LoggerFactory.getLogger(KubeJSBridge.class);

    private static final ConcurrentHashMap<Identifier, MultiblockDefinition> PERSISTENT_DEFINITIONS =
            new ConcurrentHashMap<>();
    private static final CopyOnWriteArrayList<Consumer<KubeJSMultiblockEvent>> RELOAD_HOOKS =
            new CopyOnWriteArrayList<>();

    private KubeJSBridge() {
    }

    public static boolean isKubeJSAvailable() {
        ModList modList = ModList.get();
        return modList != null && modList.isLoaded(KUBEJS_MODID);
    }

    public static KubeJSMultiblockEvent.Builder createBuilder(String id) {
        return new KubeJSMultiblockEvent.Builder(null, id);
    }

    public static void registerMultiblock(MultiblockDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        Identifier id = definition.id().orElseThrow(() ->
                new IllegalArgumentException("MultiblockDefinition registered via KubeJSBridge must have an id"));
        DataResult<MultiblockDefinition> validated = MultiblockDefinition.validate(definition);
        if (validated.error().isPresent()) {
            throw new IllegalArgumentException(validated.error().get().message());
        }
        PERSISTENT_DEFINITIONS.put(id, definition);
        FFServices.multiblocks().ifPresent(service -> service.registerDynamic(definition));
    }

    public static boolean registerJson(String id, String json) {
        return registerJson(id, json, null);
    }

    public static boolean registerJson(String id, String json, HolderLookup.@Nullable Provider registries) {
        if (id == null || id.isBlank() || json == null || json.isBlank()) {
            return false;
        }
        Identifier parsedId = Identifier.tryParse(id.trim());
        if (parsedId == null) {
            return false;
        }
        try {
            JsonElement element = JsonParser.parseString(json);
            DynamicOps<JsonElement> ops = registries != null
                    ? RegistryOps.create(JsonOps.INSTANCE, registries)
                    : JsonOps.INSTANCE;
            DataResult<MultiblockDefinition> parsed = MultiblockDefinition.CODEC.parse(ops, element);
            if (parsed.error().isPresent()) {
                LOGGER.error("[FreezeFactory/KubeJS] Failed to parse JSON multiblock '{}': {}",
                        parsedId, parsed.error().get().message());
                return false;
            }
            registerMultiblock(parsed.result().orElseThrow().withId(parsedId));
            return true;
        } catch (RuntimeException ex) {
            LOGGER.error("[FreezeFactory/KubeJS] Exception parsing JSON multiblock '{}'", parsedId, ex);
            return false;
        }
    }

    public static boolean unregisterMultiblock(String id) {
        Identifier parsed = id == null ? null : Identifier.tryParse(id.trim());
        if (parsed == null) {
            return false;
        }
        boolean removed = PERSISTENT_DEFINITIONS.remove(parsed) != null;
        FFServices.multiblocks().ifPresent(service -> service.unregisterDynamic(parsed));
        return removed;
    }

    public static void clearPersistentMultiblocks() {
        for (Identifier id : PERSISTENT_DEFINITIONS.keySet()) {
            FFServices.multiblocks().ifPresent(service -> service.unregisterDynamic(id));
        }
        PERSISTENT_DEFINITIONS.clear();
    }

    public static Map<Identifier, MultiblockDefinition> getPersistentMultiblocks() {
        return Collections.unmodifiableMap(PERSISTENT_DEFINITIONS);
    }

    public static void onReload(Consumer<KubeJSMultiblockEvent> hook) {
        RELOAD_HOOKS.add(Objects.requireNonNull(hook, "hook"));
    }

    /**
     * Collects KubeJS-authored multiblocks on datapack reload.
     * Returns {@link Map#of()} immediately with zero allocations when {@code kubejs} is not loaded.
     */
    public static Map<Identifier, MultiblockDefinition> collectOnReload(HolderLookup.@Nullable Provider registries) {
        if (!isKubeJSAvailable()) {
            return Map.of();
        }
        KubeJSMultiblockEvent event = new KubeJSMultiblockEvent(registries);
        PERSISTENT_DEFINITIONS.values().forEach(event::registerDefinition);
        for (Consumer<KubeJSMultiblockEvent> hook : RELOAD_HOOKS) {
            try {
                hook.accept(event);
            } catch (RuntimeException ex) {
                LOGGER.error("[FreezeFactory/KubeJS] Reload hook threw exception", ex);
            }
        }
        try {
            for (KubeJSMultiblockProvider provider : ServiceLoader.load(KubeJSMultiblockProvider.class)) {
                provider.registerMultiblocks(event);
            }
        } catch (RuntimeException | LinkageError ex) {
            LOGGER.error("[FreezeFactory/KubeJS] Failed invoking KubeJSMultiblockProvider", ex);
        }
        NeoForge.EVENT_BUS.post(event);
        return event.getDefinitions();
    }
}
