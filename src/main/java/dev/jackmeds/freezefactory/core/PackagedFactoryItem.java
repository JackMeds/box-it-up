package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.PackagedFactoryService;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import org.jspecify.annotations.Nullable;

/**
 * Lossless Packaged Factory item (CR-5):
 * <ul>
 *   <li>Empty: packs a SEALED factory in place (preserving BlockEntities/upgrades without duplication).</li>
 *   <li>Boxed: carries {@link PackagedFactoryData} and server-authoritative {@code preview_rotation} (0..3)
 *       for 3D holographic preview and one-click in-place deployment directly into SEALED state.</li>
 * </ul>
 */
public class PackagedFactoryItem extends Item {
    public PackagedFactoryItem(Properties properties) {
        super(properties);
    }

    public static boolean isBoxed(ItemStack stack) {
        return stack.has(FFRegistry.PACKAGED_FACTORY_DATA.get());
    }

    public static @Nullable PackagedFactoryData getFactoryData(ItemStack stack) {
        return stack.get(FFRegistry.PACKAGED_FACTORY_DATA.get());
    }

    public static int getRotationSteps(ItemStack stack) {
        return Math.floorMod(stack.getOrDefault(FFRegistry.PREVIEW_ROTATION.get(), 0), 4);
    }

    public static Rotation getRotation(ItemStack stack) {
        return switch (getRotationSteps(stack)) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public static void setRotationSteps(ItemStack stack, int steps) {
        stack.set(FFRegistry.PREVIEW_ROTATION.get(), Math.floorMod(steps, 4));
    }

    public static String rotationTranslationKey(Rotation rotation) {
        return switch (rotation) {
            case NONE -> FFLang.ROTATION_NONE;
            case CLOCKWISE_90 -> FFLang.ROTATION_CW_90;
            case CLOCKWISE_180 -> FFLang.ROTATION_180;
            case COUNTERCLOCKWISE_90 -> FFLang.ROTATION_CCW_90;
        };
    }

    public static ItemStack createBoxed(PackagedFactoryData data) {
        ItemStack stack = new ItemStack(FFRegistry.PACKAGED_FACTORY.get());
        stack.set(FFRegistry.PACKAGED_FACTORY_DATA.get(), data);
        stack.set(FFRegistry.PREVIEW_ROTATION.get(), 0);
        return stack;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return handleUseOn(stack, context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return handleUseOn(context.getItemInHand(), context);
    }

    private static InteractionResult handleUseOn(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!isBoxed(stack)) {
            BlockPos pos = context.getClickedPos();
            if (!level.getBlockState(pos).is(FFRegistry.CONTROLLER.get())) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (level instanceof ServerLevel serverLevel
                    && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                return PackagedFactoryService.packSealedBox(
                        serverLevel, controller, context.getPlayer(), context.getHand(), stack);
            }
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel) {
            return PackagedFactoryService.deployPackagedFactory(serverLevel, context);
        }
        return InteractionResult.FAIL;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return super.isFoil(stack) || isBoxed(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        if (isBoxed(stack)) {
            return Component.translatable(FFLang.ITEM_PACKAGED_FACTORY_BOXED);
        }
        return super.getName(stack);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> builder, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, display, builder, tooltipFlag);
        PackagedFactoryData data = getFactoryData(stack);
        if (data == null) {
            builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_EMPTY_1).withStyle(ChatFormatting.GRAY));
            builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_EMPTY_2).withStyle(ChatFormatting.GOLD));
            return;
        }
        builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_FILLED_1,
                data.size().getX(), data.size().getY(), data.size().getZ(), data.blockEntities().size())
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_RECIPE,
                BlueprintItem.summarizeRecipe(data.recipe()))
                .withStyle(ChatFormatting.GREEN));
        builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_ROTATION,
                Component.translatable(rotationTranslationKey(getRotation(stack))))
                .withStyle(ChatFormatting.YELLOW));
        if (tooltipFlag.hasShiftDown()) {
            data.multiblockId().ifPresent(id -> builder.accept(
                    Component.translatable(FFLang.TOOLTIP_BLUEPRINT_PRESET, id.toString()).withStyle(ChatFormatting.YELLOW)));
            if (!data.inputPortBuffer().isEmpty() || !data.outputPortBuffer().isEmpty()) {
                builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_BUFFERS,
                        data.inputPortBuffer().size(), data.outputPortBuffer().size()).withStyle(ChatFormatting.GRAY));
            }
        } else if (data.multiblockId().isPresent()
                || !data.inputPortBuffer().isEmpty()
                || !data.outputPortBuffer().isEmpty()) {
            builder.accept(Component.translatable(FFLang.TOOLTIP_HOLD_SHIFT).withStyle(ChatFormatting.DARK_GRAY));
        }
        builder.accept(Component.translatable(FFLang.TOOLTIP_PACKAGED_FACTORY_FILLED_2).withStyle(ChatFormatting.AQUA));
    }
}
