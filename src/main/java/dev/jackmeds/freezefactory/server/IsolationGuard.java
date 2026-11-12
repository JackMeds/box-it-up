package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/**
 * Boundary isolation predicates (PLAN §2.3 "隔离"), shared by the mixins and the protection listeners.
 * <p>
 * Lookups use {@code ChunkSource#getChunkNow}, which never loads chunks and never blocks (it returns {@code null}
 * off the server thread), so the checks are safe from any capability query site.
 */
public final class IsolationGuard {
    /** Set while {@link BoundaryAudit} probes outside capabilities, so isolation never hides what it audits. */
    private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private IsolationGuard() {
    }

    static void setBypass(boolean bypass) {
        BYPASS.set(bypass);
    }

    static boolean isBypassed() {
        return BYPASS.get();
    }

    /**
     * Set only while the box's own sampling snapshot (§2.5.2) reads in-box handlers through the {@code null} face, so
     * non-{@code Container} modded inventories are still counted. External {@code null}-face queries are unaffected,
     * because the flag is thread-local and scoped to {@link #withInternalSnapshot}.
     */
    private static final ThreadLocal<Boolean> INTERNAL_SNAPSHOT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Runs {@code action} with the internal-snapshot {@code null}-face allowance enabled (re-entrant safe). */
    public static <T> T withInternalSnapshot(Supplier<T> action) {
        boolean previous = INTERNAL_SNAPSHOT.get();
        INTERNAL_SNAPSHOT.set(Boolean.TRUE);
        try {
            return action.get();
        } finally {
            INTERNAL_SNAPSHOT.set(previous);
        }
    }

    /** Loaded chunk containing {@code pos}, without loading or blocking. */
    static @Nullable LevelChunk loadedChunk(Level level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** Isolated box whose closed range contains {@code pos} (controller/ports/shell included). */
    public static @Nullable SealBox isolatedBoxAt(Level level, BlockPos pos) {
        LevelChunk chunk = loadedChunk(level, pos);
        if (chunk == null) {
            return null;
        }
        for (SealBox box : SealDataAccess.get(chunk).boxes()) {
            if (box.state().isIsolated() && box.contains(pos)) {
                return box;
            }
        }
        return null;
    }

    /** Isolated box for which {@code pos} is a protected member (contained, not controller/port). */
    public static @Nullable SealBox isolatedMemberBox(Level level, BlockPos pos) {
        SealBox box = isolatedBoxAt(level, pos);
        return box != null && box.isProtectedMember(pos) ? box : null;
    }

    /** {@code pos} is a protected member of an isolated box (§2.3.4 protection target). */
    public static boolean isIsolatedMember(Level level, BlockPos pos) {
        return isolatedMemberBox(level, pos) != null;
    }

    /**
     * True if an access from {@code accessor} to {@code target} crosses the boundary of an isolated box: either the
     * target is a protected member and the accessor is outside its box, or the accessor is a protected member and the
     * target is outside the accessor's box. Accesses inside the same box are always allowed.
     */
    public static boolean crossesBoundary(Level level, BlockPos target, BlockPos accessor) {
        if (isBypassed()) {
            return false;
        }
        SealBox targetBox = isolatedMemberBox(level, target);
        if (targetBox != null && !targetBox.contains(accessor)) {
            return true;
        }
        SealBox accessorBox = isolatedMemberBox(level, accessor);
        return accessorBox != null && !accessorBox.contains(target);
    }

    /**
     * §2.3.1 capability rule. {@code context} is the queried side for sided capabilities: the accessor is
     * {@code pos.relative(side)}. A {@code null} (or non-directional) context on an isolated member is refused.
     */
    public static boolean blocksCapability(Level level, BlockPos pos, @Nullable Object context) {
        if (isBypassed()) {
            return false;
        }
        if (context == null && INTERNAL_SNAPSHOT.get()) {
            return false;
        }
        if (context instanceof Direction side) {
            return crossesBoundary(level, pos, pos.relative(side));
        }
        return isIsolatedMember(level, pos);
    }

    /**
     * Piston / explosion style rule: {@code affected} lies in an isolated box that does not also contain
     * {@code source} (so machinery inside one box keeps working, everything crossing a boundary is refused).
     */
    public static boolean affectsForeignIsolatedBox(Level level, BlockPos source, BlockPos affected) {
        SealBox affectedBox = isolatedBoxAt(level, affected);
        if (affectedBox != null && !affectedBox.contains(source)) {
            return true;
        }
        SealBox sourceBox = isolatedBoxAt(level, source);
        return sourceBox != null && !sourceBox.contains(affected);
    }
}
