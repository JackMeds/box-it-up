package dev.jackmeds.freezefactory.api;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;

/**
 * Deterministic ordered multi-recipe black-box executor (CR-5, R3.1).
 * Extends {@link BlackBoxExecutor} polymorphically while preserving single-recipe contracts.
 */
public interface MultiRecipeExecutor extends BlackBoxExecutor {
    @FunctionalInterface
    interface Factory {
        MultiRecipeExecutor create(List<MultiblockDefinition.MultiRecipeEntry> entries);

        default MultiRecipeExecutor create(
                List<MultiblockDefinition.MultiRecipeEntry> entries,
                Map<Identifier, JsonElement> extraChannels) {
            return create(entries);
        }
    }

    List<MultiblockDefinition.MultiRecipeEntry> entries();

    Map<Identifier, ResourceChannelRegistry.ExecutorChannelSlot> channelSlots();

    long completedCycles(int recipeIndex);

    long progressTicks(int recipeIndex);

    long totalProgressTicks();
}
