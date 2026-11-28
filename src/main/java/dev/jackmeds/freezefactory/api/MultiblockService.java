package dev.jackmeds.freezefactory.api;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import org.jspecify.annotations.Nullable;

/**
 * Server-authoritative datapack &amp; KubeJS multiblock lookup, 4-way rotation matching, and preset blueprint
 * hydration service (CR-5, R2.3, R3.1).
 */
public interface MultiblockService {
    record MatchResult(
            MultiblockDefinition definition,
            Rotation rotation,
            BlockPos minPos,
            BlockPos maxPos,
            BlockPos controllerPos,
            BlockPos inputPortPos,
            BlockPos outputPortPos) {

        public MatchResult {
            Objects.requireNonNull(definition, "definition");
            Objects.requireNonNull(rotation, "rotation");
            minPos = Objects.requireNonNull(minPos, "minPos").immutable();
            maxPos = Objects.requireNonNull(maxPos, "maxPos").immutable();
            controllerPos = Objects.requireNonNull(controllerPos, "controllerPos").immutable();
            inputPortPos = Objects.requireNonNull(inputPortPos, "inputPortPos").immutable();
            outputPortPos = Objects.requireNonNull(outputPortPos, "outputPortPos").immutable();
        }

        public SealBox toSealBox(SealDisplayStyle displayStyle) {
            return new SealBox(
                    minPos,
                    maxPos,
                    controllerPos,
                    inputPortPos,
                    outputPortPos,
                    SealState.INACTIVE,
                    Optional.empty(),
                    Optional.empty(),
                    0,
                    0,
                    List.of(),
                    displayStyle != null ? displayStyle : definition.defaultDisplayStyle());
        }
    }

    Optional<MultiblockDefinition> getDefinition(@Nullable MinecraftServer server, Identifier id);

    Map<Identifier, MultiblockDefinition> getAllDefinitions(@Nullable MinecraftServer server);

    Optional<MatchResult> matchAtController(ServerLevel level, BlockPos controllerPos);

    Optional<MatchResult> matchDefinitionAtController(ServerLevel level, BlockPos controllerPos, Identifier id);

    Optional<BlockPos> findFirstMismatch(ServerLevel level, BlockPos controllerPos, Identifier id);

    Optional<FactoryBlueprintData> hydrateBlueprint(@Nullable MinecraftServer server, Identifier id);

    boolean hydrateBlueprintStack(@Nullable MinecraftServer server, ItemStack stack);

    void registerDynamic(MultiblockDefinition definition);

    boolean unregisterDynamic(Identifier id);

    void clearDynamic();
}
