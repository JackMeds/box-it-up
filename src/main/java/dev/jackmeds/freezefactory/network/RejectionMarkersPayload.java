package dev.jackmeds.freezefactory.network;

import dev.jackmeds.freezefactory.api.FFLang;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C payload pushing Tier 2 anti-exploit and blueprint-match rejection coordinates to {@code ClientPreviewRenderer}
 * (CR-5 M4).
 */
public record RejectionMarkersPayload(BlockPos controllerPos, List<BlockPos> positions)
        implements CustomPacketPayload {
    public static final Type<RejectionMarkersPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FFLang.MODID, "rejection_markers"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RejectionMarkersPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    RejectionMarkersPayload::controllerPos,
                    BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()),
                    RejectionMarkersPayload::positions,
                    RejectionMarkersPayload::new);

    public RejectionMarkersPayload {
        controllerPos = controllerPos.immutable();
        positions = positions == null ? List.of() : positions.stream().map(BlockPos::immutable).toList();
    }

    @Override
    public Type<RejectionMarkersPayload> type() {
        return TYPE;
    }
}
