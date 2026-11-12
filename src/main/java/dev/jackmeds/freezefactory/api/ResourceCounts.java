package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Helpers for {@code Map<ItemResource, Long>} resource tallies (ledgers, snapshots, recipes).
 * <p>
 * {@link ItemResource} encodes as a map ({@code {id, components}}), so it cannot be a string map key; the
 * persistent form is therefore a list of {@code {resource, count}} entries. Empty resources and zero counts are
 * dropped on {@link #normalize(Map)}.
 */
public final class ResourceCounts {
    private record Entry(ItemResource resource, long count) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemResource.CODEC.fieldOf("resource").forGetter(Entry::resource),
                Codec.LONG.fieldOf("count").forGetter(Entry::count)
        ).apply(i, Entry::new));
    }

    /** Persistent codec (NBT / JSON safe). Decoded maps are immutable and normalized. */
    public static final Codec<Map<ItemResource, Long>> CODEC = Entry.CODEC.listOf().xmap(
            ResourceCounts::fromEntries, ResourceCounts::toEntries);

    /** Network codec. Decoded maps are immutable and normalized. */
    public static final StreamCodec<RegistryFriendlyByteBuf, Map<ItemResource, Long>> STREAM_CODEC =
            ByteBufCodecs.<RegistryFriendlyByteBuf, ItemResource, Long, Map<ItemResource, Long>>map(
                    LinkedHashMap::new, ItemResource.STREAM_CODEC, ByteBufCodecs.VAR_LONG)
                    .map(ResourceCounts::normalize, m -> m);

    private ResourceCounts() {
    }

    /** Immutable, insertion-ordered copy without empty resources or zero counts. */
    public static Map<ItemResource, Long> normalize(Map<ItemResource, Long> in) {
        if (in == null || in.isEmpty()) {
            return Map.of();
        }
        LinkedHashMap<ItemResource, Long> out = new LinkedHashMap<>();
        in.forEach((k, v) -> {
            if (k != null && !k.isEmpty() && v != null && v != 0L) {
                out.merge(k, v, Long::sum);
            }
        });
        out.values().removeIf(v -> v == 0L);
        return out.isEmpty() ? Map.of() : Collections.unmodifiableMap(out);
    }

    /** {@code a[r] + b[r]} for every resource, normalized. */
    public static Map<ItemResource, Long> add(Map<ItemResource, Long> a, Map<ItemResource, Long> b) {
        LinkedHashMap<ItemResource, Long> out = new LinkedHashMap<>(a);
        b.forEach((k, v) -> out.merge(k, v, Long::sum));
        return normalize(out);
    }

    /** {@code a[r] - b[r]} for every resource, normalized (may contain negative values). */
    public static Map<ItemResource, Long> subtract(Map<ItemResource, Long> a, Map<ItemResource, Long> b) {
        LinkedHashMap<ItemResource, Long> out = new LinkedHashMap<>(a);
        b.forEach((k, v) -> out.merge(k, -v, Long::sum));
        return normalize(out);
    }

    public static long get(Map<ItemResource, Long> counts, ItemResource resource) {
        Long v = counts.get(resource);
        return v == null ? 0L : v;
    }

    private static Map<ItemResource, Long> fromEntries(List<Entry> entries) {
        LinkedHashMap<ItemResource, Long> out = new LinkedHashMap<>();
        for (Entry e : entries) {
            out.merge(e.resource(), e.count(), Long::sum);
        }
        return normalize(out);
    }

    private static List<Entry> toEntries(Map<ItemResource, Long> map) {
        List<Entry> out = new ArrayList<>(map.size());
        map.forEach((k, v) -> {
            if (!k.isEmpty() && v != 0L) {
                out.add(new Entry(k, v));
            }
        });
        return out;
    }
}
