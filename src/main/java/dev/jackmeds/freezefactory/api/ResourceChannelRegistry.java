package dev.jackmeds.freezefactory.api;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Extensible resource channel SPI (CR-5, R3).
 * Ships active {@code freezefactory:item} implementation and natively reserves {@code freezefactory:fluid}
 * and {@code freezefactory:energy} schemas and executor slots without breaking existing {@link Recipe} contracts.
 */
public final class ResourceChannelRegistry {
    public static final Identifier ITEM_CHANNEL_ID = Identifier.fromNamespaceAndPath(FFLang.MODID, "item");
    public static final Identifier FLUID_CHANNEL_ID = Identifier.fromNamespaceAndPath(FFLang.MODID, "fluid");
    public static final Identifier ENERGY_CHANNEL_ID = Identifier.fromNamespaceAndPath(FFLang.MODID, "energy");

    public interface ChannelHandler<T> {
        Identifier id();

        Class<T> resourceType();

        Codec<T> resourceCodec();

        StreamCodec<RegistryFriendlyByteBuf, T> resourceStreamCodec();

        /** True when this channel has an active proxy port + executor runtime implementation. */
        boolean isActive();

        /** Extracts up to {@code amount} from {@code portPos} (or its buffer) inside {@code tx}. */
        long extract(ServerLevel level, BlockPos portPos, @Nullable Direction side, T resource, long amount,
                TransactionContext tx);

        /** Inserts up to {@code amount} into {@code portPos} (or its buffer) inside {@code tx}. */
        long insert(ServerLevel level, BlockPos portPos, @Nullable Direction side, T resource, long amount,
                TransactionContext tx);
    }

    /**
     * Executor slot metadata reserved per channel on multi-recipe / multi-channel executors.
     * {@code channelId} identifies the channel; {@code active} indicates whether transfers are executed in CR-5.
     */
    public record ExecutorChannelSlot(Identifier channelId, boolean active) {
        public ExecutorChannelSlot {
            Objects.requireNonNull(channelId, "channelId");
        }
    }

    public static final ChannelHandler<ItemResource> ITEM_CHANNEL = new ItemChannel();
    public static final ChannelHandler<FluidResource> RESERVED_FLUID_CHANNEL = new ReservedFluidChannel();
    public static final ChannelHandler<Long> RESERVED_ENERGY_CHANNEL = new ReservedEnergyChannel();

    private static final ConcurrentHashMap<Identifier, ChannelHandler<?>> HANDLERS = new ConcurrentHashMap<>();
    private static final Set<Identifier> RESERVED_IDS = ConcurrentHashMap.newKeySet();

    static {
        register(ITEM_CHANNEL);
        registerReserved(FLUID_CHANNEL_ID, RESERVED_FLUID_CHANNEL);
        registerReserved(ENERGY_CHANNEL_ID, RESERVED_ENERGY_CHANNEL);
    }

    private ResourceChannelRegistry() {
    }

    public static void register(ChannelHandler<?> handler) {
        Objects.requireNonNull(handler, "handler");
        HANDLERS.put(handler.id(), handler);
        if (handler.isActive()) {
            RESERVED_IDS.remove(handler.id());
        } else {
            RESERVED_IDS.add(handler.id());
        }
    }

    public static void registerReserved(Identifier id, ChannelHandler<?> placeholderHandler) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(placeholderHandler, "placeholderHandler");
        RESERVED_IDS.add(id);
        HANDLERS.putIfAbsent(id, placeholderHandler);
    }

    public static Optional<ChannelHandler<?>> get(Identifier id) {
        return Optional.ofNullable(HANDLERS.get(id));
    }

    @SuppressWarnings("unchecked")
    public static <T> Optional<ChannelHandler<T>> get(Identifier id, Class<T> type) {
        ChannelHandler<?> h = HANDLERS.get(id);
        if (h != null && type.isAssignableFrom(h.resourceType())) {
            return Optional.of((ChannelHandler<T>) h);
        }
        return Optional.empty();
    }

    public static boolean isKnownChannel(Identifier id) {
        return HANDLERS.containsKey(id) || RESERVED_IDS.contains(id);
    }

    public static boolean isActiveChannel(Identifier id) {
        ChannelHandler<?> h = HANDLERS.get(id);
        return h != null && h.isActive();
    }

    public static Collection<ChannelHandler<?>> all() {
        return Collections.unmodifiableCollection(HANDLERS.values());
    }

    public static Map<Identifier, ExecutorChannelSlot> createDefaultExecutorSlots() {
        Map<Identifier, ExecutorChannelSlot> slots = new LinkedHashMap<>();
        slots.put(ITEM_CHANNEL_ID, new ExecutorChannelSlot(ITEM_CHANNEL_ID, isActiveChannel(ITEM_CHANNEL_ID)));
        slots.put(FLUID_CHANNEL_ID, new ExecutorChannelSlot(FLUID_CHANNEL_ID, isActiveChannel(FLUID_CHANNEL_ID)));
        slots.put(ENERGY_CHANNEL_ID, new ExecutorChannelSlot(ENERGY_CHANNEL_ID, isActiveChannel(ENERGY_CHANNEL_ID)));
        for (Identifier id : HANDLERS.keySet()) {
            slots.putIfAbsent(id, new ExecutorChannelSlot(id, isActiveChannel(id)));
        }
        return Collections.unmodifiableMap(slots);
    }

    public static Map<Identifier, ExecutorChannelSlot> createExecutorSlotsFor(
            Collection<MultiblockDefinition.MultiRecipeEntry> entries,
            Map<Identifier, JsonElement> extraChannels) {
        Map<Identifier, ExecutorChannelSlot> slots = new LinkedHashMap<>(createDefaultExecutorSlots());
        if (entries != null) {
            for (MultiblockDefinition.MultiRecipeEntry entry : entries) {
                for (MultiblockDefinition.ChannelResourceSpec spec : entry.inputs()) {
                    slots.putIfAbsent(spec.type(), new ExecutorChannelSlot(spec.type(), isActiveChannel(spec.type())));
                }
                for (MultiblockDefinition.ChannelResourceSpec spec : entry.outputs()) {
                    slots.putIfAbsent(spec.type(), new ExecutorChannelSlot(spec.type(), isActiveChannel(spec.type())));
                }
                for (Identifier extraId : entry.extraChannels().keySet()) {
                    slots.putIfAbsent(extraId, new ExecutorChannelSlot(extraId, isActiveChannel(extraId)));
                }
            }
        }
        if (extraChannels != null) {
            for (Identifier extraId : extraChannels.keySet()) {
                slots.putIfAbsent(extraId, new ExecutorChannelSlot(extraId, isActiveChannel(extraId)));
            }
        }
        return Collections.unmodifiableMap(slots);
    }

    private static final class ItemChannel implements ChannelHandler<ItemResource> {
        @Override
        public Identifier id() {
            return ITEM_CHANNEL_ID;
        }

        @Override
        public Class<ItemResource> resourceType() {
            return ItemResource.class;
        }

        @Override
        public Codec<ItemResource> resourceCodec() {
            return ItemResource.CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ItemResource> resourceStreamCodec() {
            return ItemResource.STREAM_CODEC;
        }

        @Override
        public boolean isActive() {
            return true;
        }

        @Override
        public long extract(ServerLevel level, BlockPos portPos, @Nullable Direction side, ItemResource resource,
                long amount, TransactionContext tx) {
            if (amount <= 0L || resource.isEmpty()) {
                return 0L;
            }
            ResourceHandler<ItemResource> handler = resolveHandler(level, portPos, side);
            if (handler == null) {
                return 0L;
            }
            int chunk = (int) Math.min(Integer.MAX_VALUE, amount);
            return handler.extract(resource, chunk, tx);
        }

        @Override
        public long insert(ServerLevel level, BlockPos portPos, @Nullable Direction side, ItemResource resource,
                long amount, TransactionContext tx) {
            if (amount <= 0L || resource.isEmpty()) {
                return 0L;
            }
            ResourceHandler<ItemResource> handler = resolveHandler(level, portPos, side);
            if (handler == null) {
                return 0L;
            }
            int chunk = (int) Math.min(Integer.MAX_VALUE, amount);
            return handler.insert(resource, chunk, tx);
        }

        private static @Nullable ResourceHandler<ItemResource> resolveHandler(ServerLevel level, BlockPos pos,
                @Nullable Direction side) {
            if (level.getBlockEntity(pos) instanceof PortLedgerAccess port) {
                return port.getBufferHandler();
            }
            return level.getCapability(Capabilities.Item.BLOCK, pos, side);
        }
    }

    private static final class ReservedFluidChannel implements ChannelHandler<FluidResource> {
        @Override
        public Identifier id() {
            return FLUID_CHANNEL_ID;
        }

        @Override
        public Class<FluidResource> resourceType() {
            return FluidResource.class;
        }

        @Override
        public Codec<FluidResource> resourceCodec() {
            return FluidResource.CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, FluidResource> resourceStreamCodec() {
            return FluidResource.STREAM_CODEC;
        }

        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public long extract(ServerLevel level, BlockPos portPos, @Nullable Direction side, FluidResource resource,
                long amount, TransactionContext tx) {
            return 0L;
        }

        @Override
        public long insert(ServerLevel level, BlockPos portPos, @Nullable Direction side, FluidResource resource,
                long amount, TransactionContext tx) {
            return 0L;
        }
    }

    private static final class ReservedEnergyChannel implements ChannelHandler<Long> {
        private static final Identifier ENERGY_UNIT = ENERGY_CHANNEL_ID;

        @Override
        public Identifier id() {
            return ENERGY_UNIT;
        }

        @Override
        public Class<Long> resourceType() {
            return Long.class;
        }

        @Override
        public Codec<Long> resourceCodec() {
            return Codec.LONG;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, Long> resourceStreamCodec() {
            return ByteBufCodecs.VAR_LONG.cast();
        }

        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public long extract(ServerLevel level, BlockPos portPos, @Nullable Direction side, Long resource, long amount,
                TransactionContext tx) {
            return 0L;
        }

        @Override
        public long insert(ServerLevel level, BlockPos portPos, @Nullable Direction side, Long resource, long amount,
                TransactionContext tx) {
            return 0L;
        }
    }
}
