package dev.jackmeds.freezefactory.network;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S payload updating server-authoritative {@link FFRegistry#PREVIEW_ROTATION} (0..3) on held boxed
 * {@link PackagedFactoryItem} or imprinted/preset {@link BlueprintItem} (CR-5 M4).
 */
public record RotatePreviewPayload(InteractionHand hand, int delta) implements CustomPacketPayload {
    public static final Type<RotatePreviewPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FFLang.MODID, "rotate_preview"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RotatePreviewPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL.map(
                            main -> main ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
                            hand -> hand == InteractionHand.MAIN_HAND),
                    RotatePreviewPayload::hand,
                    ByteBufCodecs.VAR_INT,
                    RotatePreviewPayload::delta,
                    RotatePreviewPayload::new);

    @Override
    public Type<RotatePreviewPayload> type() {
        return TYPE;
    }

    public static void handleServer(RotatePreviewPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = player.getItemInHand(payload.hand());
        boolean isBoxedFactory = stack.getItem() instanceof PackagedFactoryItem && PackagedFactoryItem.isBoxed(stack);
        boolean isImprintedBlueprint = stack.getItem() instanceof BlueprintItem && BlueprintItem.isImprinted(stack);
        if (!isBoxedFactory && !isImprintedBlueprint) {
            return;
        }

        int step = payload.delta() < 0 ? -1 : 1;
        int next = Math.floorMod(PackagedFactoryItem.getRotationSteps(stack) + step, 4);
        PackagedFactoryItem.setRotationSteps(stack, next);

        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.level().playSound(null, player.blockPosition(), SoundEvents.COMPARATOR_CLICK,
                SoundSource.PLAYERS, 0.7f, 1.1f);

        Rotation rotation = PackagedFactoryItem.getRotation(stack);
        String msgKey = isBoxedFactory ? FFLang.CHAT_PACKAGED_ROTATED : FFLang.CHAT_PREVIEW_ROTATED;
        player.sendOverlayMessage(Component.translatable(
                msgKey,
                Component.translatable(PackagedFactoryItem.rotationTranslationKey(rotation))));
    }
}
