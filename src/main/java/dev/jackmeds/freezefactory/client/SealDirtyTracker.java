package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.SealBox;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * PLAN §2.6.1: when a box enters or leaves the SEALED (culled) state, or a culled box changes shape, the covered
 * render sections are marked dirty so the section compiler rebuilds them with / without the interior.
 */
public final class SealDirtyTracker implements ClientSealView.Listener {
    public static final SealDirtyTracker INSTANCE = new SealDirtyTracker();

    private SealDirtyTracker() {
    }

    @Override
    public void onChunkChanged(ResourceKey<Level> dimension, ChunkPos chunk, List<SealBox> before, List<SealBox> after) {
        List<SealBox> dirty = new ArrayList<>();
        collectChanged(before, after, dirty);
        collectChanged(after, before, dirty);
        if (dirty.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) {
                return;
            }
            for (SealBox box : dirty) {
                mc.levelExtractor.setBlocksDirty(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
            }
        });
    }

    /** Frozen boxes in {@code from} that have no identical frozen counterpart in {@code other}. */
    private static void collectChanged(List<SealBox> from, List<SealBox> other, List<SealBox> out) {
        for (SealBox box : from) {
            if (box.state().isFrozen() && other.stream().noneMatch(o -> sameCulledShape(box, o))) {
                out.add(box);
            }
        }
    }

    private static boolean sameCulledShape(SealBox a, SealBox b) {
        return b.state().isFrozen() && a.minPos().equals(b.minPos()) && a.maxPos().equals(b.maxPos())
                && a.controllerPos().equals(b.controllerPos()) && a.inputPortPos().equals(b.inputPortPos())
                && a.outputPortPos().equals(b.outputPortPos()) && a.displayStyle() == b.displayStyle();
    }
}
