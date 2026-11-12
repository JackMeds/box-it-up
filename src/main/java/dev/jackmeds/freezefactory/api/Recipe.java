package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Measured black box recipe (PLAN §2.5.4): over {@code ticks} game ticks the line consumes {@code inputs} and
 * produces {@code outputs}. Maps are immutable, insertion ordered and contain only strictly positive counts.
 *
 * @throws IllegalArgumentException if {@code ticks <= 0} or any count is negative
 */
public record Recipe(Map<ItemResource, Long> inputs, Map<ItemResource, Long> outputs, long ticks) {
    public static final MapCodec<Recipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceCounts.CODEC.optionalFieldOf("inputs", Map.of()).forGetter(Recipe::inputs),
            ResourceCounts.CODEC.optionalFieldOf("outputs", Map.of()).forGetter(Recipe::outputs),
            Codec.LONG.fieldOf("ticks").forGetter(Recipe::ticks)
    ).apply(i, Recipe::new));
    public static final Codec<Recipe> CODEC = MAP_CODEC.codec();
    public static final StreamCodec<RegistryFriendlyByteBuf, Recipe> STREAM_CODEC = StreamCodec.composite(
            ResourceCounts.STREAM_CODEC, Recipe::inputs,
            ResourceCounts.STREAM_CODEC, Recipe::outputs,
            ByteBufCodecs.VAR_LONG, Recipe::ticks,
            Recipe::new);

    public Recipe {
        if (ticks <= 0) {
            throw new IllegalArgumentException("Recipe ticks must be > 0, got " + ticks);
        }
        inputs = ResourceCounts.normalize(inputs);
        outputs = ResourceCounts.normalize(outputs);
        inputs.forEach(Recipe::checkPositive);
        outputs.forEach(Recipe::checkPositive);
    }

    /** {@code inputs[r] * 1200.0 / ticks} (items per real-time minute at 20 TPS). */
    public double inputsPerMinute(ItemResource resource) {
        return ResourceCounts.get(inputs, resource) * 1200.0 / ticks;
    }

    /** {@code outputs[r] * 1200.0 / ticks}. */
    public double outputsPerMinute(ItemResource resource) {
        return ResourceCounts.get(outputs, resource) * 1200.0 / ticks;
    }

    /** Cumulative target {@code floor(inputs[r] * t / ticks)} used by the executor (PLAN §2.5.5). */
    public long inputTargetAt(ItemResource resource, long t) {
        return Math.floorDiv(ResourceCounts.get(inputs, resource) * t, ticks);
    }

    /** Cumulative target {@code floor(outputs[r] * t / ticks)} used by the executor (PLAN §2.5.5). */
    public long outputTargetAt(ItemResource resource, long t) {
        return Math.floorDiv(ResourceCounts.get(outputs, resource) * t, ticks);
    }

    private static void checkPositive(ItemResource r, Long v) {
        if (v <= 0L) {
            throw new IllegalArgumentException("Recipe counts must be > 0: " + r + " -> " + v);
        }
    }
}
