package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Client wiring for Track C: curtain BER (§2.6.3), section dirty listener (§2.6.1), outline suppression (§2.6.2), holographic preview & rejection markers. */
@EventBusSubscriber(modid = FreezeFactory.MODID, value = Dist.CLIENT)
public final class FFClientEvents {
    private FFClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(FFRegistry.CONTROLLER_BE.get(), context -> new CurtainRenderer());
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ClientSealView.addListener(SealDirtyTracker.INSTANCE);
            ClientPreviewRenderer.init();
        });
    }

    /** Hides the crosshair outline of SEALED-box members so the player cannot see "through" the shell. */
    @SubscribeEvent
    public static void onExtractOutline(ExtractBlockOutlineRenderStateEvent event) {
        if (ClientSealView.shouldSuppress(event.getLevel().dimension(), event.getBlockPos())) {
            event.setCanceled(true);
        }
    }

    /** In-hand holographic preview, 3s inspect pulse, and 12s see-through rejection red box. */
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
}
