package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * Seal box state machine (PLAN §2.2).
 *
 * <pre>
 * state      | isolation | freeze | black box
 * INACTIVE   | off       | off    | off
 * AUDIT      | off       | off    | off
 * REJECTED   | off       | off    | off
 * PREWARM    | ON        | off    | off
 * SAMPLING   | ON        | off    | off
 * SEALED     | ON        | ON     | ON
 * </pre>
 *
 * Ordinals are part of the network contract (see {@link #STREAM_CODEC}); never reorder.
 */
public enum SealState implements StringRepresentable {
    INACTIVE("inactive"),
    AUDIT("audit"),
    PREWARM("prewarm"),
    SAMPLING("sampling"),
    SEALED("sealed"),
    REJECTED("rejected");

    private static final SealState[] VALUES = values();

    public static final Codec<SealState> CODEC = StringRepresentable.fromEnum(SealState::values);
    public static final StreamCodec<ByteBuf, SealState> STREAM_CODEC = ByteBufCodecs.idMapper(
            SealState::byOrdinal, SealState::ordinal);

    private final String serializedName;

    SealState(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    /** Boundary isolation active: PREWARM / SAMPLING / SEALED (PLAN §2.2 D2). */
    public boolean isIsolated() {
        return this == PREWARM || this == SAMPLING || this == SEALED;
    }

    /** Machines inside the box are frozen: SEALED only (PLAN §2.2 D2). */
    public boolean isFrozen() {
        return this == SEALED;
    }

    /** Black box executor drives the ports: SEALED only (PLAN §2.2). */
    public boolean isBlackBoxActive() {
        return this == SEALED;
    }

    /** PREWARM / SAMPLING: the profiler (Track B) is measuring. */
    public boolean isProfiling() {
        return this == PREWARM || this == SAMPLING;
    }

    /** Lang key, e.g. {@code freezefactory.state.sealed}. */
    public String translationKey() {
        return FFLang.STATE_PREFIX + serializedName;
    }

    /** Out-of-range ids decode to {@link #INACTIVE} (fail safe: nothing isolated, nothing frozen). */
    public static SealState byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : INACTIVE;
    }
}
