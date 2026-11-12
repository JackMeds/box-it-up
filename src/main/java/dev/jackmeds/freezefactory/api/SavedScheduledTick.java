package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * A block / fluid scheduled tick extracted from the level tick containers when a box is sealed (PLAN §2.4.2),
 * persisted in {@link SealBox#savedTicks()} and re-scheduled verbatim on unseal.
 *
 * @param pos            absolute block position of the tick
 * @param targetId       registry id of the {@code Block} (fluid == false) or {@code Fluid} (fluid == true)
 * @param fluid          true for the fluid tick container, false for the block tick container
 * @param remainingDelay {@code triggerTick - gameTime} at extraction time, clamped to &gt;= 0
 * @param priorityValue  {@code TickPriority#getValue()} of the original tick (Track A converts back)
 */
public record SavedScheduledTick(BlockPos pos, Identifier targetId, boolean fluid, int remainingDelay, int priorityValue) {
    public static final MapCodec<SavedScheduledTick> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(SavedScheduledTick::pos),
            Identifier.CODEC.fieldOf("target").forGetter(SavedScheduledTick::targetId),
            Codec.BOOL.optionalFieldOf("fluid", false).forGetter(SavedScheduledTick::fluid),
            Codec.INT.optionalFieldOf("delay", 0).forGetter(SavedScheduledTick::remainingDelay),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(SavedScheduledTick::priorityValue)
    ).apply(i, SavedScheduledTick::new));
    public static final Codec<SavedScheduledTick> CODEC = MAP_CODEC.codec();
    public static final StreamCodec<ByteBuf, SavedScheduledTick> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SavedScheduledTick::pos,
            Identifier.STREAM_CODEC, SavedScheduledTick::targetId,
            ByteBufCodecs.BOOL, SavedScheduledTick::fluid,
            ByteBufCodecs.VAR_INT, SavedScheduledTick::remainingDelay,
            ByteBufCodecs.VAR_INT, SavedScheduledTick::priorityValue,
            SavedScheduledTick::new);

    public SavedScheduledTick {
        pos = Objects.requireNonNull(pos, "pos").immutable();
        Objects.requireNonNull(targetId, "targetId");
        remainingDelay = Math.max(0, remainingDelay);
    }
}
