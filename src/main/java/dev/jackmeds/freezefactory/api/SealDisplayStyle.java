package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * Selectable visual representation for a manually sealed factory box (CR-4).
 * <ul>
 *   <li>{@link #MONOCHROME}: Time-Freeze Grayscale (desaturates sealed machines with no obstructing wall).</li>
 *   <li>{@link #ARMORED_CTM}: Connected Armored Shell (maximum client FPS; culls interior blocks).</li>
 *   <li>{@link #BARRIER_FORCEFIELD}: Scrolling glowing energy barrier over visible frozen machines.</li>
 *   <li>{@link #GLINT_OVERLAY}: Enchantment glint shimmer over visible frozen machines.</li>
 *   <li>{@link #FROST_SHELL}: Translucent connected frosted crystal casing.</li>
 *   <li>{@link #MINIMAL}: Minimal corner bracket wireframe outline.</li>
 * </ul>
 */
public enum SealDisplayStyle implements StringRepresentable {
    MONOCHROME("monochrome"),
    ARMORED_CTM("armored"),
    BARRIER_FORCEFIELD("barrier"),
    GLINT_OVERLAY("glint"),
    FROST_SHELL("frost"),
    MINIMAL("minimal");

    private static final SealDisplayStyle[] VALUES = values();

    public static final Codec<SealDisplayStyle> CODEC = StringRepresentable.fromEnum(SealDisplayStyle::values);
    public static final StreamCodec<ByteBuf, SealDisplayStyle> STREAM_CODEC =
            ByteBufCodecs.idMapper(SealDisplayStyle::byOrdinal, SealDisplayStyle::ordinal);

    private final String serializedName;

    SealDisplayStyle(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public String translationKey() {
        return FFLang.STYLE_PREFIX + serializedName;
    }

    public SealDisplayStyle next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public boolean cullsProtectedBlocks() {
        return this == MONOCHROME;
    }

    public boolean cullsInteriorOnly() {
        return this == ARMORED_CTM;
    }

    public static SealDisplayStyle byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : MONOCHROME;
    }

    public static SealDisplayStyle byName(String name) {
        if (name == null || name.isBlank()) {
            return MONOCHROME;
        }
        String norm = name.trim().toLowerCase(Locale.ROOT);
        for (SealDisplayStyle style : VALUES) {
            if (style.serializedName.equals(norm) || style.name().toLowerCase(Locale.ROOT).equals(norm)) {
                return style;
            }
        }
        return MONOCHROME;
    }
}
