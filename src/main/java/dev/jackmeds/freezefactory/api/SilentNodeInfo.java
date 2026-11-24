package dev.jackmeds.freezefactory.api;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Runtime metadata for a position managed by the silent auto-takeover engine (CR-3).
 */
public record SilentNodeInfo(
        BlockPos pos,
        SilentMode mode,
        BlockPos anchorPos,
        int clusterSize,
        Optional<Recipe> recipe) {

    public static final StreamCodec<RegistryFriendlyByteBuf, SilentNodeInfo> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SilentNodeInfo::pos,
            SilentMode.STREAM_CODEC, SilentNodeInfo::mode,
            BlockPos.STREAM_CODEC, SilentNodeInfo::anchorPos,
            ByteBufCodecs.VAR_INT, SilentNodeInfo::clusterSize,
            ByteBufCodecs.optional(Recipe.STREAM_CODEC), SilentNodeInfo::recipe,
            SilentNodeInfo::new);

    public SilentNodeInfo {
        pos = Objects.requireNonNull(pos, "pos").immutable();
        mode = mode == null ? SilentMode.NONE : mode;
        anchorPos = anchorPos == null ? pos : anchorPos.immutable();
        clusterSize = Math.max(1, clusterSize);
        recipe = recipe == null ? Optional.empty() : recipe;
    }
}
