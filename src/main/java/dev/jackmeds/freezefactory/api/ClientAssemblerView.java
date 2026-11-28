package dev.jackmeds.freezefactory.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Thread-safe client-side index of loaded {@code AssemblerBlockEntity} positions (CR-5 M4). Contains no client
 * classes, so it is safe to reference from {@code AssemblerBlockEntity} on both client and dedicated server.
 */
public final class ClientAssemblerView {
    private static final Map<ResourceKey<Level>, Set<BlockPos>> ASSEMBLERS = new ConcurrentHashMap<>();

    private ClientAssemblerView() {
    }

    public static void register(ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension == null || pos == null) {
            return;
        }
        ASSEMBLERS.computeIfAbsent(dimension, k -> ConcurrentHashMap.newKeySet()).add(pos.immutable());
    }

    public static void unregister(ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension == null || pos == null) {
            return;
        }
        Set<BlockPos> set = ASSEMBLERS.get(dimension);
        if (set != null) {
            set.remove(pos);
        }
    }

    public static void clearDimension(ResourceKey<Level> dimension) {
        if (dimension != null) {
            ASSEMBLERS.remove(dimension);
        }
    }

    public static void clearAll() {
        ASSEMBLERS.clear();
    }

    public static List<BlockPos> positionsNear(ResourceKey<Level> dimension, BlockPos center, int radiusBlocks) {
        if (dimension == null || center == null || radiusBlocks < 0) {
            return List.of();
        }
        Set<BlockPos> set = ASSEMBLERS.get(dimension);
        if (set == null || set.isEmpty()) {
            return List.of();
        }
        long maxDistSq = (long) radiusBlocks * (long) radiusBlocks;
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos pos : set) {
            long dx = pos.getX() - center.getX();
            long dy = pos.getY() - center.getY();
            long dz = pos.getZ() - center.getZ();
            if (dx * dx + dy * dy + dz * dz <= maxDistSq) {
                out.add(pos);
            }
        }
        return List.copyOf(out);
    }
}
