package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Client wiring for Track C + CR-3: curtain BER, section dirty listener, outline suppression, holographic preview,
 * rejection markers, silent thermal overlay, and item tooltips.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID, value = Dist.CLIENT)
public final class FFClientEvents {
    private FFClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(FFRegistry.CONTROLLER_BE.get(), context -> new CurtainRenderer());
    }

    @SubscribeEvent
    public static void onAtlasStitched(TextureAtlasStitchedEvent event) {
        MonochromeBlockAtlas.onAtlasStitched(event);
        CurtainRenderer.invalidateAllCaches();
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ClientSealView.addListener(SealDirtyTracker.INSTANCE);
            ClientPreviewRenderer.init();
            CurtainRenderer.initListeners();
        });
    }

    /** Hides the crosshair outline of SEALED-box members so the player cannot see "through" the shell. */
    @SubscribeEvent
    public static void onExtractOutline(ExtractBlockOutlineRenderStateEvent event) {
        if (ClientSealView.shouldSuppress(event.getLevel().dimension(), event.getBlockPos())) {
            event.setCanceled(true);
        }
    }

    /** In-hand holographic preview, 3s inspect pulse, 12s see-through rejection red box, and wrench overlay. */
    @SubscribeEvent
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        ClientPreviewRenderer.onSubmitCustomGeometry(event);
    }

    /** Normal right-click on controller triggers 3-second holographic inspect pulse. */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown()) {
            BlockState state = event.getLevel().getBlockState(event.getPos());
            if (state.is(FFRegistry.CONTROLLER.get())) {
                ClientPreviewRenderer.triggerControllerPulse(event.getPos());
            }
        }
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.is(FFRegistry.CONTROLLER_ITEM.get())) {
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_CONTROLLER_1).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_CONTROLLER_2).withStyle(ChatFormatting.AQUA));
        } else if (stack.is(FFRegistry.INPUT_PORT_ITEM.get())) {
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_INPUT_PORT_1).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_INPUT_PORT_2).withStyle(ChatFormatting.AQUA));
        } else if (stack.is(FFRegistry.OUTPUT_PORT_ITEM.get())) {
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_OUTPUT_PORT_1).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_OUTPUT_PORT_2).withStyle(ChatFormatting.GOLD));
        } else if (stack.is(FFRegistry.SEAL_WRENCH.get())) {
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_WRENCH_1).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_WRENCH_2).withStyle(ChatFormatting.YELLOW));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_WRENCH_3).withStyle(ChatFormatting.AQUA));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_WRENCH_4).withStyle(ChatFormatting.GREEN));
        }
    }

    @SubscribeEvent
    public static void onClientChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level) {
            ClientSilentView.removeClientChunk(level.dimension(), event.getChunk().getPos());
            CurtainRenderer.invalidateAllCaches();
        }
    }

    @SubscribeEvent
    public static void onClientLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level) {
            ClientSilentView.clearDimension(level.dimension());
            CurtainRenderer.invalidateAllCaches();
        }
    }
}
