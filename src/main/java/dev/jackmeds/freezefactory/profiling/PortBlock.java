package dev.jackmeds.freezefactory.profiling;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * input_port / output_port (PLAN §2.5.1). {@link #FACING} = the face pointing into the box; on placement it is the
 * player's nearest looking direction (looking at the machine while placing the port makes it face the machine).
 */
public class PortBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    private final boolean input;

    public PortBlock(BlockBehaviour.Properties properties, boolean input) {
        super(properties);
        this.input = input;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public boolean isInput() {
        return input;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (player.isShiftKeyDown() && player.getItemInHand(player.getUsedItemHand()).isEmpty()) {
            return tryRotatePort(state, level, pos, player);
        }
        return InteractionResult.PASS;
    }

    /** Rotates a port's inner facing unless its owning box is currently isolated or sealed (CR-3). */
    public static InteractionResult tryRotatePort(BlockState state, Level level, BlockPos pos, Player player) {
        Optional<SealBox> box = FFServices.query().boxAt(level, pos);
        if (box.isPresent() && box.get().state().isIsolated()) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable(FFLang.CHAT_PORT_LOCKED));
                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
                }
                return InteractionResult.FAIL;
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            Direction current = state.getValue(FACING);
            Direction[] dirs = Direction.values();
            Direction next = dirs[(current.ordinal() + 1) % dirs.length];
            level.setBlock(pos, state.setValue(FACING, next), Block.UPDATE_ALL);
            level.invalidateCapabilities(pos);
            player.sendOverlayMessage(Component.translatable(
                    FFLang.PORT_FACING,
                    Component.translatable(FFLang.DIRECTION_PREFIX + next.getName())));
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1.0f, 1.2f);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos worldPosition, BlockState blockState) {
        return new PortBlockEntity(worldPosition, blockState);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState blockState, BlockEntityType<T> type) {
        if (level.isClientSide() || type != FFRegistry.PORT_BE.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<PortBlockEntity>) PortBlockEntity::serverTick;
    }
}
