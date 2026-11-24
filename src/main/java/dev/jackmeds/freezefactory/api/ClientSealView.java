package dev.jackmeds.freezefactory.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Thread-safe client-side cache of the synced seal boxes (PLAN §2.6.5 / §2.8.6). Contains no client classes, so it
 * is safe to load on a dedicated server (it simply stays empty there).
 * <p>
 * <b>Writers</b> (client main thread): the {@code SEAL_CHUNK_DATA} attachment sync handler calls
 * {@link #updateClientChunk} on every received sync; S2 calls {@link #removeClientChunk} on client chunk unload
 * and {@link #clearDimension} / {@link #clearAll} on level change / disconnect.
 * <b>Readers</b> (any thread, lock-free): Track C section compiler worker threads, BER / particle / outline hooks.
 * Readers must use this view instead of {@code ClientLevel#getChunk} off-thread.
 */
public final class ClientSealView {
    /** Notified (on the writer thread) after a chunk's box list changed; e.g. Track C marks sections dirty. */
    @FunctionalInterface
    public interface Listener {
        void onChunkChanged(ResourceKey<Level> dimension, ChunkPos chunk, List<SealBox> before, List<SealBox> after);
    }

    private static final Map<ResourceKey<Level>, ConcurrentHashMap<Long, List<SealBox>>> BOXES = new ConcurrentHashMap<>();
    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile ResourceKey<Level> currentDimension;

    private ClientSealView() {
    }

    // ---------------------------------------------------------------- writers

    /** Replaces the cached boxes of one chunk ({@code data} empty → entry removed). */
    public static void updateClientChunk(ResourceKey<Level> dimension, ChunkPos pos, ChunkSealData data) {
        ConcurrentHashMap<Long, List<SealBox>> dim = BOXES.computeIfAbsent(dimension, k -> new ConcurrentHashMap<>());
        List<SealBox> after = data == null ? List.of() : data.boxes();
        List<SealBox> before = after.isEmpty() ? dim.remove(pos.pack()) : dim.put(pos.pack(), after);
        fire(dimension, pos, before == null ? List.of() : before, after);
    }

    /** Drops one chunk (client chunk unload). */
    public static void removeClientChunk(ResourceKey<Level> dimension, ChunkPos pos) {
        ConcurrentHashMap<Long, List<SealBox>> dim = BOXES.get(dimension);
        if (dim != null) {
            List<SealBox> before = dim.remove(pos.pack());
            if (before != null) {
                fire(dimension, pos, before, List.of());
            }
        }
    }

    /** Drops every chunk of {@code dimension}. */
    public static void clearDimension(ResourceKey<Level> dimension) {
        ConcurrentHashMap<Long, List<SealBox>> dim = BOXES.remove(dimension);
        if (dim != null) {
            dim.forEach((key, before) -> fire(dimension, ChunkPos.unpack(key), before, List.of()));
        }
    }

    /** Drops everything (disconnect). */
    public static void clearAll() {
        for (ResourceKey<Level> dim : new ArrayList<>(BOXES.keySet())) {
            clearDimension(dim);
        }
        currentDimension = null;
    }

    /** Dimension the local player is in; set on level load and by the attachment sync handler. */
    public static void setCurrentDimension(ResourceKey<Level> dimension) {
        currentDimension = dimension;
    }

    public static Optional<ResourceKey<Level>> currentDimension() {
        return Optional.ofNullable(currentDimension);
    }

    public static void addListener(Listener listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }

    // ---------------------------------------------------------------- readers (lock-free)

    /** Box containing {@code pos} in {@code dimension}. */
    public static Optional<SealBox> boxAt(ResourceKey<Level> dimension, BlockPos pos) {
        if (dimension == null) {
            return Optional.empty();
        }
        ConcurrentHashMap<Long, List<SealBox>> dim = BOXES.get(dimension);
        if (dim == null) {
            return Optional.empty();
        }
        List<SealBox> boxes = dim.get(ChunkPos.pack(pos));
        if (boxes == null) {
            return Optional.empty();
        }
        for (SealBox b : boxes) {
            if (b.contains(pos)) {
                return Optional.of(b);
            }
        }
        return Optional.empty();
    }

    /** {@link #boxAt(ResourceKey, BlockPos)} in the {@link #currentDimension() current dimension}. */
    public static Optional<SealBox> boxAt(BlockPos pos) {
        return boxAt(currentDimension, pos);
    }

    /**
     * §2.6.1 / CR-4: determines whether {@code pos} should be hidden from vanilla colored chunk meshing when the box
     * is SEALED.
     * <ul>
     *   <li>{@link SealDisplayStyle#MONOCHROME}: hides all protected members so {@code CurtainRenderer} draws crisp
     *       grayscale geometry without z-fighting.</li>
     *   <li>{@link SealDisplayStyle#ARMORED_CTM}: hides strictly interior blocks behind the opaque shell for maximum FPS.</li>
     *   <li>Translucent/minimal styles keep vanilla static meshes visible underneath the effect layer.</li>
     * </ul>
     */
    public static boolean shouldCullInterior(ResourceKey<Level> dimension, BlockPos pos) {
        Optional<SealBox> b = boxAt(dimension, pos);
        if (b.isEmpty() || !b.get().state().isFrozen()) {
            return false;
        }
        SealBox box = b.get();
        SealDisplayStyle style = box.displayStyle();
        if (style.cullsProtectedBlocks()) {
            return box.isProtectedMember(pos);
        }
        if (style.cullsInteriorOnly()) {
            return box.isInterior(pos);
        }
        return false;
    }

    public static boolean shouldCullInterior(BlockPos pos) {
        return shouldCullInterior(currentDimension, pos);
    }

    /**
     * §2.6.2 / §2.4.4: box is SEALED and {@code pos} is a protected member (BER not submitted, animateTick skipped,
     * outline hidden).
     */
    public static boolean shouldSuppress(ResourceKey<Level> dimension, BlockPos pos) {
        Optional<SealBox> b = boxAt(dimension, pos);
        return b.isPresent() && b.get().state().isFrozen() && b.get().isProtectedMember(pos);
    }

    public static boolean shouldSuppress(BlockPos pos) {
        return shouldSuppress(currentDimension, pos);
    }

    /** Snapshot of every cached box in {@code dimension}. */
    public static List<SealBox> allBoxes(ResourceKey<Level> dimension) {
        ConcurrentHashMap<Long, List<SealBox>> dim = dimension == null ? null : BOXES.get(dimension);
        if (dim == null) {
            return List.of();
        }
        List<SealBox> out = new ArrayList<>();
        dim.values().forEach(out::addAll);
        return List.copyOf(out);
    }

    private static void fire(ResourceKey<Level> dimension, ChunkPos pos, List<SealBox> before, List<SealBox> after) {
        for (Listener l : LISTENERS) {
            l.onChunkChanged(dimension, pos, before, after);
        }
    }
}
