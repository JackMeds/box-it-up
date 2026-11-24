package dev.jackmeds.freezefactory.api;

import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * Silent background auto-optimization state of a block entity position (CR-3).
 */
public enum SilentMode implements StringRepresentable {
    NONE("none"),
    L1_IDLE_SLEEP("l1_idle_sleep"),
    L2_ACTIVE_VIRTUAL("l2_active_virtual"),
    EXEMPT("exempt");

    public static final StringRepresentable.EnumCodec<SilentMode> CODEC =
            StringRepresentable.fromEnum(SilentMode::values);
    public static final StreamCodec<ByteBuf, SilentMode> STREAM_CODEC =
            ByteBufCodecs.idMapper(id -> values()[id], Enum::ordinal);

    private final String serializedName;

    SilentMode(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public boolean isFrozenMode() {
        return this == L1_IDLE_SLEEP || this == L2_ACTIVE_VIRTUAL;
    }

    public String translationKey() {
        return FFLang.MODID + ".silent.mode." + name().toLowerCase(Locale.ROOT);
    }
}
