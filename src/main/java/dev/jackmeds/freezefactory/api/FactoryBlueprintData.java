package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 structural blueprint snapshot (CR-5).
 * All offsets are relative to minPos=(0,0,0) in canonical Rotation.NONE orientation.
 * {@code stateIndices} is indexed in Y -> Z -> X row-major order: {@code (y * size.getZ() + z) * size.getX() + x}.
 */
public record FactoryBlueprintData(
        Optional<Identifier> blueprintId,
        Optional<String> label,
        BlockPos size,
        BlockPos controllerOffset,
        BlockPos inputPortOffset,
        Direction inputPortFacing,
        BlockPos outputPortOffset,
        Direction outputPortFacing,
        List<BlockState> palette,
        List<Integer> stateIndices,
        List<ResourceCount> bom,
        Recipe recipe,
        SealDisplayStyle displayStyle) {

    private static final Codec<List<Integer>> INT_ARRAY_LIST_CODEC = Codec.INT_STREAM.xmap(
            stream -> stream.boxed().toList(),
            list -> list.stream().mapToInt(Integer::intValue));

    private static final StreamCodec<ByteBuf, BlockState> BLOCK_STATE_STREAM_CODEC =
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY);

    private record RawFactoryBlueprintData(
            Optional<Identifier> blueprintId,
            Optional<String> label,
            BlockPos size,
            BlockPos controllerOffset,
            BlockPos inputPortOffset,
            Direction inputPortFacing,
            BlockPos outputPortOffset,
            Direction outputPortFacing,
            List<BlockState> palette,
            List<Integer> stateIndices,
            List<ResourceCount> bom,
            Recipe recipe,
            SealDisplayStyle displayStyle) {
    }

    public static final MapCodec<FactoryBlueprintData> MAP_CODEC = RecordCodecBuilder.<RawFactoryBlueprintData>mapCodec(i -> i.group(
            Identifier.CODEC.optionalFieldOf("blueprint_id").forGetter(RawFactoryBlueprintData::blueprintId),
            Codec.STRING.optionalFieldOf("label").forGetter(RawFactoryBlueprintData::label),
            BlockPos.CODEC.fieldOf("size").forGetter(RawFactoryBlueprintData::size),
            BlockPos.CODEC.fieldOf("controller_offset").forGetter(RawFactoryBlueprintData::controllerOffset),
            BlockPos.CODEC.fieldOf("input_port_offset").forGetter(RawFactoryBlueprintData::inputPortOffset),
            Direction.CODEC.fieldOf("input_port_facing").forGetter(RawFactoryBlueprintData::inputPortFacing),
            BlockPos.CODEC.fieldOf("output_port_offset").forGetter(RawFactoryBlueprintData::outputPortOffset),
            Direction.CODEC.fieldOf("output_port_facing").forGetter(RawFactoryBlueprintData::outputPortFacing),
            BlockState.CODEC.listOf().fieldOf("palette").forGetter(RawFactoryBlueprintData::palette),
            INT_ARRAY_LIST_CODEC.fieldOf("state_indices").forGetter(RawFactoryBlueprintData::stateIndices),
            ResourceCount.CODEC.listOf().optionalFieldOf("bom", List.of()).forGetter(RawFactoryBlueprintData::bom),
            Recipe.CODEC.fieldOf("recipe").forGetter(RawFactoryBlueprintData::recipe),
            SealDisplayStyle.CODEC.optionalFieldOf("display_style", SealDisplayStyle.MONOCHROME)
                    .forGetter(RawFactoryBlueprintData::displayStyle)
    ).apply(i, RawFactoryBlueprintData::new)).flatXmap(
            raw -> {
                Optional<String> err = findValidationError(
                        raw.size(),
                        raw.controllerOffset(),
                        raw.inputPortOffset(),
                        raw.outputPortOffset(),
                        raw.palette(),
                        raw.stateIndices());
                if (err.isPresent()) {
                    return DataResult.error(err::get);
                }
                return DataResult.success(new FactoryBlueprintData(
                        raw.blueprintId(),
                        raw.label(),
                        raw.size(),
                        raw.controllerOffset(),
                        raw.inputPortOffset(),
                        raw.inputPortFacing(),
                        raw.outputPortOffset(),
                        raw.outputPortFacing(),
                        raw.palette(),
                        raw.stateIndices(),
                        raw.bom(),
                        raw.recipe(),
                        raw.displayStyle()));
            },
            data -> DataResult.success(new RawFactoryBlueprintData(
                    data.blueprintId(),
                    data.label(),
                    data.size(),
                    data.controllerOffset(),
                    data.inputPortOffset(),
                    data.inputPortFacing(),
                    data.outputPortOffset(),
                    data.outputPortFacing(),
                    data.palette(),
                    data.stateIndices(),
                    data.bom(),
                    data.recipe(),
                    data.displayStyle())));

    public static final Codec<FactoryBlueprintData> CODEC = MAP_CODEC.codec();

    public static final StreamCodec<RegistryFriendlyByteBuf, FactoryBlueprintData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(Identifier.STREAM_CODEC), FactoryBlueprintData::blueprintId,
            ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8), FactoryBlueprintData::label,
            BlockPos.STREAM_CODEC, FactoryBlueprintData::size,
            BlockPos.STREAM_CODEC, FactoryBlueprintData::controllerOffset,
            BlockPos.STREAM_CODEC, FactoryBlueprintData::inputPortOffset,
            Direction.STREAM_CODEC, FactoryBlueprintData::inputPortFacing,
            BlockPos.STREAM_CODEC, FactoryBlueprintData::outputPortOffset,
            Direction.STREAM_CODEC, FactoryBlueprintData::outputPortFacing,
            BLOCK_STATE_STREAM_CODEC.apply(ByteBufCodecs.list()), FactoryBlueprintData::palette,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), FactoryBlueprintData::stateIndices,
            ResourceCount.STREAM_CODEC.apply(ByteBufCodecs.list()), FactoryBlueprintData::bom,
            Recipe.STREAM_CODEC, FactoryBlueprintData::recipe,
            SealDisplayStyle.STREAM_CODEC, FactoryBlueprintData::displayStyle,
            FactoryBlueprintData::new);

    public FactoryBlueprintData {
        blueprintId = blueprintId == null ? Optional.empty() : blueprintId;
        label = label == null ? Optional.empty() : label.filter(s -> !s.isBlank());
        size = Objects.requireNonNull(size, "size").immutable();
        controllerOffset = Objects.requireNonNull(controllerOffset, "controllerOffset").immutable();
        inputPortOffset = Objects.requireNonNull(inputPortOffset, "inputPortOffset").immutable();
        inputPortFacing = Objects.requireNonNull(inputPortFacing, "inputPortFacing");
        outputPortOffset = Objects.requireNonNull(outputPortOffset, "outputPortOffset").immutable();
        outputPortFacing = Objects.requireNonNull(outputPortFacing, "outputPortFacing");
        palette = palette == null ? List.of() : List.copyOf(palette);
        stateIndices = stateIndices == null ? List.of() : List.copyOf(stateIndices);
        bom = bom == null ? List.of() : List.copyOf(bom);
        Objects.requireNonNull(recipe, "recipe");
        displayStyle = displayStyle == null ? SealDisplayStyle.MONOCHROME : displayStyle;
        validateDimensionsAndIndices(size, controllerOffset, inputPortOffset, outputPortOffset, palette, stateIndices);
    }

    public int volume() {
        return size.getX() * size.getY() * size.getZ();
    }

    public int indexOf(int x, int y, int z) {
        return (y * size.getZ() + z) * size.getX() + x;
    }

    public boolean inBounds(BlockPos offset) {
        return inBounds(offset.getX(), offset.getY(), offset.getZ());
    }

    public boolean inBounds(int x, int y, int z) {
        return x >= 0 && x < size.getX() && y >= 0 && y < size.getY() && z >= 0 && z < size.getZ();
    }

    public BlockState stateAt(int x, int y, int z) {
        if (!inBounds(x, y, z)) {
            return Blocks.AIR.defaultBlockState();
        }
        return palette.get(stateIndices.get(indexOf(x, y, z)));
    }

    public BlockState stateAt(BlockPos offset) {
        return stateAt(offset.getX(), offset.getY(), offset.getZ());
    }

    public long totalBomItems() {
        long sum = 0L;
        for (ResourceCount rc : bom) {
            sum += rc.count();
        }
        return sum;
    }

    public static BlockPos rotatedSize(BlockPos size, Rotation rotation) {
        return switch (rotation) {
            case CLOCKWISE_90, COUNTERCLOCKWISE_90 -> new BlockPos(size.getZ(), size.getY(), size.getX());
            case NONE, CLOCKWISE_180 -> size;
        };
    }

    public static BlockPos rotateOffset(BlockPos offset, BlockPos size, Rotation rotation) {
        int x = offset.getX();
        int y = offset.getY();
        int z = offset.getZ();
        int sx = size.getX();
        int sz = size.getZ();
        return switch (rotation) {
            case NONE -> offset.immutable();
            case CLOCKWISE_90 -> new BlockPos(sz - 1 - z, y, x);
            case CLOCKWISE_180 -> new BlockPos(sx - 1 - x, y, sz - 1 - z);
            case COUNTERCLOCKWISE_90 -> new BlockPos(z, y, sx - 1 - x);
        };
    }

    public FactoryBlueprintData withBlueprintId(Identifier id) {
        return new FactoryBlueprintData(Optional.of(id), label, size, controllerOffset, inputPortOffset,
                inputPortFacing, outputPortOffset, outputPortFacing, palette, stateIndices, bom, recipe, displayStyle);
    }

    static Optional<String> findValidationError(
            BlockPos size,
            BlockPos controllerOffset,
            BlockPos inputPortOffset,
            BlockPos outputPortOffset,
            List<BlockState> palette,
            List<Integer> stateIndices) {
        int sx = size.getX();
        int sy = size.getY();
        int sz = size.getZ();
        if (sx <= 0 || sy <= 0 || sz <= 0 || sx > SealBox.MAX_EDGE || sy > SealBox.MAX_EDGE || sz > SealBox.MAX_EDGE) {
            return Optional.of("Invalid factory size: " + size);
        }
        long expectedVolume = (long) sx * (long) sy * (long) sz;
        if (stateIndices.size() != expectedVolume) {
            return Optional.of("stateIndices length " + stateIndices.size() + " != volume " + expectedVolume);
        }
        if (palette.isEmpty()) {
            return Optional.of("palette must not be empty");
        }
        for (int idx : stateIndices) {
            if (idx < 0 || idx >= palette.size()) {
                return Optional.of("palette index out of range: " + idx);
            }
        }
        Optional<String> err = checkInBoundsError(size, controllerOffset, "controllerOffset");
        if (err.isPresent()) {
            return err;
        }
        err = checkInBoundsError(size, inputPortOffset, "inputPortOffset");
        if (err.isPresent()) {
            return err;
        }
        return checkInBoundsError(size, outputPortOffset, "outputPortOffset");
    }

    static void validateDimensionsAndIndices(
            BlockPos size,
            BlockPos controllerOffset,
            BlockPos inputPortOffset,
            BlockPos outputPortOffset,
            List<BlockState> palette,
            List<Integer> stateIndices) {
        Optional<String> err = findValidationError(
                size, controllerOffset, inputPortOffset, outputPortOffset, palette, stateIndices);
        if (err.isPresent()) {
            throw new IllegalArgumentException(err.get());
        }
    }

    private static Optional<String> checkInBoundsError(BlockPos size, BlockPos pos, String name) {
        if (pos.getX() < 0 || pos.getX() >= size.getX()
                || pos.getY() < 0 || pos.getY() >= size.getY()
                || pos.getZ() < 0 || pos.getZ() >= size.getZ()) {
            return Optional.of(name + " " + pos + " out of bounds for size " + size);
        }
        return Optional.empty();
    }
}
