package dev.jackmeds.freezefactory.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NeoForge event posted during datapack reload (only when {@code kubejs} is loaded) allowing KubeJS scripts
 * or {@link KubeJSMultiblockProvider} plugins to register server-authoritative {@link MultiblockDefinition}s.
 */
public class KubeJSMultiblockEvent extends Event {
    private static final Logger LOGGER = LoggerFactory.getLogger(KubeJSMultiblockEvent.class);

    private final HolderLookup.@Nullable Provider registries;
    private final Map<Identifier, MultiblockDefinition> definitions = new LinkedHashMap<>();

    public KubeJSMultiblockEvent(HolderLookup.@Nullable Provider registries) {
        this.registries = registries;
    }

    public HolderLookup.@Nullable Provider getRegistries() {
        return registries;
    }

    public void registerDefinition(MultiblockDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        DataResult<MultiblockDefinition> validated = MultiblockDefinition.validate(definition);
        if (validated.error().isPresent()) {
            throw new IllegalArgumentException(validated.error().get().message());
        }
        Identifier id = definition.id().orElseThrow(() ->
                new IllegalArgumentException("KubeJS multiblock definition must declare an id"));
        definitions.put(id, definition);
    }

    public boolean registerJson(String id, String json) {
        if (id == null || id.isBlank() || json == null || json.isBlank()) {
            LOGGER.warn("[FreezeFactory/KubeJS] Ignoring empty multiblock registration for id '{}'", id);
            return false;
        }
        Identifier parsedId = Identifier.tryParse(id.trim());
        if (parsedId == null) {
            LOGGER.warn("[FreezeFactory/KubeJS] Invalid multiblock Identifier '{}'", id);
            return false;
        }
        try {
            JsonElement element = JsonParser.parseString(json);
            DynamicOps<JsonElement> ops = registries != null
                    ? RegistryOps.create(JsonOps.INSTANCE, registries)
                    : JsonOps.INSTANCE;
            DataResult<MultiblockDefinition> result = MultiblockDefinition.CODEC.parse(ops, element);
            if (result.error().isPresent()) {
                LOGGER.error("[FreezeFactory/KubeJS] Failed to parse multiblock '{}': {}",
                        parsedId, result.error().get().message());
                return false;
            }
            MultiblockDefinition def = result.result().orElseThrow().withId(parsedId);
            definitions.put(parsedId, def);
            return true;
        } catch (RuntimeException ex) {
            LOGGER.error("[FreezeFactory/KubeJS] Exception parsing multiblock JSON for '{}'", parsedId, ex);
            return false;
        }
    }

    public Builder create(String id) {
        return new Builder(this, id);
    }

    public Map<Identifier, MultiblockDefinition> getDefinitions() {
        return Collections.unmodifiableMap(definitions);
    }

    /** Fluent Java/Rhino-friendly builder for KubeJS scripts. */
    public static final class Builder {
        private final @Nullable KubeJSMultiblockEvent owner;
        private final Identifier id;
        private final List<List<String>> pattern = new ArrayList<>();
        private final Map<Character, MultiblockDefinition.BlockMatcher> key = new LinkedHashMap<>();
        private final List<MultiblockDefinition.MultiRecipeEntry> recipes = new ArrayList<>();
        private SealDisplayStyle displayStyle = SealDisplayStyle.MONOCHROME;
        private boolean allowUnsealToBlocks = true;
        private final Map<Identifier, JsonElement> extraChannels = new LinkedHashMap<>();

        Builder(@Nullable KubeJSMultiblockEvent owner, String id) {
            this.owner = owner;
            Identifier parsed = id == null ? null : Identifier.tryParse(id.trim());
            if (parsed == null) {
                throw new IllegalArgumentException("Invalid multiblock id: " + id);
            }
            this.id = parsed;
        }

        public Builder layer(List<String> rows) {
            Objects.requireNonNull(rows, "rows");
            pattern.add(List.copyOf(rows));
            return this;
        }

        public Builder pattern(List<List<String>> layers) {
            Objects.requireNonNull(layers, "layers");
            pattern.clear();
            for (List<String> layer : layers) {
                layer(layer);
            }
            return this;
        }

        public Builder where(String symbol, String blockOrTag) {
            return where(symbol, blockOrTag, Map.of());
        }

        public Builder where(String symbol, String blockOrTag, Map<String, String> properties) {
            if (symbol == null || symbol.length() != 1) {
                throw new IllegalArgumentException("Pattern key symbol must be a single character: " + symbol);
            }
            if (blockOrTag == null || blockOrTag.isBlank()) {
                throw new IllegalArgumentException("blockOrTag must not be blank");
            }
            char ch = symbol.charAt(0);
            if (ch == ' ') {
                throw new IllegalArgumentException("Space ' ' is reserved for air");
            }
            Optional<StatePropertiesPredicate> predicate = parsePropertiesPredicate(properties);
            String trimmed = blockOrTag.trim();
            if (trimmed.startsWith("#")) {
                Identifier tagId = Identifier.tryParse(trimmed.substring(1));
                if (tagId == null) {
                    throw new IllegalArgumentException("Invalid block tag id: " + trimmed);
                }
                key.put(ch, new MultiblockDefinition.BlockMatcher(
                        Optional.empty(),
                        Optional.of(TagKey.create(Registries.BLOCK, tagId)),
                        predicate));
            } else {
                Identifier blockId = Identifier.tryParse(trimmed);
                if (blockId == null) {
                    throw new IllegalArgumentException("Invalid block id: " + trimmed);
                }
                key.put(ch, new MultiblockDefinition.BlockMatcher(
                        Optional.of(blockId),
                        Optional.empty(),
                        predicate));
            }
            return this;
        }

        public Builder recipe(Map<String, ? extends Number> inputs, Map<String, ? extends Number> outputs, long ticks) {
            if (ticks <= 0L) {
                throw new IllegalArgumentException("Recipe ticks must be > 0");
            }
            List<MultiblockDefinition.ChannelResourceSpec> inSpecs = toItemSpecs(inputs);
            List<MultiblockDefinition.ChannelResourceSpec> outSpecs = toItemSpecs(outputs);
            recipes.add(new MultiblockDefinition.MultiRecipeEntry(
                    Optional.empty(), inSpecs, outSpecs, ticks, Map.of()));
            return this;
        }

        public Builder displayStyle(String styleName) {
            this.displayStyle = SealDisplayStyle.byName(styleName);
            return this;
        }

        public Builder allowUnsealToBlocks(boolean allow) {
            this.allowUnsealToBlocks = allow;
            return this;
        }

        public Builder extraChannel(String channelId, String json) {
            Identifier parsed = Identifier.tryParse(channelId);
            if (parsed == null) {
                throw new IllegalArgumentException("Invalid channel id: " + channelId);
            }
            extraChannels.put(parsed, JsonParser.parseString(json));
            return this;
        }

        public MultiblockDefinition build() {
            MultiblockDefinition def = new MultiblockDefinition(
                    Optional.of(id),
                    pattern,
                    key,
                    recipes,
                    displayStyle,
                    allowUnsealToBlocks,
                    extraChannels);
            DataResult<MultiblockDefinition> validated = MultiblockDefinition.validate(def);
            if (validated.error().isPresent()) {
                throw new IllegalArgumentException(validated.error().get().message());
            }
            return def;
        }

        public MultiblockDefinition buildAndRegister() {
            MultiblockDefinition def = build();
            if (owner != null) {
                owner.registerDefinition(def);
            } else {
                KubeJSBridge.registerMultiblock(def);
            }
            return def;
        }

        private static Optional<StatePropertiesPredicate> parsePropertiesPredicate(
                @Nullable Map<String, String> properties) {
            if (properties == null || properties.isEmpty()) {
                return Optional.empty();
            }
            JsonObject obj = new JsonObject();
            properties.forEach(obj::addProperty);
            return StatePropertiesPredicate.CODEC.parse(JsonOps.INSTANCE, obj)
                    .resultOrPartial(err -> {
                        throw new IllegalArgumentException("Invalid block state properties: " + err);
                    });
        }

        private static List<MultiblockDefinition.ChannelResourceSpec> toItemSpecs(
                @Nullable Map<String, ? extends Number> items) {
            if (items == null || items.isEmpty()) {
                return List.of();
            }
            List<MultiblockDefinition.ChannelResourceSpec> specs = new ArrayList<>(items.size());
            for (Map.Entry<String, ? extends Number> entry : items.entrySet()) {
                Identifier itemId = Identifier.tryParse(entry.getKey());
                if (itemId == null) {
                    throw new IllegalArgumentException("Invalid item id: " + entry.getKey());
                }
                Item item = BuiltInRegistries.ITEM.getValue(itemId);
                if (item == Items.AIR && !itemId.equals(Identifier.withDefaultNamespace("air"))) {
                    throw new IllegalArgumentException("Unknown item id: " + itemId);
                }
                long count = entry.getValue().longValue();
                if (count <= 0L) {
                    throw new IllegalArgumentException("Item count must be > 0 for " + itemId);
                }
                specs.add(MultiblockDefinition.ChannelResourceSpec.ofItem(ItemResource.of(item), count));
            }
            return specs;
        }
    }
}
