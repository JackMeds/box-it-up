package dev.jackmeds.freezefactory.core;

import com.mojang.serialization.MapCodec;
import dev.jackmeds.freezefactory.api.FFServices;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Lossless blueprint duplication recipe (CR-5): 1 imprinted blueprint + 1 blank blueprint -> 2 imprinted blueprints.
 * Uses MC 26.3 {@link RecipeSerializer} record with {@code MapCodec.unit} and {@code StreamCodec.unit}, and returns
 * empty remaining items so both input ingredients are consumed cleanly.
 */
public class BlueprintDuplicateRecipe extends CustomRecipe {
    public static final BlueprintDuplicateRecipe INSTANCE = new BlueprintDuplicateRecipe();
    public static final MapCodec<BlueprintDuplicateRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintDuplicateRecipe> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);
    public static final RecipeSerializer<BlueprintDuplicateRecipe> SERIALIZER =
            new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

    private BlueprintDuplicateRecipe() {
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (input.ingredientCount() != 2) {
            return false;
        }
        int imprinted = 0;
        int blank = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!(stack.getItem() instanceof BlueprintItem)) {
                return false;
            }
            if (BlueprintItem.isImprinted(stack)) {
                imprinted++;
            } else {
                blank++;
            }
        }
        return imprinted == 1 && blank == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        if (input.ingredientCount() != 2) {
            return ItemStack.EMPTY;
        }
        ItemStack imprintedStack = ItemStack.EMPTY;
        int imprinted = 0;
        int blank = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!(stack.getItem() instanceof BlueprintItem)) {
                return ItemStack.EMPTY;
            }
            if (BlueprintItem.isImprinted(stack)) {
                imprinted++;
                imprintedStack = stack;
            } else {
                blank++;
            }
        }
        if (imprinted != 1 || blank != 1 || imprintedStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = imprintedStack.copyWithCount(2);
        if (BlueprintItem.getBlueprintData(result) == null && BlueprintItem.getBlueprintId(result) != null) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            FFServices.multiblocks().ifPresent(ms -> ms.hydrateBlueprintStack(server, result));
        }
        return result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return SERIALIZER;
    }
}
