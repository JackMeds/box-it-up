package dev.jackmeds.freezefactory.registry;

import com.mojang.serialization.Codec;
import dev.jackmeds.freezefactory.api.ChunkSealData;
import dev.jackmeds.freezefactory.api.ChunkSilentData;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.core.AssemblerBlock;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintDuplicateRecipe;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlock;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.core.SealWrenchItem;
import dev.jackmeds.freezefactory.network.FFNetwork;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.profiling.PortBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/** Blocks, items, block entity types, chunk attachment, block tag and capabilities (PLAN §1.1 / §2.8.1). */
public final class FFRegistry {
    public static final String MODID = FFLang.MODID;

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MODID);
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);

    /** {@code freezefactory:seal_blacklist} (§2.1.4); entries maintained by S0-MODSCOUT. */
    public static final TagKey<Block> SEAL_BLACKLIST =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MODID, "seal_blacklist"));
    public static final TagKey<Block> BLUEPRINT_BLACKLIST =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MODID, "blueprint_blacklist"));
    public static final TagKey<Block> BLUEPRINT_WHITELIST =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MODID, "blueprint_whitelist"));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FactoryBlueprintData>> FACTORY_BLUEPRINT =
            DATA_COMPONENTS.registerComponentType("blueprint_data", builder -> builder
                    .persistent(FactoryBlueprintData.CODEC)
                    .networkSynchronized(FactoryBlueprintData.STREAM_CODEC)
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Identifier>> BLUEPRINT_ID =
            DATA_COMPONENTS.registerComponentType("blueprint_id", builder -> builder
                    .persistent(Identifier.CODEC)
                    .networkSynchronized(Identifier.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PackagedFactoryData>> PACKAGED_FACTORY_DATA =
            DATA_COMPONENTS.registerComponentType("packaged_factory_data", builder -> builder
                    .persistent(PackagedFactoryData.CODEC)
                    .networkSynchronized(PackagedFactoryData.STREAM_CODEC)
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PREVIEW_ROTATION =
            DATA_COMPONENTS.registerComponentType("preview_rotation", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredBlock<ControllerBlock> CONTROLLER = BLOCKS.registerBlock("controller",
            ControllerBlock::new, p -> p.strength(3.5F, 6.0F).requiresCorrectToolForDrops());
    public static final DeferredBlock<PortBlock> INPUT_PORT = BLOCKS.registerBlock("input_port",
            p -> new PortBlock(p, true), p -> p.strength(3.5F, 6.0F).requiresCorrectToolForDrops());
    public static final DeferredBlock<PortBlock> OUTPUT_PORT = BLOCKS.registerBlock("output_port",
            p -> new PortBlock(p, false), p -> p.strength(3.5F, 6.0F).requiresCorrectToolForDrops());
    public static final DeferredBlock<AssemblerBlock> ASSEMBLER = BLOCKS.registerBlock("assembler",
            AssemblerBlock::new, p -> p.strength(3.5F, 6.0F).requiresCorrectToolForDrops());

    public static final DeferredItem<BlockItem> CONTROLLER_ITEM = ITEMS.registerSimpleBlockItem(CONTROLLER);
    public static final DeferredItem<BlockItem> INPUT_PORT_ITEM = ITEMS.registerSimpleBlockItem(INPUT_PORT);
    public static final DeferredItem<BlockItem> OUTPUT_PORT_ITEM = ITEMS.registerSimpleBlockItem(OUTPUT_PORT);
    public static final DeferredItem<BlockItem> ASSEMBLER_ITEM = ITEMS.registerSimpleBlockItem(ASSEMBLER);
    public static final DeferredItem<SealWrenchItem> SEAL_WRENCH = ITEMS.registerItem("seal_wrench",
            SealWrenchItem::new, p -> p.stacksTo(1));
    public static final DeferredItem<BlueprintItem> BLUEPRINT = ITEMS.registerItem("blueprint",
            BlueprintItem::new, p -> p.stacksTo(16));
    public static final DeferredItem<PackagedFactoryItem> PACKAGED_FACTORY = ITEMS.registerItem("packaged_factory",
            PackagedFactoryItem::new, p -> p.stacksTo(1));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControllerBlockEntity>> CONTROLLER_BE =
            BLOCK_ENTITY_TYPES.register("controller",
                    () -> new BlockEntityType<>(ControllerBlockEntity::new, CONTROLLER.get()));
    /** Shared by input_port and output_port ({@link PortBlockEntity#isInputPort()} distinguishes them). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PortBlockEntity>> PORT_BE =
            BLOCK_ENTITY_TYPES.register("port",
                    () -> new BlockEntityType<>(PortBlockEntity::new, INPUT_PORT.get(), OUTPUT_PORT.get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AssemblerBlockEntity>> ASSEMBLER_BE =
            BLOCK_ENTITY_TYPES.register("assembler",
                    () -> new BlockEntityType<>(AssemblerBlockEntity::new, ASSEMBLER.get()));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BlueprintDuplicateRecipe>> BLUEPRINT_DUPLICATE_SERIALIZER =
            RECIPE_SERIALIZERS.register("blueprint_duplicate", () -> BlueprintDuplicateRecipe.SERIALIZER);

    /**
     * Chunk box registry (§2.8.1–2): persisted with {@link ChunkSealData#MAP_CODEC}, synced to tracking clients with
     * {@link ChunkSealData#STREAM_CODEC}. The client side of the sync also refreshes {@link ClientSealView}.
     */
    public static final AttachmentType<ChunkSealData> SEAL_CHUNK_DATA = AttachmentType
            .builder(() -> ChunkSealData.EMPTY)
            .serialize(ChunkSealData.MAP_CODEC)
            .sync(new SealDataSyncHandler())
            .build();
    public static final Supplier<AttachmentType<ChunkSealData>> SEAL_CHUNK_DATA_HOLDER =
            ATTACHMENT_TYPES.register("seal_chunk_data", () -> SEAL_CHUNK_DATA);

    /**
     * Chunk silent auto-takeover data (CR-3): persists exempt positions and syncs active silent nodes to clients.
     */
    public static final AttachmentType<ChunkSilentData> SILENT_CHUNK_DATA = AttachmentType
            .builder(() -> ChunkSilentData.EMPTY)
            .serialize(ChunkSilentData.MAP_CODEC)
            .sync(new SilentDataSyncHandler())
            .build();
    public static final Supplier<AttachmentType<ChunkSilentData>> SILENT_CHUNK_DATA_HOLDER =
            ATTACHMENT_TYPES.register("silent_chunk_data", () -> SILENT_CHUNK_DATA);

    private FFRegistry() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITY_TYPES.register(modBus);
        ATTACHMENT_TYPES.register(modBus);
        DATA_COMPONENTS.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        FFNetwork.register(modBus);
        modBus.addListener(FFRegistry::registerCapabilities);
        modBus.addListener(FFRegistry::buildCreativeTabs);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, PORT_BE.get(), PortBlockEntity::getSidedHandler);
        event.registerBlockEntity(Capabilities.Item.BLOCK, ASSEMBLER_BE.get(), AssemblerBlockEntity::getSidedHandler);
    }

    private static void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
            event.accept(CONTROLLER_ITEM.get());
            event.accept(INPUT_PORT_ITEM.get());
            event.accept(OUTPUT_PORT_ITEM.get());
            event.accept(ASSEMBLER_ITEM.get());
            event.accept(SEAL_WRENCH.get());
            event.accept(BLUEPRINT.get());
            event.accept(PACKAGED_FACTORY.get());
        }
    }

    /** Stream-codec sync that additionally mirrors every client-side receive into {@link ClientSealView}. */
    private static final class SealDataSyncHandler implements AttachmentSyncHandler<ChunkSealData> {
        @Override
        public void write(RegistryFriendlyByteBuf buf, ChunkSealData attachment, boolean initialSync) {
            ChunkSealData.STREAM_CODEC.encode(buf, attachment);
        }

        @Override
        public ChunkSealData read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable ChunkSealData previousValue) {
            ChunkSealData data = ChunkSealData.STREAM_CODEC.decode(buf);
            if (holder instanceof LevelChunk chunk && chunk.getLevel().isClientSide()) {
                ClientSealView.setCurrentDimension(chunk.getLevel().dimension());
                ClientSealView.updateClientChunk(chunk.getLevel().dimension(), chunk.getPos(), data);
            }
            return data;
        }
    }

    private static final class SilentDataSyncHandler implements AttachmentSyncHandler<ChunkSilentData> {
        @Override
        public void write(RegistryFriendlyByteBuf buf, ChunkSilentData attachment, boolean initialSync) {
            ChunkSilentData.STREAM_CODEC.encode(buf, attachment);
        }

        @Override
        public ChunkSilentData read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable ChunkSilentData previousValue) {
            ChunkSilentData data = ChunkSilentData.STREAM_CODEC.decode(buf);
            if (holder instanceof LevelChunk chunk && chunk.getLevel().isClientSide()) {
                ClientSilentView.updateClientChunk(chunk.getLevel().dimension(), chunk.getPos(), data);
            }
            return data;
        }
    }
}
