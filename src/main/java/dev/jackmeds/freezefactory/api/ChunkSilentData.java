package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Per-chunk silent optimization attachment (CR-3).
 * <p>
 * Only {@code exemptPositions} is persisted to disk; {@code activeNodes} is dynamic runtime state rebuilt organically
 * and synced to tracking clients via {@link #STREAM_CODEC}.
 */
public record ChunkSilentData(List<BlockPos> exemptPositions, List<SilentNodeInfo> activeNodes) {
    public static final ChunkSilentData EMPTY = new ChunkSilentData(List.of(), List.of());

    public static final MapCodec<ChunkSilentData> MAP_CODEC = BlockPos.CODEC.listOf()
            .optionalFieldOf("exempt_positions", List.of())
            .xmap(exempt -> new ChunkSilentData(exempt, List.of()), ChunkSilentData::exemptPositions);

    public static final StreamCodec<RegistryFriendlyByteBuf, ChunkSilentData> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), ChunkSilentData::exemptPositions,
            SilentNodeInfo.STREAM_CODEC.apply(ByteBufCodecs.list()), ChunkSilentData::activeNodes,
            ChunkSilentData::new);

    public ChunkSilentData {
        if (exemptPositions == null || exemptPositions.isEmpty()) {
            exemptPositions = List.of();
        } else {
            List<BlockPos> copy = new ArrayList<>(exemptPositions.size());
            for (BlockPos p : exemptPositions) {
                copy.add(p.immutable());
            }
            exemptPositions = List.copyOf(copy);
        }
        activeNodes = activeNodes == null ? List.of() : List.copyOf(activeNodes);
    }

    public boolean isEmpty() {
        return exemptPositions.isEmpty() && activeNodes.isEmpty();
    }

    public boolean isExempt(BlockPos pos) {
        return exemptPositions.contains(pos);
    }

    public ChunkSilentData toggleExempt(BlockPos pos) {
        BlockPos immutable = pos.immutable();
        List<BlockPos> next = new ArrayList<>(exemptPositions);
        if (!next.remove(immutable)) {
            next.add(immutable);
        }
        return new ChunkSilentData(next, activeNodes);
    }

    public ChunkSilentData withActiveNodes(List<SilentNodeInfo> nodes) {
        return new ChunkSilentData(exemptPositions, nodes);
    }

    public Optional<SilentNodeInfo> nodeAt(BlockPos pos) {
        for (SilentNodeInfo n : activeNodes) {
            if (n.pos().equals(pos)) {
                return Optional.of(n);
            }
        }
        if (isExempt(pos)) {
            return Optional.of(new SilentNodeInfo(pos, SilentMode.EXEMPT, pos, 1, Optional.empty()));
        }
        return Optional.empty();
    }
}
