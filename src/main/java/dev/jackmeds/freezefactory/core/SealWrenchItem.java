package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Seal Diagnostic Wrench (CR-3):
 * <ul>
 *   <li>Right-click a port → rotate port facing (blocked with warning if isolated/sealed).</li>
 *   <li>Right-click a controller → activate / inspect / sneak-unseal.</li>
 *   <li>Right-click any other block → display manual or silent optimization diagnostic in action bar.</li>
 *   <li>Sneak-right-click any other block → toggle silent-mode exemption for that block position.</li>
 * </ul>
 */
public class SealWrenchItem extends Item {
    public SealWrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof PortBlock) {
            return PortBlock.tryRotatePort(state, level, pos, player);
        }
        if (level instanceof ServerLevel serverLevel) {
            if (level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                if (player.isShiftKeyDown()) {
                    controller.cycleDisplayStyle(serverLevel, player);
                } else {
                    controller.activate(serverLevel, player);
                }
                return InteractionResult.SUCCESS_SERVER;
            }
            if (level.getBlockEntity(pos) instanceof AssemblerBlockEntity assembler) {
                if (player.isShiftKeyDown()) {
                    assembler.cycleMode(serverLevel, player);
                } else {
                    assembler.sendStatusOverlay(player);
                }
                return InteractionResult.SUCCESS_SERVER;
            }
            if (player.isShiftKeyDown()) {
                boolean nowExempt = FFServices.silent().toggleExempt(serverLevel, pos);
                player.sendOverlayMessage(Component.translatable(nowExempt ? FFLang.WRENCH_EXEMPT_ON : FFLang.WRENCH_EXEMPT_OFF));
                serverLevel.playSound(null, pos, SoundEvents.COMPARATOR_CLICK, SoundSource.PLAYERS, 0.9f,
                        nowExempt ? 0.85f : 1.25f);
                return InteractionResult.SUCCESS_SERVER;
            }
            diagnose(serverLevel, pos, player);
            serverLevel.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.55f, 1.35f);
            return InteractionResult.SUCCESS_SERVER;
        }
        return InteractionResult.SUCCESS;
    }

    private static void diagnose(ServerLevel level, BlockPos pos, Player player) {
        Optional<SealBox> manual = FFServices.query().boxAt(level, pos);
        if (manual.isPresent() && manual.get().state().isIsolated()) {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_DIAG_SEALED));
            return;
        }
        Optional<SilentNodeInfo> silent = FFServices.silent().inspect(level, pos);
        if (silent.isEmpty()) {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_DIAG_NATIVE));
            return;
        }
        SilentNodeInfo info = silent.get();
        if (info.mode() == SilentMode.EXEMPT) {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_EXEMPT_ON));
        } else if (info.mode() == SilentMode.L1_IDLE_SLEEP) {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_DIAG_SILENT_L1));
        } else if (info.mode() == SilentMode.L2_ACTIVE_VIRTUAL) {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_DIAG_SILENT_L2, info.clusterSize()));
        } else {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_DIAG_NATIVE));
        }
    }
}
