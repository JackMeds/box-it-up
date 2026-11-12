package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A rejection reason plus at most {@link #MAX_POSITIONS} offending block positions (PLAN §2.2).
 * The canonical constructor truncates silently and stores immutable copies.
 */
public record RejectDiagnostic(RejectReason reason, List<BlockPos> positions) {
    public static final int MAX_POSITIONS = 8;

    public static final MapCodec<RejectDiagnostic> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            RejectReason.CODEC.fieldOf("reason").forGetter(RejectDiagnostic::reason),
            BlockPos.CODEC.listOf().optionalFieldOf("positions", List.of()).forGetter(RejectDiagnostic::positions)
    ).apply(i, RejectDiagnostic::new));
    public static final Codec<RejectDiagnostic> CODEC = MAP_CODEC.codec();
    public static final StreamCodec<ByteBuf, RejectDiagnostic> STREAM_CODEC = StreamCodec.composite(
            RejectReason.STREAM_CODEC, RejectDiagnostic::reason,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_POSITIONS)), RejectDiagnostic::positions,
            RejectDiagnostic::new);

    public RejectDiagnostic {
        Objects.requireNonNull(reason, "reason");
        positions = truncate(positions);
    }

    public static RejectDiagnostic of(RejectReason reason) {
        return new RejectDiagnostic(reason, List.of());
    }

    public static RejectDiagnostic of(RejectReason reason, BlockPos... positions) {
        return new RejectDiagnostic(reason, List.of(positions));
    }

    public static RejectDiagnostic of(RejectReason reason, Collection<BlockPos> positions) {
        return new RejectDiagnostic(reason, List.copyOf(positions));
    }

    /** First offending position, if any (used for the Jade / chat one-liner). */
    public java.util.Optional<BlockPos> firstPosition() {
        return positions.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(positions.getFirst());
    }

    private static List<BlockPos> truncate(List<BlockPos> in) {
        if (in == null || in.isEmpty()) {
            return List.of();
        }
        List<BlockPos> out = new ArrayList<>(Math.min(in.size(), MAX_POSITIONS));
        for (BlockPos p : in) {
            if (out.size() >= MAX_POSITIONS) {
                break;
            }
            if (p != null) {
                out.add(p.immutable());
            }
        }
        return List.copyOf(out);
    }
}
