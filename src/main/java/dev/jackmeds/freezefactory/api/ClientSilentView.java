package dev.jackmeds.freezefactory.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Thread-safe client cache of synced {@link ChunkSilentData} for wrench overlay & Jade fallback (CR-3).
 */
public final class ClientSilentView {
    private static final Map<ResourceKey<Level>, ConcurrentHashMap<Long, ChunkSilentData>> DATA = new ConcurrentHashMap<>();

    private ClientSilentView() {
    }

    public static void updateClientChunk(ResourceKey<Level> dimension, ChunkPos pos, ChunkSilentData data) {
        ConcurrentHashMap<Long, ChunkSilentData> dim = DATA.computeIfAbsent(dimension, k -> new ConcurrentHashMap<>());
        if (data == null || data.isEmpty()) {
            dim.remove(pos.pack());
        } else {
            dim.put(pos.pack(), data);
        }
    }

    public static void removeClientChunk(ResourceKey<Level> dimension, ChunkPos pos) {
        ConcurrentHashMap<Long, ChunkSilentData> dim = DATA.get(dimension);
        if (dim != null) {
            dim.remove(pos.pack());
        }
    }

    public static void clearDimension(ResourceKey<Level> dimension) {
        DATA.remove(dimension);
    }

    public static void clearAll() {
        DATA.clear();
    }

    public static Optional<SilentNodeInfo> nodeAt(ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension == null || pos == null) {
            return Optional.empty();
        }
        ConcurrentHashMap<Long, ChunkSilentData> dim = DATA.get(dimension);
        if (dim == null) {
            return Optional.empty();
        }
        ChunkSilentData chunkData = dim.get(ChunkPos.pack(pos));
        return chunkData != null ? chunkData.nodeAt(pos) : Optional.empty();
    }

    public static boolean isExempt(ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension == null || pos == null) {
            return false;
        }
        ConcurrentHashMap<Long, ChunkSilentData> dim = DATA.get(dimension);
        if (dim == null) {
            return false;
        }
        ChunkSilentData chunkData = dim.get(ChunkPos.pack(pos));
        return chunkData != null && chunkData.isExempt(pos);
    }

    public static List<SilentNodeInfo> allNodesNear(ResourceKey<Level> dimension, ChunkPos center, int radiusChunks) {
        ConcurrentHashMap<Long, ChunkSilentData> dim = dimension == null ? null : DATA.get(dimension);
        if (dim == null) {
            return List.of();
        }
        List<SilentNodeInfo> out = new ArrayList<>();
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                ChunkSilentData chunkData = dim.get(ChunkPos.pack(center.x() + dx, center.z() + dz));
                if (chunkData == null) {
                    continue;
                }
                out.addAll(chunkData.activeNodes());
                for (BlockPos exemptPos : chunkData.exemptPositions()) {
                    boolean alreadyListed = false;
                    for (SilentNodeInfo n : chunkData.activeNodes()) {
                        if (n.pos().equals(exemptPos)) {
                            alreadyListed = true;
                            break;
                        }
                    }
                    if (!alreadyListed) {
                        out.add(new SilentNodeInfo(exemptPos, SilentMode.EXEMPT, exemptPos, 1, Optional.empty()));
                    }
                }
            }
        }
        return out;
    }
}
