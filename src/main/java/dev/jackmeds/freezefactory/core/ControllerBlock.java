package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.PackagedFactoryService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Seal controller block (PLAN §2.2): empty-hand right click or a redstone rising edge activates / cancels via the
 * BE; the server ticker drives the state machine (§2.8.3); removal by any means unseals losslessly (§2.8.4).
 */
public class ControllerBlock extends Block implements EntityBlock {
    public ControllerBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos worldPosition, BlockState blockState) {
        return new ControllerBlockEntity(worldPosition, blockState);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState blockState,
            BlockEntityType<T> type) {
        if (level.isClientSide() || type != FFRegistry.CONTROLLER_BE.get()) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<ControllerBlockEntity>) ControllerBlockEntity::serverTick;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack itemStack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (itemStack.is(FFRegistry.BLUEPRINT.get())) {
            return InteractionResult.PASS;
        }
        if (itemStack.is(FFRegistry.SEAL_WRENCH.get())) {
            return InteractionResult.PASS;
        }
        if (itemStack.is(FFRegistry.PACKAGED_FACTORY.get())) {
            if (PackagedFactoryItem.isBoxed(itemStack)) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (level instanceof ServerLevel serverLevel
                    && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                return PackagedFactoryService.packSealedBox(serverLevel, controller, player, hand, itemStack);
            }
            return InteractionResult.FAIL;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
            controller.activate(serverLevel, player);
            return InteractionResult.SUCCESS_SERVER;
        }
        return InteractionResult.SUCCESS;
    }

    /** §2.2 redstone rising edge; the previous signal is persisted on the BE so reloads never re-trigger. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
            @Nullable Orientation orientation, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
            controller.onRedstone(serverLevel, level.hasNeighborSignal(pos));
        }
    }

    /** §2.8.4 second safety net (the BE's {@code preRemoveSideEffects} is the first): idempotent lossless unseal. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (!level.getBlockState(pos).is(FFRegistry.CONTROLLER.get())) {
            ControllerBlockEntity.unsealRemoved(level, pos);
        }
    }
}
