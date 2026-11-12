package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * Exactly the 12 rejection reasons of PLAN §2.2. Ordinals are part of the network contract; never reorder.
 * The {@link #getSerializedName() serialized name} is the upper-case enum name (shown verbatim in Jade, e.g.
 * {@code BOUNDARY_LEAK}); {@link #translationKey()} gives the human readable lang key.
 */
public enum RejectReason implements StringRepresentable {
    /** §2.1.1 not exactly one unbound input_port + one unbound output_port in the controller's chunk column ±15. */
    PORTS_NOT_FOUND,
    /** §2.1.2 any axis length &gt; 16. */
    OUT_OF_BOUNDS,
    /** §2.1.2 box spans more than one chunk on x or z. */
    CROSS_CHUNK,
    /** §2.1.2 one of controller / ports is not on the AABB surface. */
    PORTS_NOT_ON_SURFACE,
    /** §2.1.2 overlaps another registered box. */
    OVERLAP,
    /** §2.1.3 non-player entity inside the box. */
    ENTITY_PRESENT,
    /** §2.1.4 block tagged {@code freezefactory:seal_blacklist} inside the box. */
    BLACKLISTED_BLOCK,
    /** §2.3 audit found a capability / hopper / comparator leak through the box surface. */
    BOUNDARY_LEAK,
    /** §2.5.4 sampling timed out without convergence (stall windows are the minority). */
    NOT_STEADY,
    /** §2.5.4 sampling timed out and stall windows were the majority. */
    STARVED,
    /** §2.5.3 same item with differing components moved in opposite directions between snapshots. */
    COMPONENT_DRIFT,
    /** §2.5.3 every net production P[r] &lt;= 0. */
    NO_NET_OUTPUT;

    private static final RejectReason[] VALUES = values();

    public static final Codec<RejectReason> CODEC = StringRepresentable.fromEnum(RejectReason::values);
    public static final StreamCodec<ByteBuf, RejectReason> STREAM_CODEC = ByteBufCodecs.idMapper(
            RejectReason::byOrdinal, RejectReason::ordinal);

    @Override
    public String getSerializedName() {
        return name();
    }

    /** Lang key, e.g. {@code freezefactory.reject.boundary_leak}. */
    public String translationKey() {
        return FFLang.REJECT_PREFIX + name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Out-of-range ids decode to {@link #BOUNDARY_LEAK} (fail safe: a rejection never becomes an acceptance). */
    public static RejectReason byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : BOUNDARY_LEAK;
    }
}
