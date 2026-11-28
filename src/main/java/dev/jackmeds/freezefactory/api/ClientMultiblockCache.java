package dev.jackmeds.freezefactory.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Thread-safe client-side cache of hydrated datapack multiblock presets synced via {@code SyncMultiblocksPayload}
 * (CR-5 M4). Contains no client classes, so it is safe to load on a dedicated server (it remains empty there).
 */
public final class ClientMultiblockCache {
    private static final ConcurrentHashMap<Identifier, FactoryBlueprintData> PRESETS = new ConcurrentHashMap<>();

    private ClientMultiblockCache() {
    }

    public static void replaceAll(@Nullable Map<Identifier, FactoryBlueprintData> presets) {
        PRESETS.clear();
        if (presets != null && !presets.isEmpty()) {
            PRESETS.putAll(presets);
        }
    }

    public static void clear() {
        PRESETS.clear();
    }

    public static @Nullable FactoryBlueprintData get(@Nullable Identifier id) {
        return id == null ? null : PRESETS.get(id);
    }

    public static Map<Identifier, FactoryBlueprintData> all() {
        return Map.copyOf(PRESETS);
    }
}
