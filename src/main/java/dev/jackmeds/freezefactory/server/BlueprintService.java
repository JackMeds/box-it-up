package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Server-side Blueprint capture and manual match-and-seal logic (CR-5 D2).
 */
public final class BlueprintService {
    private BlueprintService() {
    }

    public static BlockState normalizeBlueprintState(BlockState state) {
        BlockState normalized = state;
        normalized = clearBooleanProp(normalized, BlockStateProperties.LIT);
        normalized = clearBooleanProp(normalized, BlockStateProperties.OPEN);
        normalized = clearBooleanProp(normalized, BlockStateProperties.TRIGGERED);
        normalized = clearBooleanProp(normalized, BlockStateProperties.CRAFTING);
        normalized = clearBooleanProp(normalized, BlockStateProperties.POWERED);
        return normalized;
    }

    private static BlockState clearBooleanProp(BlockState state, BooleanProperty prop) {
        return state.hasProperty(prop) ? state.setValue(prop, Boolean.FALSE) : state;
    }

    public static InteractionResult captureFromSealedBox(
            ServerLevel level,
            ControllerBlockEntity controller,
            @Nullable Player player,
            InteractionHand hand,
            ItemStack blankStack) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(hand, "hand");
        Objects.requireNonNull(blankStack, "blankStack");

        BlockPos ctrlPos = controller.getBlockPos();
        Optional<SealBox> boxOpt = SealDataAccess.boxByController(level, ctrlPos);
        if (boxOpt.isEmpty() || !boxOpt.get().state().isFrozen() || boxOpt.get().activeRecipe().isEmpty()) {
            sendFailure(level, ctrlPos, player, Component.translatable(FFLang.CHAT_BLUEPRINT_NEED_SEALED));
            return InteractionResult.FAIL;
        }
        SealBox box = boxOpt.get();

        TieredAntiExploit.AuditOutcome outcome = TieredAntiExploit.inspectBox(level, box);
        if (!outcome.allowed()) {
            controller.setRejectMarkers(outcome.offendingPositions());
            BlockPos first = outcome.offendingPositions().isEmpty() ? ctrlPos : outcome.offendingPositions().getFirst();
            Component posComp = Component.translatable(FFLang.POSITION, first.getX(), first.getY(), first.getZ());
            String key = outcome.kind() == TieredAntiExploit.FailureKind.BLACKLISTED
                    ? FFLang.CHAT_BLUEPRINT_BLACKLISTED
                    : FFLang.CHAT_BLUEPRINT_TIER2_REJECTED;
            sendFailure(level, ctrlPos, player, Component.translatable(key, posComp));
            return InteractionResult.FAIL;
        }

        BlockPos minPos = box.minPos();
        BlockPos size = new BlockPos(box.sizeX(), box.sizeY(), box.sizeZ());
        BlockPos ctrlOff = box.controllerPos().subtract(minPos);
        BlockPos inOff = box.inputPortPos().subtract(minPos);
        BlockPos outOff = box.outputPortPos().subtract(minPos);
        Direction inFacing = getPortFacing(level, box.inputPortPos());
        Direction outFacing = getPortFacing(level, box.outputPortPos());

        Map<BlockState, Integer> paletteMap = new LinkedHashMap<>();
        List<BlockState> palette = new ArrayList<>();
        List<Integer> stateIndices = new ArrayList<>(size.getX() * size.getY() * size.getZ());
        Map<ItemResource, Long> bomCounts = new LinkedHashMap<>();

        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    BlockPos worldPos = minPos.offset(x, y, z);
                    BlockState state = normalizeBlueprintState(level.getBlockState(worldPos));
                    Integer idx = paletteMap.get(state);
                    if (idx == null) {
                        idx = palette.size();
                        palette.add(state);
                        paletteMap.put(state, idx);
                    }
                    stateIndices.add(idx);

                    if (!state.isAir()) {
                        Item item = state.getBlock().asItem();
                        if (item != Items.AIR) {
                            bomCounts.merge(ItemResource.of(item), 1L, Long::sum);
                        }
                    }
                }
            }
        }

        List<ResourceCount> bom = new ArrayList<>(bomCounts.size());
        bomCounts.forEach((res, count) -> bom.add(new ResourceCount(res, count)));

        FactoryBlueprintData data = new FactoryBlueprintData(
                controller.getMultiblockId(),
                Optional.empty(),
                size,
                ctrlOff,
                inOff,
                inFacing,
                outOff,
                outFacing,
                palette,
                stateIndices,
                bom,
                box.activeRecipe().get(),
                box.displayStyle());

        ItemStack imprinted = BlueprintItem.createImprinted(data);
        controller.setRejectMarkers(List.of());

        boolean transformed = false;
        if (player == null) {
            blankStack.shrink(1);
            Containers.dropItemStack(level, ctrlPos.getX() + 0.5, ctrlPos.getY() + 1.0, ctrlPos.getZ() + 0.5, imprinted);
        } else if (player.hasInfiniteMaterials()) {
            if (!player.getInventory().add(imprinted)) {
                Containers.dropItemStack(level, player.getX(), player.getY() + 0.5, player.getZ(), imprinted);
            }
        } else if (blankStack.getCount() == 1) {
            player.setItemInHand(hand, imprinted);
            transformed = true;
        } else {
            blankStack.shrink(1);
            if (!player.getInventory().add(imprinted)) {
                Containers.dropItemStack(level, player.getX(), player.getY() + 0.5, player.getZ(), imprinted);
            }
        }

        Component okMsg = Component.translatable(FFLang.CHAT_BLUEPRINT_IMPRINTED, size.getX(), size.getY(), size.getZ());
        if (player != null) {
            player.sendSystemMessage(okMsg);
            player.sendOverlayMessage(okMsg);
        }
        level.playSound(null, ctrlPos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
        return transformed ? InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(imprinted) : InteractionResult.SUCCESS_SERVER;
    }

    public static boolean matchAndSeal(
            ServerLevel level,
            ControllerBlockEntity controller,
            ItemStack blueprintStack,
            @Nullable Player player) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(blueprintStack, "blueprintStack");

        BlockPos ctrlPos = controller.getBlockPos();
        FactoryBlueprintData data = BlueprintItem.getBlueprintData(blueprintStack);
        if (data == null) {
            FFServices.multiblocks().ifPresent(ms -> ms.hydrateBlueprintStack(level.getServer(), blueprintStack));
            data = BlueprintItem.getBlueprintData(blueprintStack);
        }
        if (data == null) {
            Identifier presetId = BlueprintItem.getBlueprintId(blueprintStack);
            controller.setRejectMarkers(List.of());
            Object idArg = presetId != null ? presetId.toString() : Component.translatable(FFLang.UNKNOWN);
            sendFailure(level, ctrlPos, player, Component.translatable(FFLang.CHAT_MULTIBLOCK_UNKNOWN, idArg));
            return false;
        }

        BlockPos size = data.size();
        int bestMatchedCells = -1;
        List<BlockPos> bestMismatches = List.of();

        List<Rotation> rotationOrder = new ArrayList<>(4);
        if (blueprintStack.has(FFRegistry.PREVIEW_ROTATION.get())) {
            Rotation preferred = PackagedFactoryItem.getRotation(blueprintStack);
            rotationOrder.add(preferred);
            for (Rotation candidateRot : Rotation.values()) {
                if (candidateRot != preferred) {
                    rotationOrder.add(candidateRot);
                }
            }
        } else {
            Collections.addAll(rotationOrder, Rotation.values());
        }

        for (Rotation rot : rotationOrder) {
            BlockPos rotController = FactoryBlueprintData.rotateOffset(data.controllerOffset(), size, rot);
            BlockPos worldMin = ctrlPos.subtract(rotController);
            BlockPos rotSize = FactoryBlueprintData.rotatedSize(size, rot);
            BlockPos worldMax = worldMin.offset(rotSize.getX() - 1, rotSize.getY() - 1, rotSize.getZ() - 1);

            int matchedCells = 0;
            List<BlockPos> mismatches = new ArrayList<>();

            for (int y = 0; y < size.getY(); y++) {
                for (int z = 0; z < size.getZ(); z++) {
                    for (int x = 0; x < size.getX(); x++) {
                        BlockState expected = normalizeBlueprintState(data.stateAt(x, y, z));
                        BlockPos worldPos = worldMin.offset(
                                FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rot));
                        BlockState worldState = level.getBlockState(worldPos);
                        boolean matches;
                        if (expected.isAir()) {
                            matches = worldState.isAir();
                        } else {
                            BlockState rotatedBack = rot == Rotation.NONE
                                    ? worldState
                                    : worldState.rotate(level, worldPos, rot.getInverse());
                            matches = normalizeBlueprintState(rotatedBack).equals(expected);
                        }
                        if (matches) {
                            matchedCells++;
                        } else if (mismatches.size() < RejectDiagnostic.MAX_POSITIONS) {
                            mismatches.add(worldPos.immutable());
                        }
                    }
                }
            }

            if (mismatches.isEmpty()) {
                BlockPos inputPos = worldMin.offset(
                        FactoryBlueprintData.rotateOffset(data.inputPortOffset(), size, rot));
                BlockPos outputPos = worldMin.offset(
                        FactoryBlueprintData.rotateOffset(data.outputPortOffset(), size, rot));
                SealBox candidate = new SealBox(
                        worldMin,
                        worldMax,
                        ctrlPos,
                        inputPos,
                        outputPos,
                        SealState.INACTIVE,
                        Optional.empty(),
                        Optional.empty(),
                        0,
                        0,
                        List.of(),
                        data.displayStyle());
                controller.setRejectMarkers(List.of());
                Identifier effectivePresetId = Optional.ofNullable(BlueprintItem.getBlueprintId(blueprintStack))
                        .or(data::blueprintId)
                        .orElse(null);
                return controller.sealFromSnapshot(level, candidate, data.recipe(), effectivePresetId, player);
            }

            if (matchedCells > bestMatchedCells) {
                bestMatchedCells = matchedCells;
                bestMismatches = mismatches;
            }
        }

        controller.setRejectMarkers(bestMismatches);
        BlockPos first = bestMismatches.isEmpty() ? ctrlPos : bestMismatches.getFirst();
        Component posComp = Component.translatable(FFLang.POSITION, first.getX(), first.getY(), first.getZ());
        sendFailure(level, ctrlPos, player, Component.translatable(FFLang.CHAT_BLUEPRINT_MATCH_FAILED, posComp));
        return false;
    }

    private static Direction getPortFacing(ServerLevel level, BlockPos portPos) {
        BlockState state = level.getBlockState(portPos);
        return state.hasProperty(PortBlock.FACING) ? state.getValue(PortBlock.FACING) : Direction.NORTH;
    }

    private static void sendFailure(ServerLevel level, BlockPos pos, @Nullable Player player, Component message) {
        if (player != null) {
            player.sendSystemMessage(message);
            player.sendOverlayMessage(message);
        }
        level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
    }
}
