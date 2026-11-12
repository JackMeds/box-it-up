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
 * Per-chunk box registry stored in the chunk attachment {@code FFRegistry.SEAL_CHUNK_DATA} (PLAN §2.8.1).
 * Immutable: mutate by {@code chunk.setData(SEAL_CHUNK_DATA, data.upsert(box))} followed by
 * {@code chunk.markUnsaved()} (and {@code chunk.syncData(SEAL_CHUNK_DATA)} for the client).
 * <p>
 * <b>Convention:</b> never {@code removeData} this attachment — store {@link #EMPTY} instead, so the client sync
 * handler always fires and {@link ClientSealView} stays coherent.
 */
public record ChunkSealData(List<SealBox> boxes) {
    public static final ChunkSealData EMPTY = new ChunkSealData(List.of());

    public static final MapCodec<ChunkSealData> MAP_CODEC = SealBox.CODEC.listOf()
            .optionalFieldOf("boxes", List.of())
            .xmap(ChunkSealData::new, ChunkSealData::boxes);
    public static final StreamCodec<RegistryFriendlyByteBuf, ChunkSealData> STREAM_CODEC = SealBox.STREAM_CODEC
            .apply(ByteBufCodecs.list())
            .map(ChunkSealData::new, ChunkSealData::boxes);

    public ChunkSealData {
        boxes = boxes == null ? List.of() : List.copyOf(boxes);
    }

    public boolean isEmpty() {
        return boxes.isEmpty();
    }

    /** Box whose controller sits at {@code controllerPos}. */
    public Optional<SealBox> byController(BlockPos controllerPos) {
        for (SealBox b : boxes) {
            if (b.controllerPos().equals(controllerPos)) {
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    /** First box whose closed block range contains {@code pos} (boxes never overlap, §2.1.2). */
    public Optional<SealBox> boxAt(BlockPos pos) {
        for (SealBox b : boxes) {
            if (b.contains(pos)) {
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    /** True if {@code pos} is the input or output port of any registered box ("bound" port, §2.1.1). */
    public boolean isBoundPort(BlockPos pos) {
        for (SealBox b : boxes) {
            if (b.inputPortPos().equals(pos) || b.outputPortPos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    /** Registered boxes (other than the one keyed by {@code excludeController}) intersecting {@code box}. */
    public List<SealBox> overlapping(SealBox box, BlockPos excludeController) {
        List<SealBox> out = new ArrayList<>();
        for (SealBox b : boxes) {
            if (!b.controllerPos().equals(excludeController) && b.intersects(box)) {
                out.add(b);
            }
        }
        return out;
    }

    /** Copy with {@code box} inserted, or replacing the entry with the same controller position. */
    public ChunkSealData upsert(SealBox box) {
        List<SealBox> out = new ArrayList<>(boxes.size() + 1);
        boolean replaced = false;
        for (SealBox b : boxes) {
            if (b.controllerPos().equals(box.controllerPos())) {
                out.add(box);
                replaced = true;
            } else {
                out.add(b);
            }
        }
        if (!replaced) {
            out.add(box);
        }
        return new ChunkSealData(out);
    }

    /** Copy without the box keyed by {@code controllerPos} (returns {@code this} if absent). */
    public ChunkSealData remove(BlockPos controllerPos) {
        if (byController(controllerPos).isEmpty()) {
            return this;
        }
        List<SealBox> out = new ArrayList<>(boxes.size());
        for (SealBox b : boxes) {
            if (!b.controllerPos().equals(controllerPos)) {
                out.add(b);
            }
        }
        return out.isEmpty() ? EMPTY : new ChunkSealData(out);
    }
}
