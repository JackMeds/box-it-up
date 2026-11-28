package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.registry.FFRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Factory Assembler block (CR-5):
 * <ul>
 *   <li>Right-click with an imprinted Blueprint to insert and project a 3D build ghost.</li>
 *   <li>Exposes smart-whitelist {@code ResourceHandler<ItemResource>} accepting only missing BOM items.</li>
 *   <li>Sneak-right-click empty-handed to extract the inserted Blueprint.</li>
 *   <li>Sneak-right-click with Seal Wrench to toggle {@code DEPLOY_IN_PLACE} vs {@code BOX_OUTPUT}.</li>
 * </ul>
 */
public class AssemblerBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public AssemblerBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos worldPosition, BlockState blockState) {
        return new AssemblerBlockEntity(worldPosition, blockState);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState blockState,
            BlockEntityType<T> type) {
        if (level.isClientSide() || type != FFRegistry.ASSEMBLER_BE.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<AssemblerBlockEntity>) AssemblerBlockEntity::serverTick;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hitResult) {
        if (stack.getItem() instanceof SealWrenchItem) {
            return InteractionResult.PASS;
        }
        if (stack.getItem() instanceof BlueprintItem && BlueprintItem.isImprinted(stack)) {
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (level instanceof ServerLevel serverLevel
                    && level.getBlockEntity(pos) instanceof AssemblerBlockEntity assembler) {
                return assembler.tryInsertBlueprint(serverLevel, player, stack);
            }
            return InteractionResult.FAIL;
        }
        if (!player.isShiftKeyDown()
                && level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof AssemblerBlockEntity assembler
                && assembler.hasBlueprint()) {
            InteractionResult inserted = assembler.tryInsertFromHand(serverLevel, player, stack);
            if (inserted != InteractionResult.TRY_WITH_EMPTY_HAND) {
                return inserted;
            }
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof AssemblerBlockEntity assembler) {
            if (!player.isShiftKeyDown() && assembler.hasBoxedOutput()) {
                assembler.tryExtractOutput(serverLevel, player);
                return InteractionResult.SUCCESS_SERVER;
            }
            if (player.isShiftKeyDown() && assembler.hasBlueprint()) {
                return assembler.tryRemoveBlueprint(serverLevel, player);
            }
            assembler.sendStatusOverlay(player);
            return InteractionResult.SUCCESS_SERVER;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
            @Nullable Orientation orientation, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        if (level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof AssemblerBlockEntity assembler) {
            assembler.onRedstone(serverLevel, level.hasNeighborSignal(pos));
        }
    }
}
