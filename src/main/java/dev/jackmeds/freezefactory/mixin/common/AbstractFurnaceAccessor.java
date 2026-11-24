package dev.jackmeds.freezefactory.mixin.common;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Direct accessor/invoker for vanilla furnace state used by silent L2-A virtualization (CR-3).
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public interface AbstractFurnaceAccessor {
    @Accessor("items")
    NonNullList<ItemStack> ff$getItems();

    @Accessor("litTimeRemaining")
    int ff$getLitTimeRemaining();

    @Accessor("litTimeRemaining")
    void ff$setLitTimeRemaining(int litTimeRemaining);

    @Accessor("litTotalTime")
    int ff$getLitTotalTime();

    @Accessor("litTotalTime")
    void ff$setLitTotalTime(int litTotalTime);

    @Accessor("cookingTimer")
    int ff$getCookingTimer();

    @Accessor("cookingTimer")
    void ff$setCookingTimer(int cookingTimer);

    @Accessor("cookingTotalTime")
    int ff$getCookingTotalTime();

    @Accessor("cookingTotalTime")
    void ff$setCookingTotalTime(int cookingTotalTime);

    @Accessor("speedMultiplier")
    float ff$getSpeedMultiplier();

    @Accessor("speedMultiplier")
    void ff$setSpeedMultiplier(float speedMultiplier);

    @Accessor("quickCheck")
    RecipeManager.CachedCheck<SingleRecipeInput, ? extends AbstractCookingRecipe> ff$getQuickCheck();

    @Invoker("getBurnDuration")
    int ff$invokeGetBurnDuration(ServerLevel level, ItemStack fuelItem);

    @Invoker("getSpeedMultiplier")
    float ff$invokeGetSpeedMultiplier(ServerLevel level, ItemStack fuelItem);

    @Invoker("canBurn")
    static boolean ff$invokeCanBurn(NonNullList<ItemStack> items, int maxStackSize, ItemStack burnResult) {
        throw new AssertionError();
    }

    @Invoker("burn")
    static void ff$invokeBurn(NonNullList<ItemStack> items, ItemStack inputItemStack, ItemStack result) {
        throw new AssertionError();
    }

    @Invoker("getTotalCookTime")
    static int ff$invokeGetTotalCookTime(RecipeHolder<? extends AbstractCookingRecipe> recipe,
            AbstractFurnaceBlockEntity entity) {
        throw new AssertionError();
    }
}
