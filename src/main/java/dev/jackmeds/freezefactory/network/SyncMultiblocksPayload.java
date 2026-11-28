package dev.jackmeds.freezefactory.network;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntFunction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C payload syncing hydrated sealable datapack multiblock presets to {@code ClientMultiblockCache} (CR-5 M4).
 */
public record SyncMultiblocksPayload(Map<Identifier, FactoryBlueprintData> presets) implements CustomPacketPayload {
    public static final Type<SyncMultiblocksPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FFLang.MODID, "sync_multiblocks"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncMultiblocksPayload> STREAM_CODEC =
            ByteBufCodecs.map(
                            (IntFunction<Map<Identifier, FactoryBlueprintData>>) LinkedHashMap::new,
                            Identifier.STREAM_CODEC,
                            FactoryBlueprintData.STREAM_CODEC)
                    .map(SyncMultiblocksPayload::new, SyncMultiblocksPayload::presets);

    public SyncMultiblocksPayload {
        presets = presets == null ? Map.of() : Map.copyOf(presets);
    }

    @Override
    public Type<SyncMultiblocksPayload> type() {
        return TYPE;
    }
}
