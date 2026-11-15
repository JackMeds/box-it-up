package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFLang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * §2.3.4 protection while a box is isolated: player break / place / right-click on protected members, pistons whose
 * movement touches a box they are not part of, and explosions (box positions are removed from the affected list).
 * Fluid inflow and fire spread are handled by {@code FlowingFluidMixin} / {@code FireBlockMixin}.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class ProtectionEvents {
    private ProtectionEvents() {
    }

    @SubscribeEvent
    public static void onBreak(BreakBlockEvent event) {
        if (event.getLevel() instanceof Level level && IsolationGuard.isIsolatedMember(level, event.getPos())) {
            event.setCanceled(true);
            if (event.getPlayer() != null) {
                event.getPlayer().sendOverlayMessage(Component.translatable(FFLang.CHAT_PROTECTED));
                level.playSound(null, event.getPos(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.BLOCKS, 1.0f, 1.0f);
            }
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && IsolationGuard.isIsolatedMember(level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (IsolationGuard.isIsolatedMember(event.getLevel(), event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            if (event.getEntity() != null) {
                event.getEntity().sendOverlayMessage(Component.translatable(FFLang.CHAT_PROTECTED));
                event.getLevel().playSound(null, event.getPos(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.BLOCKS, 1.0f, 1.0f);
            }
        }
    }

    @SubscribeEvent
    public static void onPistonPre(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof Level level)) {
            return;
        }
        BlockPos piston = event.getPos();
        List<BlockPos> affected = new ArrayList<>();
        affected.add(event.getFaceOffsetPos());
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver != null) {
            resolver.resolve();
            for (BlockPos moved : resolver.getToPush()) {
                affected.add(moved);
                affected.add(moved.relative(resolver.getPushDirection()));
            }
            affected.addAll(resolver.getToDestroy());
        }
        for (BlockPos pos : affected) {
            if (IsolationGuard.affectsForeignIsolatedBox(level, piston, pos)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        Level level = event.getLevel();
        event.getAffectedBlocks().removeIf(pos -> IsolationGuard.isolatedBoxAt(level, pos) != null);
    }
}
