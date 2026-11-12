package dev.jackmeds.freezefactory.api;

import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Single read/write path for the chunk box registry attachment (PLAN §2.8.1). Works on both logical sides.
 * Reads never create the attachment and never load chunks.
 */
public final class SealDataAccess {
    private SealDataAccess() {
    }

    /** Box registry of an already loaded chunk ({@link ChunkSealData#EMPTY} if none stored). */
    public static ChunkSealData get(LevelChunk chunk) {
        return chunk.hasData(FFRegistry.SEAL_CHUNK_DATA) ? chunk.getData(FFRegistry.SEAL_CHUNK_DATA) : ChunkSealData.EMPTY;
    }

    /** Box registry of the chunk containing {@code pos}, or empty if that chunk is not loaded. */
    public static Optional<ChunkSealData> read(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return Optional.empty();
        }
        return Optional.of(get(level.getChunkAt(pos)));
    }

    /** Box containing {@code pos} (closed range), if its chunk is loaded. */
    public static Optional<SealBox> boxAt(Level level, BlockPos pos) {
        return read(level, pos).flatMap(d -> d.boxAt(pos));
    }

    /** Box keyed by {@code controllerPos}, if its chunk is loaded. */
    public static Optional<SealBox> boxByController(Level level, BlockPos controllerPos) {
        return read(level, controllerPos).flatMap(d -> d.byController(controllerPos));
    }

    /**
     * Stores {@code data}, marks the chunk unsaved and (server side) syncs it to tracking clients.
     * Stores {@link ChunkSealData#EMPTY} rather than removing the attachment.
     */
    public static void write(LevelChunk chunk, ChunkSealData data) {
        chunk.setData(FFRegistry.SEAL_CHUNK_DATA, data == null ? ChunkSealData.EMPTY : data);
        chunk.markUnsaved();
        if (!chunk.getLevel().isClientSide()) {
            chunk.syncData(FFRegistry.SEAL_CHUNK_DATA);
        }
    }

    /** Upserts {@code box} into the chunk owning its controller. No-op (false) if that chunk is not loaded. */
    public static boolean upsert(Level level, SealBox box) {
        if (!level.isLoaded(box.controllerPos())) {
            return false;
        }
        LevelChunk chunk = level.getChunkAt(box.controllerPos());
        write(chunk, get(chunk).upsert(box));
        return true;
    }

    /** Removes the box keyed by {@code controllerPos}. Returns the removed box, if any. */
    public static Optional<SealBox> remove(Level level, BlockPos controllerPos) {
        if (!level.isLoaded(controllerPos)) {
            return Optional.empty();
        }
        LevelChunk chunk = level.getChunkAt(controllerPos);
        ChunkSealData data = get(chunk);
        Optional<SealBox> old = data.byController(controllerPos);
        if (old.isPresent()) {
            write(chunk, data.remove(controllerPos));
        }
        return old;
    }
}
