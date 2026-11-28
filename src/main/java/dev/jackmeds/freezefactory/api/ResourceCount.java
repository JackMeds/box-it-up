package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Immutable BOM or resource tally entry with structural equality for DataComponent comparison. */
public record ResourceCount(ItemResource resource, long count) {
    public static final Codec<ResourceCount> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemResource.CODEC.fieldOf("resource").forGetter(ResourceCount::resource),
            ExtraCodecs.POSITIVE_LONG.fieldOf("count").forGetter(ResourceCount::count)
    ).apply(i, ResourceCount::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResourceCount> STREAM_CODEC = StreamCodec.composite(
            ItemResource.STREAM_CODEC, ResourceCount::resource,
            ByteBufCodecs.VAR_LONG, ResourceCount::count,
            ResourceCount::new);

    public ResourceCount {
        Objects.requireNonNull(resource, "resource");
        if (resource.isEmpty()) {
            throw new IllegalArgumentException("ResourceCount resource must not be empty");
        }
        if (count <= 0L) {
            throw new IllegalArgumentException("ResourceCount count must be > 0, got " + count);
        }
    }
}
