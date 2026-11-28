package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.api.ClientMultiblockCache;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintService;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Factory Blueprint item (CR-5):
 * <ul>
 *   <li>Blank: imprints 1:1 structural snapshot from a SEALED controller (Tier 1/2 anti-exploit checked).</li>
 *   <li>Imprinted / Preset: holds {@link FactoryBlueprintData} and/or {@code blueprint_id} for 3D ghost,
 *       manual match-and-seal, crafting duplication, and Assembler automation.</li>
 * </ul>
 */
public class BlueprintItem extends Item {
    public BlueprintItem(Properties properties) {
        super(properties);
    }

    public static boolean isImprinted(ItemStack stack) {
        return stack.has(FFRegistry.FACTORY_BLUEPRINT.get()) || stack.has(FFRegistry.BLUEPRINT_ID.get());
    }

    public static @Nullable FactoryBlueprintData getBlueprintData(ItemStack stack) {
        return stack.get(FFRegistry.FACTORY_BLUEPRINT.get());
    }

    public static @Nullable Identifier getBlueprintId(ItemStack stack) {
        return stack.get(FFRegistry.BLUEPRINT_ID.get());
    }

    public static @Nullable FactoryBlueprintData resolveData(ItemStack stack) {
        FactoryBlueprintData direct = getBlueprintData(stack);
        if (direct != null) {
            return direct;
        }
        return ClientMultiblockCache.get(getBlueprintId(stack));
    }

    public static ItemStack createImprinted(FactoryBlueprintData data) {
        ItemStack stack = new ItemStack(FFRegistry.BLUEPRINT.get());
        stack.set(FFRegistry.FACTORY_BLUEPRINT.get(), data);
        data.blueprintId().ifPresent(id -> stack.set(FFRegistry.BLUEPRINT_ID.get(), id));
        return stack;
    }

    public static ItemStack createPreset(Identifier id) {
        ItemStack stack = new ItemStack(FFRegistry.BLUEPRINT.get());
        stack.set(FFRegistry.BLUEPRINT_ID.get(), id);
        return stack;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!level.getBlockState(pos).is(FFRegistry.CONTROLLER.get())) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel serverLevel)
                || !(level.getBlockEntity(pos) instanceof ControllerBlockEntity controller)) {
            return InteractionResult.FAIL;
        }
        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        InteractionHand hand = context.getHand();

        if (!isImprinted(stack)) {
            return BlueprintService.captureFromSealedBox(serverLevel, controller, player, hand, stack);
        }

        boolean isolated = SealDataAccess.boxByController(serverLevel, pos)
                .map(b -> b.state().isIsolated())
                .orElse(false);
        if (isolated) {
            Component msg = Component.translatable(FFLang.CHAT_BLUEPRINT_ALREADY_IMPRINTED);
            if (player != null) {
                player.sendSystemMessage(msg);
                player.sendOverlayMessage(msg);
            }
            serverLevel.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
            return InteractionResult.FAIL;
        }

        FFServices.multiblocks().ifPresent(ms -> ms.hydrateBlueprintStack(serverLevel.getServer(), stack));
        Identifier presetId = getBlueprintId(stack);
        if (presetId != null) {
            boolean hasLiveDef = FFServices.multiblocks()
                    .flatMap(ms -> ms.getDefinition(serverLevel.getServer(), presetId))
                    .isPresent();
            if (hasLiveDef || getBlueprintData(stack) == null) {
                return controller.tryMatchAndSealPreset(serverLevel, presetId, player)
                        ? InteractionResult.SUCCESS_SERVER
                        : InteractionResult.FAIL;
            }
        }
        return BlueprintService.matchAndSeal(serverLevel, controller, stack, player)
                ? InteractionResult.SUCCESS_SERVER
                : InteractionResult.FAIL;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return super.isFoil(stack) || isImprinted(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        FactoryBlueprintData data = resolveData(stack);
        if (data != null) {
            String displayName = data.label()
                    .or(() -> data.blueprintId().map(Identifier::toString))
                    .orElseGet(() -> data.size().getX() + "x" + data.size().getY() + "x" + data.size().getZ());
            return Component.translatable(FFLang.ITEM_BLUEPRINT_IMPRINTED, displayName);
        }
        Identifier presetId = getBlueprintId(stack);
        if (presetId != null) {
            return Component.translatable(FFLang.ITEM_BLUEPRINT_IMPRINTED, presetId.toString());
        }
        return super.getName(stack);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> builder, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, display, builder, tooltipFlag);
        if (!isImprinted(stack)) {
            builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_BLANK_1).withStyle(ChatFormatting.GRAY));
            builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_BLANK_2).withStyle(ChatFormatting.AQUA));
            return;
        }
        FactoryBlueprintData data = resolveData(stack);
        Identifier presetId = getBlueprintId(stack);
        if (data != null) {
            appendBlueprintDataLines(stack, data, presetId, builder, tooltipFlag.hasShiftDown());
        } else if (presetId != null) {
            builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_PRESET, presetId.toString())
                    .withStyle(ChatFormatting.YELLOW));
        }
        if (stack.has(FFRegistry.PREVIEW_ROTATION.get())) {
            builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_ROTATION,
                    Component.translatable(PackagedFactoryItem.rotationTranslationKey(PackagedFactoryItem.getRotation(stack))))
                    .withStyle(ChatFormatting.YELLOW));
        }
        builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_ROTATE_HINT).withStyle(ChatFormatting.AQUA));
        builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_IMPRINTED_2).withStyle(ChatFormatting.AQUA));
    }

    public static void appendBlueprintDataLines(
            ItemStack stack,
            FactoryBlueprintData data,
            @Nullable Identifier explicitPresetId,
            Consumer<Component> builder,
            boolean showDetails) {
        data.label().ifPresent(lbl ->
                builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_LABEL, lbl).withStyle(ChatFormatting.WHITE)));
        builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_IMPRINTED_1,
                data.size().getX(), data.size().getY(), data.size().getZ(), summarizeRecipe(data.recipe()))
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_BOM_COUNT,
                data.totalBomItems(), data.bom().size()).withStyle(ChatFormatting.GOLD));
        Identifier presetId = explicitPresetId != null ? explicitPresetId : data.blueprintId().orElse(null);
        if (presetId != null) {
            builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_PRESET, presetId.toString())
                    .withStyle(ChatFormatting.YELLOW));
        }
        List<ResourceCount> bom = data.bom();
        if (!bom.isEmpty()) {
            if (showDetails) {
                int maxShow = Math.min(8, bom.size());
                for (int i = 0; i < maxShow; i++) {
                    ResourceCount rc = bom.get(i);
                    builder.accept(Component.translatable(FFLang.TOOLTIP_BLUEPRINT_BOM_ENTRY,
                            rc.count(), rc.resource().toStack().getHoverName()).withStyle(ChatFormatting.GRAY));
                }
                if (bom.size() > maxShow) {
                    builder.accept(Component.translatable(FFLang.TOOLTIP_MORE_ENTRIES, bom.size() - maxShow)
                            .withStyle(ChatFormatting.DARK_GRAY));
                }
            } else {
                builder.accept(Component.translatable(FFLang.TOOLTIP_HOLD_SHIFT).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    public static String summarizeRecipe(Recipe recipe) {
        Map<ItemResource, Long> outputs = recipe.outputs();
        if (outputs.isEmpty()) {
            return Component.translatable(FFLang.JADE_THROUGHPUT_NONE).getString();
        }
        return outputs.entrySet().stream()
                .limit(2)
                .map(e -> e.getValue() + "×" + e.getKey().toStack().getHoverName().getString())
                .collect(Collectors.joining(", "));
    }
}
