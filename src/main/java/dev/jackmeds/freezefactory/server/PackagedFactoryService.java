package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.profiling.PortBlockEntity;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lossless Packaged Factory packing &amp; deployment service (CR-5 D3).
 */
public final class PackagedFactoryService {
    private static final Logger LOGGER = LoggerFactory.getLogger(PackagedFactoryService.class);

    public record DeployPlan(Rotation rotation, BlockPos worldMin, BlockPos worldMax, SealBox candidateBox) {
    }

    public record DeployValidation(boolean valid, @Nullable String errorKey, @Nullable BlockPos errorPos) {
        public static DeployValidation ok() {
            return new DeployValidation(true, null, null);
        }

        public static DeployValidation fail(String errorKey, @Nullable BlockPos errorPos) {
            return new DeployValidation(false, errorKey, errorPos == null ? null : errorPos.immutable());
        }
    }

    private PackagedFactoryService() {
    }

    public static BlockPos resolveDeployOrigin(Level level, BlockPos clicked, Direction face) {
        if (level.getBlockState(clicked).canBeReplaced()) {
            return clicked.immutable();
        }
        return clicked.relative(face).immutable();
    }

    public static BlockPos resolveDeployOrigin(UseOnContext context) {
        return resolveDeployOrigin(context.getLevel(), context.getClickedPos(), context.getClickedFace());
    }

    public static Rotation resolveDeployRotation(ItemStack stack, Direction playerFacing) {
        if (stack.has(FFRegistry.PREVIEW_ROTATION.get())) {
            return PackagedFactoryItem.getRotation(stack);
        }
        return rotationFromFacing(playerFacing);
    }

    public static Rotation rotationFromFacing(Direction facing) {
        return switch (facing) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public static DeployPlan planDeploy(BlockPos worldMin, Rotation rotation, PackagedFactoryData data) {
        BlockPos size = data.size();
        BlockPos rotSize = FactoryBlueprintData.rotatedSize(size, rotation);
        BlockPos worldMax = worldMin.offset(rotSize.getX() - 1, rotSize.getY() - 1, rotSize.getZ() - 1);
        BlockPos ctrlPos = worldMin.offset(FactoryBlueprintData.rotateOffset(data.controllerOffset(), size, rotation));
        BlockPos inPos = worldMin.offset(FactoryBlueprintData.rotateOffset(data.inputPortOffset(), size, rotation));
        BlockPos outPos = worldMin.offset(FactoryBlueprintData.rotateOffset(data.outputPortOffset(), size, rotation));
        SealBox candidateBox = new SealBox(
                worldMin,
                worldMax,
                ctrlPos,
                inPos,
                outPos,
                SealState.INACTIVE,
                Optional.empty(),
                Optional.empty(),
                0,
                0,
                List.of(),
                data.displayStyle());
        return new DeployPlan(rotation, worldMin.immutable(), worldMax.immutable(), candidateBox);
    }

    public static DeployValidation validateDeploy(ServerLevel level, DeployPlan plan, List<BlockState> palette) {
        SealBox box = plan.candidateBox();
        if (!box.isSingleChunk() || !box.isWithinMaxEdge()) {
            return DeployValidation.fail(FFLang.CHAT_PACKAGED_CROSS_CHUNK, plan.worldMin());
        }
        if (!level.isInWorldBounds(plan.worldMin()) || !level.isInWorldBounds(plan.worldMax())) {
            BlockPos out = !level.isInWorldBounds(plan.worldMin()) ? plan.worldMin() : plan.worldMax();
            return DeployValidation.fail(FFLang.CHAT_PACKAGED_BLOCKED, out);
        }
        for (BlockPos cursor : box.allPositions()) {
            BlockState existing = level.getBlockState(cursor);
            if (!existing.isAir() && !existing.canBeReplaced()) {
                return DeployValidation.fail(FFLang.CHAT_PACKAGED_BLOCKED, cursor.immutable());
            }
        }
        List<SealBox> overlapping = SealDataAccess.read(level, box.controllerPos())
                .map(d -> d.overlapping(box, box.controllerPos()))
                .orElse(List.of());
        if (!overlapping.isEmpty()) {
            return DeployValidation.fail(FFLang.CHAT_PACKAGED_OVERLAP, overlapping.getFirst().controllerPos());
        }
        List<Entity> entities = level.getEntitiesOfClass(Entity.class, box.toWorldAABB(),
                e -> !(e instanceof Player) && !e.isRemoved());
        if (!entities.isEmpty()) {
            return DeployValidation.fail(FFLang.CHAT_PACKAGED_BLOCKED, entities.getFirst().blockPosition().immutable());
        }
        for (BlockState state : palette) {
            if (state.is(FFRegistry.SEAL_BLACKLIST)) {
                return DeployValidation.fail(FFLang.CHAT_PACKAGED_BLOCKED, plan.worldMin());
            }
        }
        return DeployValidation.ok();
    }

    public static InteractionResult packSealedBox(
            ServerLevel level,
            ControllerBlockEntity controller,
            @Nullable Player player,
            InteractionHand hand,
            ItemStack emptyStack) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(hand, "hand");
        Objects.requireNonNull(emptyStack, "emptyStack");

        BlockPos ctrlPos = controller.getBlockPos();
        Optional<SealBox> boxOpt = SealDataAccess.boxByController(level, ctrlPos);
        if (boxOpt.isEmpty() || !boxOpt.get().state().isFrozen() || boxOpt.get().activeRecipe().isEmpty()) {
            sendFailure(level, ctrlPos, player, Component.translatable(FFLang.CHAT_PACKAGED_NEED_SEALED));
            return InteractionResult.FAIL;
        }
        SealBox box = boxOpt.get();
        Recipe recipe = box.activeRecipe().get();

        // 1. Capture structural & BE state BEFORE thawing/removing anything.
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
        List<PackagedFactoryData.BlockEntitySnapshot> beSnapshots = new ArrayList<>();
        HolderLookup.Provider registries = level.registryAccess();

        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    BlockPos offset = new BlockPos(x, y, z);
                    BlockPos worldPos = minPos.offset(offset);
                    BlockState state = level.getBlockState(worldPos);
                    Integer idx = paletteMap.get(state);
                    if (idx == null) {
                        idx = palette.size();
                        palette.add(state);
                        paletteMap.put(state, idx);
                    }
                    stateIndices.add(idx);

                    if (!box.isControlOrPort(worldPos)) {
                        BlockEntity be = level.getBlockEntity(worldPos);
                        if (be != null) {
                            CompoundTag tag = be.saveWithoutMetadata(registries);
                            tag.remove("x");
                            tag.remove("y");
                            tag.remove("z");
                            beSnapshots.add(new PackagedFactoryData.BlockEntitySnapshot(offset, tag));
                        }
                    }
                }
            }
        }

        List<PackagedFactoryData.SlotEntry> inputPortBuffer = readPortBuffer(level, box.inputPortPos());
        List<PackagedFactoryData.SlotEntry> outputPortBuffer = readPortBuffer(level, box.outputPortPos());

        PackagedFactoryData data = new PackagedFactoryData(
                size,
                ctrlOff,
                inOff,
                inFacing,
                outOff,
                outFacing,
                palette,
                stateIndices,
                beSnapshots,
                inputPortBuffer,
                outputPortBuffer,
                recipe,
                box.displayStyle(),
                controller.getMultiblockId());

        // 2-3. Thaw, detach SealBox, clear inventories/ports, and remove blocks without NeoForge snapshot capture.
        boolean prevCaptureSnapshots = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        try {
            FFServices.silent().wakeBox(level, box);
            FFServices.control().ifPresent(control -> {
                control.unfreeze(level, ctrlPos);
                control.deisolate(level, ctrlPos);
            });
            SealDataAccess.remove(level, ctrlPos);
            controller.prepareForPack();

            clearPortBuffer(level, box.inputPortPos());
            clearPortBuffer(level, box.outputPortPos());
            clearAndRemoveBoxBlocks(level, box);
        } finally {
            level.captureBlockSnapshots = prevCaptureSnapshots;
        }

        // 4. Deliver boxed Packaged Factory.
        ItemStack boxed = PackagedFactoryItem.createBoxed(data);
        boolean transformed = false;
        if (player == null) {
            emptyStack.shrink(1);
            Containers.dropItemStack(level, ctrlPos.getX() + 0.5, ctrlPos.getY() + 0.5, ctrlPos.getZ() + 0.5, boxed);
        } else if (player.hasInfiniteMaterials()) {
            if (!player.getInventory().add(boxed)) {
                Containers.dropItemStack(level, player.getX(), player.getY() + 0.5, player.getZ(), boxed);
            }
        } else if (emptyStack.getCount() == 1) {
            player.setItemInHand(hand, boxed);
            transformed = true;
        } else {
            emptyStack.shrink(1);
            if (!player.getInventory().add(boxed)) {
                Containers.dropItemStack(level, player.getX(), player.getY() + 0.5, player.getZ(), boxed);
            }
        }

        Component okMsg = Component.translatable(FFLang.CHAT_PACKAGED_PACKED);
        if (player != null) {
            player.sendSystemMessage(okMsg);
            player.sendOverlayMessage(okMsg);
        }
        level.playSound(null, ctrlPos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0f, 1.0f);
        return transformed ? InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(boxed) : InteractionResult.SUCCESS_SERVER;
    }

    public static InteractionResult deployPackagedFactory(ServerLevel level, UseOnContext context) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(context, "context");

        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        PackagedFactoryData data = PackagedFactoryItem.getFactoryData(stack);
        if (data == null) {
            return InteractionResult.PASS;
        }

        BlockPos worldMin = resolveDeployOrigin(context);
        Rotation rotation = resolveDeployRotation(stack, context.getHorizontalDirection());
        DeployPlan plan = planDeploy(worldMin, rotation, data);

        DeployValidation validation = validateDeploy(level, plan, data.palette());
        if (!validation.valid()) {
            String key = validation.errorKey() != null ? validation.errorKey() : FFLang.CHAT_PACKAGED_BLOCKED;
            Component msg;
            if (FFLang.CHAT_PACKAGED_CROSS_CHUNK.equals(key)) {
                msg = Component.translatable(key);
            } else {
                BlockPos errPos = validation.errorPos() != null ? validation.errorPos() : worldMin;
                Component posComp = Component.translatable(FFLang.POSITION, errPos.getX(), errPos.getY(), errPos.getZ());
                msg = Component.translatable(key, posComp);
            }
            sendFailure(level, worldMin, player, msg);
            return InteractionResult.FAIL;
        }

        BlockPos ctrlPos = plan.candidateBox().controllerPos();
        boolean sealed = false;
        boolean prevCaptureSnapshots = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        Map<BlockPos, BlockState> replacedStates = new LinkedHashMap<>();
        try {
            BlockPos size = data.size();
            Rotation planRotation = plan.rotation();
            for (int y = 0; y < size.getY(); y++) {
                for (int z = 0; z < size.getZ(); z++) {
                    for (int x = 0; x < size.getX(); x++) {
                        BlockPos targetPos = plan.worldMin().offset(
                                FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, planRotation));
                        BlockState prev = level.getBlockState(targetPos);
                        if (!prev.isAir()) {
                            replacedStates.put(targetPos.immutable(), prev);
                        }
                    }
                }
            }

            placeSnapshotBlocks(level, plan, data);
            restoreBlockEntities(level, plan, data);
            restorePortBuffer(level, plan.candidateBox().inputPortPos(), data.inputPortBuffer());
            restorePortBuffer(level, plan.candidateBox().outputPortPos(), data.outputPortBuffer());

            if (level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                controller.setDisplayStyle(level, data.displayStyle());
                sealed = controller.sealFromSnapshot(
                        level,
                        plan.candidateBox(),
                        data.recipe(),
                        data.multiblockId().orElse(null),
                        player,
                        false);
            }

            if (!sealed) {
                clearPortBuffer(level, plan.candidateBox().inputPortPos());
                clearPortBuffer(level, plan.candidateBox().outputPortPos());
                clearAndRemoveBoxBlocks(level, plan.candidateBox());
                for (Map.Entry<BlockPos, BlockState> entry : replacedStates.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
                }
                SealDataAccess.remove(level, ctrlPos);
                return InteractionResult.FAIL;
            }
        } finally {
            level.captureBlockSnapshots = prevCaptureSnapshots;
        }

        if (player == null || !player.hasInfiniteMaterials()) {
            stack.shrink(1);
            if (player != null && stack.isEmpty() && player.getItemInHand(context.getHand()) == stack) {
                player.setItemInHand(context.getHand(), ItemStack.EMPTY);
            }
        }
        level.playSound(null, ctrlPos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.0f, 1.0f);
        level.playSound(null, ctrlPos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.9f, 1.2f);
        Component okMsg = Component.translatable(FFLang.CHAT_PACKAGED_DEPLOYED);
        if (player != null) {
            player.sendSystemMessage(okMsg);
            player.sendOverlayMessage(okMsg);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    public static void clearAndRemoveBoxBlocks(ServerLevel level, SealBox box) {
        int removeFlags = Block.UPDATE_CLIENTS
                | Block.UPDATE_KNOWN_SHAPE
                | Block.UPDATE_SUPPRESS_DROPS
                | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

        List<BlockPos> nonController = new ArrayList<>();
        for (BlockPos cursor : box.allPositions()) {
            BlockPos pos = cursor.immutable();
            if (!pos.equals(box.controllerPos())) {
                nonController.add(pos);
            }
        }
        for (BlockPos pos : nonController) {
            clearAndRemoveSingleBlock(level, pos, removeFlags);
        }
        clearAndRemoveSingleBlock(level, box.controllerPos(), removeFlags);

        for (BlockPos cursor : box.allPositions()) {
            if (box.isOnSurface(cursor)) {
                level.updateNeighborsAt(cursor.immutable(), Blocks.AIR);
            }
        }
    }

    private static void clearAndRemoveSingleBlock(ServerLevel level, BlockPos pos, int removeFlags) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof Clearable clearable) {
            clearable.clearContent();
        }
        drainBlockCapabilities(level, pos);
        if (be != null) {
            level.removeBlockEntity(pos);
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), removeFlags);
    }

    private static void drainBlockCapabilities(ServerLevel level, BlockPos pos) {
        IsolationGuard.withInternalSnapshot(() -> {
            drainHandler(level.getCapability(Capabilities.Item.BLOCK, pos, null));
            for (Direction dir : Direction.values()) {
                drainHandler(level.getCapability(Capabilities.Item.BLOCK, pos, dir));
            }
            return null;
        });
    }

    private static void drainHandler(@Nullable ResourceHandler<ItemResource> handler) {
        if (handler == null) {
            return;
        }
        try (Transaction tx = Transaction.openRoot()) {
            for (int i = 0; i < handler.size(); i++) {
                ItemResource res = handler.getResource(i);
                int amount = handler.getAmountAsInt(i);
                if (!res.isEmpty() && amount > 0) {
                    handler.extract(i, res, amount, tx);
                }
            }
            tx.commit();
        }
    }

    private static void placeSnapshotBlocks(ServerLevel level, DeployPlan plan, PackagedFactoryData data) {
        int placeFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
        BlockPos size = data.size();
        Rotation rotation = plan.rotation();

        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    BlockState canonical = data.stateAt(x, y, z);
                    BlockPos targetPos = plan.worldMin().offset(
                            FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rotation));
                    BlockState placed = rotation == Rotation.NONE
                            ? canonical
                            : canonical.rotate(level, targetPos, rotation);
                    if (targetPos.equals(plan.candidateBox().inputPortPos()) && placed.hasProperty(PortBlock.FACING)) {
                        placed = placed.setValue(PortBlock.FACING, rotation.rotate(data.inputPortFacing()));
                    } else if (targetPos.equals(plan.candidateBox().outputPortPos()) && placed.hasProperty(PortBlock.FACING)) {
                        placed = placed.setValue(PortBlock.FACING, rotation.rotate(data.outputPortFacing()));
                    }
                    level.setBlock(targetPos, placed, placeFlags);
                }
            }
        }
    }

    private static void restoreBlockEntities(ServerLevel level, DeployPlan plan, PackagedFactoryData data) {
        if (data.blockEntities().isEmpty()) {
            return;
        }
        HolderLookup.Provider registries = level.registryAccess();
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(
                () -> "freezefactory:packaged_deploy", LOGGER)) {
            for (PackagedFactoryData.BlockEntitySnapshot snap : data.blockEntities()) {
                BlockPos targetPos = plan.worldMin().offset(
                        FactoryBlueprintData.rotateOffset(snap.offset(), data.size(), plan.rotation()));
                BlockEntity be = level.getBlockEntity(targetPos);
                if (be == null) {
                    continue;
                }
                CompoundTag tag = snap.tagCopy();
                tag.remove("x");
                tag.remove("y");
                tag.remove("z");
                ValueInput input = TagValueInput.create(reporter, registries, tag);
                be.loadWithComponents(input);
                be.setChanged();
                be.invalidateCapabilities();
                BlockState state = level.getBlockState(targetPos);
                level.sendBlockUpdated(targetPos, state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    private static List<PackagedFactoryData.SlotEntry> readPortBuffer(ServerLevel level, BlockPos portPos) {
        if (!(level.getBlockEntity(portPos) instanceof PortBlockEntity port)) {
            return List.of();
        }
        ResourceHandler<ItemResource> buffer = port.getBufferHandler();
        List<PackagedFactoryData.SlotEntry> entries = new ArrayList<>();
        for (int i = 0; i < buffer.size(); i++) {
            ItemResource res = buffer.getResource(i);
            int amount = buffer.getAmountAsInt(i);
            if (!res.isEmpty() && amount > 0) {
                entries.add(new PackagedFactoryData.SlotEntry(i, res, amount));
            }
        }
        return entries;
    }

    private static void clearPortBuffer(ServerLevel level, BlockPos portPos) {
        if (!(level.getBlockEntity(portPos) instanceof PortBlockEntity port)) {
            return;
        }
        ResourceHandler<ItemResource> buffer = port.getBufferHandler();
        try (Transaction tx = Transaction.openRoot()) {
            for (int i = 0; i < buffer.size(); i++) {
                ItemResource res = buffer.getResource(i);
                int amount = buffer.getAmountAsInt(i);
                if (!res.isEmpty() && amount > 0) {
                    buffer.extract(i, res, amount, tx);
                }
            }
            tx.commit();
        }
    }

    private static void restorePortBuffer(
            ServerLevel level,
            BlockPos portPos,
            List<PackagedFactoryData.SlotEntry> entries) {
        if (entries.isEmpty() || !(level.getBlockEntity(portPos) instanceof PortBlockEntity port)) {
            return;
        }
        ResourceHandler<ItemResource> buffer = port.getBufferHandler();
        try (Transaction tx = Transaction.openRoot()) {
            for (PackagedFactoryData.SlotEntry entry : entries) {
                if (entry.slot() >= 0 && entry.slot() < buffer.size()) {
                    buffer.insert(entry.slot(), entry.resource(), entry.count(), tx);
                }
            }
            tx.commit();
        }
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
