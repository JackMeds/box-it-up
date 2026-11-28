package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Lossless packed factory snapshot stored in {@code DataComponentType<PackagedFactoryData>} (CR-5).
 * Stores BlockEntity NBT via {@code BlockEntity#saveWithoutMetadata} (preserving components/attachments/custom data
 * without stale world coordinates) and exact port buffer slots via value-equal {@link SlotEntry} records.
 */
public record PackagedFactoryData(
        BlockPos size,
        BlockPos controllerOffset,
        BlockPos inputPortOffset,
        Direction inputPortFacing,
        BlockPos outputPortOffset,
        Direction outputPortFacing,
        List<BlockState> palette,
        List<Integer> stateIndices,
        List<BlockEntitySnapshot> blockEntities,
        List<SlotEntry> inputPortBuffer,
        List<SlotEntry> outputPortBuffer,
        Recipe recipe,
        SealDisplayStyle displayStyle,
        Optional<Identifier> multiblockId) {

    public record BlockEntitySnapshot(BlockPos offset, CompoundTag tag) {
        public static final Codec<BlockEntitySnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("offset").forGetter(BlockEntitySnapshot::offset),
                CompoundTag.CODEC.fieldOf("tag").forGetter(BlockEntitySnapshot::tag)
        ).apply(i, BlockEntitySnapshot::new));

        public static final StreamCodec<ByteBuf, BlockEntitySnapshot> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, BlockEntitySnapshot::offset,
                ByteBufCodecs.COMPOUND_TAG, BlockEntitySnapshot::tag,
                BlockEntitySnapshot::new);

        public BlockEntitySnapshot {
            offset = Objects.requireNonNull(offset, "offset").immutable();
            tag = Objects.requireNonNull(tag, "tag").copy();
        }

        @Override
        public CompoundTag tag() {
            return tag.copy();
        }

        public CompoundTag tagCopy() {
            return tag.copy();
        }
    }

    public record SlotEntry(int slot, ItemResource resource, int count) {
        public static final Codec<SlotEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.NON_NEGATIVE_INT.fieldOf("slot").forGetter(SlotEntry::slot),
                ItemResource.CODEC.fieldOf("resource").forGetter(SlotEntry::resource),
                ExtraCodecs.POSITIVE_INT.fieldOf("count").forGetter(SlotEntry::count)
        ).apply(i, SlotEntry::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, SlotEntry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SlotEntry::slot,
                ItemResource.STREAM_CODEC, SlotEntry::resource,
                ByteBufCodecs.VAR_INT, SlotEntry::count,
                SlotEntry::new);

        public SlotEntry {
            if (slot < 0) {
                throw new IllegalArgumentException("slot must be >= 0, got " + slot);
            }
            Objects.requireNonNull(resource, "resource");
            if (resource.isEmpty()) {
                throw new IllegalArgumentException("SlotEntry resource must not be empty");
            }
            if (count <= 0) {
                throw new IllegalArgumentException("SlotEntry count must be > 0, got " + count);
            }
        }
    }

    private static final Codec<List<Integer>> INT_ARRAY_LIST_CODEC = Codec.INT_STREAM.xmap(
            stream -> stream.boxed().toList(),
            list -> list.stream().mapToInt(Integer::intValue));

    private static final StreamCodec<ByteBuf, BlockState> BLOCK_STATE_STREAM_CODEC =
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY);

    private record RawPackagedFactoryData(
            BlockPos size,
            BlockPos controllerOffset,
            BlockPos inputPortOffset,
            Direction inputPortFacing,
            BlockPos outputPortOffset,
            Direction outputPortFacing,
            List<BlockState> palette,
            List<Integer> stateIndices,
            List<BlockEntitySnapshot> blockEntities,
            List<SlotEntry> inputPortBuffer,
            List<SlotEntry> outputPortBuffer,
            Recipe recipe,
            SealDisplayStyle displayStyle,
            Optional<Identifier> multiblockId) {
    }

    public static final MapCodec<PackagedFactoryData> MAP_CODEC = RecordCodecBuilder.<RawPackagedFactoryData>mapCodec(i -> i.group(
            BlockPos.CODEC.fieldOf("size").forGetter(RawPackagedFactoryData::size),
            BlockPos.CODEC.fieldOf("controller_offset").forGetter(RawPackagedFactoryData::controllerOffset),
            BlockPos.CODEC.fieldOf("input_port_offset").forGetter(RawPackagedFactoryData::inputPortOffset),
            Direction.CODEC.fieldOf("input_port_facing").forGetter(RawPackagedFactoryData::inputPortFacing),
            BlockPos.CODEC.fieldOf("output_port_offset").forGetter(RawPackagedFactoryData::outputPortOffset),
            Direction.CODEC.fieldOf("output_port_facing").forGetter(RawPackagedFactoryData::outputPortFacing),
            BlockState.CODEC.listOf().fieldOf("palette").forGetter(RawPackagedFactoryData::palette),
            INT_ARRAY_LIST_CODEC.fieldOf("state_indices").forGetter(RawPackagedFactoryData::stateIndices),
            BlockEntitySnapshot.CODEC.listOf().optionalFieldOf("block_entities", List.of())
                    .forGetter(RawPackagedFactoryData::blockEntities),
            SlotEntry.CODEC.listOf().optionalFieldOf("input_port_buffer", List.of())
                    .forGetter(RawPackagedFactoryData::inputPortBuffer),
            SlotEntry.CODEC.listOf().optionalFieldOf("output_port_buffer", List.of())
                    .forGetter(RawPackagedFactoryData::outputPortBuffer),
            Recipe.CODEC.fieldOf("recipe").forGetter(RawPackagedFactoryData::recipe),
            SealDisplayStyle.CODEC.optionalFieldOf("display_style", SealDisplayStyle.MONOCHROME)
                    .forGetter(RawPackagedFactoryData::displayStyle),
            Identifier.CODEC.optionalFieldOf("multiblock_id").forGetter(RawPackagedFactoryData::multiblockId)
    ).apply(i, RawPackagedFactoryData::new)).flatXmap(
            raw -> {
                Optional<String> err = FactoryBlueprintData.findValidationError(
                        raw.size(),
                        raw.controllerOffset(),
                        raw.inputPortOffset(),
                        raw.outputPortOffset(),
                        raw.palette(),
                        raw.stateIndices());
                if (err.isPresent()) {
                    return DataResult.error(err::get);
                }
                return DataResult.success(new PackagedFactoryData(
                        raw.size(),
                        raw.controllerOffset(),
                        raw.inputPortOffset(),
                        raw.inputPortFacing(),
                        raw.outputPortOffset(),
                        raw.outputPortFacing(),
                        raw.palette(),
                        raw.stateIndices(),
                        raw.blockEntities(),
                        raw.inputPortBuffer(),
                        raw.outputPortBuffer(),
                        raw.recipe(),
                        raw.displayStyle(),
                        raw.multiblockId()));
            },
            data -> DataResult.success(new RawPackagedFactoryData(
                    data.size(),
                    data.controllerOffset(),
                    data.inputPortOffset(),
                    data.inputPortFacing(),
                    data.outputPortOffset(),
                    data.outputPortFacing(),
                    data.palette(),
                    data.stateIndices(),
                    data.blockEntities(),
                    data.inputPortBuffer(),
                    data.outputPortBuffer(),
                    data.recipe(),
                    data.displayStyle(),
                    data.multiblockId())));

    public static final Codec<PackagedFactoryData> CODEC = MAP_CODEC.codec();

    public static final StreamCodec<RegistryFriendlyByteBuf, PackagedFactoryData> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PackagedFactoryData::size,
            BlockPos.STREAM_CODEC, PackagedFactoryData::controllerOffset,
            BlockPos.STREAM_CODEC, PackagedFactoryData::inputPortOffset,
            Direction.STREAM_CODEC, PackagedFactoryData::inputPortFacing,
            BlockPos.STREAM_CODEC, PackagedFactoryData::outputPortOffset,
            Direction.STREAM_CODEC, PackagedFactoryData::outputPortFacing,
            BLOCK_STATE_STREAM_CODEC.apply(ByteBufCodecs.list()), PackagedFactoryData::palette,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), PackagedFactoryData::stateIndices,
            BlockEntitySnapshot.STREAM_CODEC.apply(ByteBufCodecs.list()), PackagedFactoryData::blockEntities,
            SlotEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), PackagedFactoryData::inputPortBuffer,
            SlotEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), PackagedFactoryData::outputPortBuffer,
            Recipe.STREAM_CODEC, PackagedFactoryData::recipe,
            SealDisplayStyle.STREAM_CODEC, PackagedFactoryData::displayStyle,
            ByteBufCodecs.optional(Identifier.STREAM_CODEC), PackagedFactoryData::multiblockId,
            PackagedFactoryData::new);

    public PackagedFactoryData {
        size = Objects.requireNonNull(size, "size").immutable();
        controllerOffset = Objects.requireNonNull(controllerOffset, "controllerOffset").immutable();
        inputPortOffset = Objects.requireNonNull(inputPortOffset, "inputPortOffset").immutable();
        inputPortFacing = Objects.requireNonNull(inputPortFacing, "inputPortFacing");
        outputPortOffset = Objects.requireNonNull(outputPortOffset, "outputPortOffset").immutable();
        outputPortFacing = Objects.requireNonNull(outputPortFacing, "outputPortFacing");
        palette = palette == null ? List.of() : List.copyOf(palette);
        stateIndices = stateIndices == null ? List.of() : List.copyOf(stateIndices);
        blockEntities = blockEntities == null ? List.of() : blockEntities.stream()
                .sorted(Comparator.comparingInt((BlockEntitySnapshot s) -> s.offset().getY())
                        .thenComparingInt(s -> s.offset().getZ())
                        .thenComparingInt(s -> s.offset().getX()))
                .toList();
        inputPortBuffer = inputPortBuffer == null ? List.of() : inputPortBuffer.stream()
                .sorted(Comparator.comparingInt(SlotEntry::slot))
                .toList();
        outputPortBuffer = outputPortBuffer == null ? List.of() : outputPortBuffer.stream()
                .sorted(Comparator.comparingInt(SlotEntry::slot))
                .toList();
        Objects.requireNonNull(recipe, "recipe");
        displayStyle = displayStyle == null ? SealDisplayStyle.MONOCHROME : displayStyle;
        multiblockId = multiblockId == null ? Optional.empty() : multiblockId;
        FactoryBlueprintData.validateDimensionsAndIndices(
                size, controllerOffset, inputPortOffset, outputPortOffset, palette, stateIndices);
    }

    public BlockState stateAt(int x, int y, int z) {
        if (x < 0 || x >= size.getX() || y < 0 || y >= size.getY() || z < 0 || z >= size.getZ()) {
            return Blocks.AIR.defaultBlockState();
        }
        return palette.get(stateIndices.get((y * size.getZ() + z) * size.getX() + x));
    }
}
