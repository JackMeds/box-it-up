package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ClientAssemblerView;
import dev.jackmeds.freezefactory.api.ClientMultiblockCache;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.network.RejectionMarkersPayload;
import dev.jackmeds.freezefactory.network.RotatePreviewPayload;
import dev.jackmeds.freezefactory.network.SyncMultiblocksPayload;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jspecify.annotations.Nullable;

/**
 * Client wiring for Track C + CR-3 + CR-5 M4: curtain BER, section dirty listener, outline suppression,
 * 3D block ghost & holographic preview, rejection markers, silent overlay, keybind/scroll rotation input,
 * client payload handlers, and item tooltips.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID, value = Dist.CLIENT)
public final class FFClientEvents {
    private static final KeyMapping.Category KEY_CATEGORY = new KeyMapping.Category(
            Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "main"));

    public static final KeyMapping ROTATE_PREVIEW_KEY = new KeyMapping(
            FFLang.KEY_ROTATE_PREVIEW,
            InputConstants.KEY_R,
            KEY_CATEGORY);

    private FFClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(KEY_CATEGORY);
        event.register(ROTATE_PREVIEW_KEY);
    }

    @SubscribeEvent
    public static void onRegisterClientPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(SyncMultiblocksPayload.TYPE, (payload, context) ->
                ClientMultiblockCache.replaceAll(payload.presets()));
        event.register(RejectionMarkersPayload.TYPE, (payload, context) ->
                ClientPreviewRenderer.handleRejectionMarkers(payload.controllerPos(), payload.positions()));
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

    /** In-hand holographic preview, 3D ghosts, 3s inspect pulse, 12s rejection markers, and wrench overlay. */
    @SubscribeEvent
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        ClientPreviewRenderer.onSubmitCustomGeometry(event);
    }

    /** Sneak + Mouse Scroll rotates held boxed Packaged Factory or imprinted/preset Blueprint preview. */
    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null || mc.player == null || mc.level == null
                || !mc.player.isShiftKeyDown() || event.getScrollDeltaY() == 0.0) {
            return;
        }
        InteractionHand hand = findRotatableHand(mc.player);
        if (hand != null) {
            int delta = event.getScrollDeltaY() > 0 ? 1 : -1;
            ClientPacketDistributor.sendToServer(new RotatePreviewPayload(hand, delta));
            event.setCanceled(true);
        }
    }

    /** Pressing the Rotate Preview keybind (default R) rotates held boxed Packaged Factory or Blueprint. */
    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null || mc.player == null || mc.level == null) {
            return;
        }
        if (ROTATE_PREVIEW_KEY.matches(event.getKeyEvent()) && event.getAction() == InputConstants.PRESS) {
            InteractionHand hand = findRotatableHand(mc.player);
            if (hand != null) {
                ClientPacketDistributor.sendToServer(new RotatePreviewPayload(hand, 1));
            }
        }
    }

    private static @Nullable InteractionHand findRotatableHand(Player player) {
        if (isRotatableStack(player.getMainHandItem())) {
            return InteractionHand.MAIN_HAND;
        }
        if (isRotatableStack(player.getOffhandItem())) {
            return InteractionHand.OFF_HAND;
        }
        return null;
    }

    private static boolean isRotatableStack(ItemStack stack) {
        return (stack.getItem() instanceof PackagedFactoryItem && PackagedFactoryItem.isBoxed(stack))
                || (stack.getItem() instanceof BlueprintItem && BlueprintItem.isImprinted(stack));
    }

    /** Normal right-click on controller triggers 3-second holographic inspect pulse. */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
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
        } else if (stack.is(FFRegistry.ASSEMBLER_ITEM.get())) {
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_ASSEMBLER_1).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_ASSEMBLER_2).withStyle(ChatFormatting.AQUA));
            event.getToolTip().add(Component.translatable(FFLang.TOOLTIP_ASSEMBLER_3).withStyle(ChatFormatting.YELLOW));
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
            ClientAssemblerView.clearDimension(level.dimension());
            ClientPreviewRenderer.clearAll();
            CurtainRenderer.invalidateAllCaches();
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientMultiblockCache.clear();
        ClientAssemblerView.clearAll();
        ClientPreviewRenderer.clearAll();
    }
}
