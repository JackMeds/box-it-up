package dev.jackmeds.freezefactory.api;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Datapack multiblock template definition loaded from {@code data/<ns>/freezefactory/multiblocks/<id>.json} (CR-5).
 */
public record MultiblockDefinition(
        Optional<Identifier> id,
        List<List<String>> pattern,
        Map<Character, BlockMatcher> key,
        List<MultiRecipeEntry> recipes,
        SealDisplayStyle defaultDisplayStyle,
        boolean allowUnsealToBlocks,
        Map<Identifier, JsonElement> extraChannels) {

    public record BlockMatcher(
            Optional<Identifier> blockId,
            Optional<TagKey<Block>> tag,
            Optional<StatePropertiesPredicate> properties) {

        private static final Codec<BlockMatcher> STRING_CODEC = Codec.STRING.comapFlatMap(raw -> {
            if (raw.startsWith("#")) {
                return Identifier.read(raw.substring(1)).map(id ->
                        new BlockMatcher(Optional.empty(), Optional.of(TagKey.create(Registries.BLOCK, id)), Optional.empty()));
            }
            return Identifier.read(raw).map(id ->
                    new BlockMatcher(Optional.of(id), Optional.empty(), Optional.empty()));
        }, m -> m.tag().map(t -> "#" + t.location()).orElseGet(() -> m.blockId().map(Identifier::toString).orElse("minecraft:air")));

        private static final Codec<TagKey<Block>> FLEXIBLE_TAG_CODEC = Codec.STRING.comapFlatMap(
                s -> Identifier.read(s.startsWith("#") ? s.substring(1) : s).map(id -> TagKey.create(Registries.BLOCK, id)),
                t -> "#" + t.location());

        private record RawBlockMatcher(
                Optional<Identifier> blockId,
                Optional<TagKey<Block>> tag,
                Optional<StatePropertiesPredicate> properties) {
        }

        private static final Codec<BlockMatcher> OBJECT_CODEC = RecordCodecBuilder.<RawBlockMatcher>create(i -> i.group(
                Identifier.CODEC.optionalFieldOf("block").forGetter(RawBlockMatcher::blockId),
                FLEXIBLE_TAG_CODEC.optionalFieldOf("tag").forGetter(RawBlockMatcher::tag),
                StatePropertiesPredicate.CODEC.optionalFieldOf("properties").forGetter(RawBlockMatcher::properties)
        ).apply(i, RawBlockMatcher::new)).flatXmap(
                raw -> {
                    if (raw.blockId().isPresent() == raw.tag().isPresent()) {
                        return DataResult.error(() -> "BlockMatcher must specify exactly one of 'block' or 'tag'");
                    }
                    return DataResult.success(new BlockMatcher(raw.blockId(), raw.tag(), raw.properties()));
                },
                m -> DataResult.success(new RawBlockMatcher(m.blockId(), m.tag(), m.properties())));

        public static final Codec<BlockMatcher> CODEC = Codec.either(STRING_CODEC, OBJECT_CODEC).xmap(
                Either::unwrap,
                m -> m.properties().isEmpty() ? Either.left(m) : Either.right(m));

        public BlockMatcher {
            blockId = blockId == null ? Optional.empty() : blockId;
            tag = tag == null ? Optional.empty() : tag;
            properties = properties == null ? Optional.empty() : properties;
            if (blockId.isPresent() == tag.isPresent()) {
                throw new IllegalArgumentException("BlockMatcher must specify exactly one of blockId or tag");
            }
        }

        public static BlockMatcher ofBlock(Identifier blockId) {
            return new BlockMatcher(Optional.of(blockId), Optional.empty(), Optional.empty());
        }

        public static BlockMatcher ofTag(TagKey<Block> tag) {
            return new BlockMatcher(Optional.empty(), Optional.of(tag), Optional.empty());
        }

        /** Tests canonical-orientation state against blockId/tag and optional StatePropertiesPredicate. */
        public boolean matches(BlockState canonicalState) {
            boolean blockMatches = tag.map(canonicalState::is)
                    .orElseGet(() -> blockId.map(id -> BuiltInRegistries.BLOCK.getKey(canonicalState.getBlock()).equals(id))
                            .orElse(false));
            if (!blockMatches) {
                return false;
            }
            return properties.map(pred -> pred.matches(canonicalState)).orElse(true);
        }
    }

    public record ChannelResourceSpec(
            Identifier type,
            Optional<ItemResource> resource,
            Optional<FluidResource> fluid,
            long count,
            Optional<JsonElement> extra) {

        public static final Codec<ChannelResourceSpec> CODEC = RecordCodecBuilder.<ChannelResourceSpec>create(i -> i.group(
                Identifier.CODEC.optionalFieldOf("type", ResourceChannelRegistry.ITEM_CHANNEL_ID)
                        .forGetter(ChannelResourceSpec::type),
                ItemResource.CODEC.optionalFieldOf("resource").forGetter(ChannelResourceSpec::resource),
                FluidResource.CODEC.optionalFieldOf("fluid").forGetter(ChannelResourceSpec::fluid),
                ExtraCodecs.POSITIVE_LONG.fieldOf("count").forGetter(ChannelResourceSpec::count),
                ExtraCodecs.JSON.optionalFieldOf("extra").forGetter(ChannelResourceSpec::extra)
        ).apply(i, ChannelResourceSpec::new)).validate(spec -> {
            if (!ResourceChannelRegistry.isKnownChannel(spec.type())) {
                return DataResult.error(() -> "Unknown resource channel type: " + spec.type());
            }
            if (spec.type().equals(ResourceChannelRegistry.ITEM_CHANNEL_ID) && spec.resource().isEmpty()) {
                return DataResult.error(() -> "Channel 'freezefactory:item' requires 'resource'");
            }
            return DataResult.success(spec);
        });

        public static final StreamCodec<RegistryFriendlyByteBuf, ChannelResourceSpec> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, ChannelResourceSpec::type,
                ByteBufCodecs.optional(ItemResource.STREAM_CODEC), ChannelResourceSpec::resource,
                ByteBufCodecs.optional(FluidResource.STREAM_CODEC), ChannelResourceSpec::fluid,
                ByteBufCodecs.VAR_LONG, ChannelResourceSpec::count,
                ByteBufCodecs.optional(ByteBufCodecs.lenientJson(65536)), ChannelResourceSpec::extra,
                ChannelResourceSpec::new);

        public ChannelResourceSpec {
            type = type == null ? ResourceChannelRegistry.ITEM_CHANNEL_ID : type;
            resource = resource == null ? Optional.empty() : resource;
            fluid = fluid == null ? Optional.empty() : fluid;
            if (count <= 0L) {
                throw new IllegalArgumentException("ChannelResourceSpec count must be > 0, got " + count);
            }
            extra = extra == null ? Optional.empty() : extra;
        }

        public static ChannelResourceSpec ofItem(ItemResource item, long count) {
            return new ChannelResourceSpec(ResourceChannelRegistry.ITEM_CHANNEL_ID, Optional.of(item),
                    Optional.empty(), count, Optional.empty());
        }
    }

    public record MultiRecipeEntry(
            Optional<String> name,
            List<ChannelResourceSpec> inputs,
            List<ChannelResourceSpec> outputs,
            long ticks,
            Map<Identifier, JsonElement> extraChannels) {

        public static final Codec<MultiRecipeEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("name").forGetter(MultiRecipeEntry::name),
                ChannelResourceSpec.CODEC.listOf().optionalFieldOf("inputs", List.of()).forGetter(MultiRecipeEntry::inputs),
                ChannelResourceSpec.CODEC.listOf().optionalFieldOf("outputs", List.of()).forGetter(MultiRecipeEntry::outputs),
                ExtraCodecs.POSITIVE_LONG.fieldOf("ticks").forGetter(MultiRecipeEntry::ticks),
                Codec.unboundedMap(Identifier.CODEC, ExtraCodecs.JSON)
                        .optionalFieldOf("extra_channels", Map.of())
                        .forGetter(MultiRecipeEntry::extraChannels)
        ).apply(i, MultiRecipeEntry::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, MultiRecipeEntry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8), MultiRecipeEntry::name,
                ChannelResourceSpec.STREAM_CODEC.apply(ByteBufCodecs.list()), MultiRecipeEntry::inputs,
                ChannelResourceSpec.STREAM_CODEC.apply(ByteBufCodecs.list()), MultiRecipeEntry::outputs,
                ByteBufCodecs.VAR_LONG, MultiRecipeEntry::ticks,
                ByteBufCodecs.<RegistryFriendlyByteBuf, Identifier, JsonElement, Map<Identifier, JsonElement>>map(
                        LinkedHashMap::new, Identifier.STREAM_CODEC, ByteBufCodecs.lenientJson(65536)),
                MultiRecipeEntry::extraChannels,
                MultiRecipeEntry::new);

        public MultiRecipeEntry {
            name = name == null ? Optional.empty() : name;
            inputs = inputs == null ? List.of() : List.copyOf(inputs);
            outputs = outputs == null ? List.of() : List.copyOf(outputs);
            if (ticks <= 0L) {
                throw new IllegalArgumentException("MultiRecipeEntry ticks must be > 0, got " + ticks);
            }
            extraChannels = extraChannels == null ? Map.of() : Map.copyOf(extraChannels);
        }

        /** Extracts all {@code freezefactory:item} entries into a legacy-compatible {@link Recipe}. */
        public Recipe toItemRecipe() {
            Map<ItemResource, Long> inMap = new LinkedHashMap<>();
            for (ChannelResourceSpec spec : inputs) {
                if (spec.type().equals(ResourceChannelRegistry.ITEM_CHANNEL_ID) && spec.resource().isPresent()) {
                    inMap.merge(spec.resource().get(), spec.count(), Long::sum);
                }
            }
            Map<ItemResource, Long> outMap = new LinkedHashMap<>();
            for (ChannelResourceSpec spec : outputs) {
                if (spec.type().equals(ResourceChannelRegistry.ITEM_CHANNEL_ID) && spec.resource().isPresent()) {
                    outMap.merge(spec.resource().get(), spec.count(), Long::sum);
                }
            }
            return new Recipe(inMap, outMap, ticks);
        }

        public static MultiRecipeEntry fromItemRecipe(Recipe recipe) {
            List<ChannelResourceSpec> inList = new ArrayList<>(recipe.inputs().size());
            recipe.inputs().forEach((r, c) -> inList.add(ChannelResourceSpec.ofItem(r, c)));
            List<ChannelResourceSpec> outList = new ArrayList<>(recipe.outputs().size());
            recipe.outputs().forEach((r, c) -> outList.add(ChannelResourceSpec.ofItem(r, c)));
            return new MultiRecipeEntry(Optional.empty(), inList, outList, recipe.ticks(), Map.of());
        }
    }

    private static final Codec<Character> CHAR_KEY_CODEC = Codec.STRING.comapFlatMap(
            s -> s.length() == 1 ? DataResult.success(s.charAt(0))
                    : DataResult.error(() -> "Pattern key must be a single character, got: '" + s + "'"),
            String::valueOf);

    public static final MapCodec<MultiblockDefinition> MAP_CODEC = RecordCodecBuilder.<MultiblockDefinition>mapCodec(i -> i.group(
            Identifier.CODEC.optionalFieldOf("id").forGetter(MultiblockDefinition::id),
            Codec.STRING.listOf().listOf().fieldOf("pattern").forGetter(MultiblockDefinition::pattern),
            Codec.unboundedMap(CHAR_KEY_CODEC, BlockMatcher.CODEC).fieldOf("key").forGetter(MultiblockDefinition::key),
            MultiRecipeEntry.CODEC.listOf().fieldOf("recipes").forGetter(MultiblockDefinition::recipes),
            SealDisplayStyle.CODEC.optionalFieldOf("default_display_style", SealDisplayStyle.MONOCHROME)
                    .forGetter(MultiblockDefinition::defaultDisplayStyle),
            Codec.BOOL.optionalFieldOf("allow_unseal_to_blocks", true)
                    .forGetter(MultiblockDefinition::allowUnsealToBlocks),
            Codec.unboundedMap(Identifier.CODEC, ExtraCodecs.JSON)
                    .optionalFieldOf("extra_channels", Map.of())
                    .forGetter(MultiblockDefinition::extraChannels)
    ).apply(i, MultiblockDefinition::new)).validate(MultiblockDefinition::validate);

    public static final Codec<MultiblockDefinition> CODEC = MAP_CODEC.codec();

    public MultiblockDefinition {
        id = id == null ? Optional.empty() : id;
        pattern = pattern == null ? List.of() : pattern.stream().map(List::copyOf).toList();
        key = key == null ? Map.of() : Map.copyOf(key);
        recipes = recipes == null ? List.of() : List.copyOf(recipes);
        defaultDisplayStyle = defaultDisplayStyle == null ? SealDisplayStyle.MONOCHROME : defaultDisplayStyle;
        extraChannels = extraChannels == null ? Map.of() : Map.copyOf(extraChannels);
    }

    public MultiblockDefinition withId(Identifier id) {
        return new MultiblockDefinition(Optional.of(id), pattern, key, recipes,
                defaultDisplayStyle, allowUnsealToBlocks, extraChannels);
    }

    public BlockPos size() {
        if (pattern.isEmpty() || pattern.getFirst().isEmpty()) {
            return BlockPos.ZERO;
        }
        return new BlockPos(pattern.getFirst().getFirst().length(), pattern.size(), pattern.getFirst().size());
    }

    public List<Recipe> toItemRecipes() {
        return recipes.stream().map(MultiRecipeEntry::toItemRecipe).toList();
    }

    public static DataResult<MultiblockDefinition> validate(MultiblockDefinition def) {
        return validatePatternAndKeys(def);
    }

    private static DataResult<MultiblockDefinition> validatePatternAndKeys(MultiblockDefinition def) {
        if (def.pattern().isEmpty() || def.pattern().size() > SealBox.MAX_EDGE) {
            return DataResult.error(() -> "Pattern Y layer count must be 1.." + SealBox.MAX_EDGE);
        }
        int sz = def.pattern().getFirst().size();
        if (sz <= 0 || sz > SealBox.MAX_EDGE) {
            return DataResult.error(() -> "Pattern Z row count must be 1.." + SealBox.MAX_EDGE);
        }
        int sx = def.pattern().getFirst().getFirst().length();
        if (sx <= 0 || sx > SealBox.MAX_EDGE) {
            return DataResult.error(() -> "Pattern X width must be 1.." + SealBox.MAX_EDGE);
        }
        for (List<String> layer : def.pattern()) {
            if (layer.size() != sz) {
                return DataResult.error(() -> "Inconsistent pattern layer row count: expected " + sz + ", got " + layer.size());
            }
            for (String row : layer) {
                if (row.length() != sx) {
                    return DataResult.error(() -> "Inconsistent pattern row width: expected " + sx + ", got " + row.length());
                }
                for (int x = 0; x < row.length(); x++) {
                    char ch = row.charAt(x);
                    if (ch != ' ' && !def.key().containsKey(ch)) {
                        return DataResult.error(() -> "Pattern symbol '" + ch + "' is missing from 'key'");
                    }
                }
            }
        }
        if (def.recipes().isEmpty()) {
            return DataResult.error(() -> "MultiblockDefinition must contain at least one recipe");
        }
        return DataResult.success(def);
    }
}
