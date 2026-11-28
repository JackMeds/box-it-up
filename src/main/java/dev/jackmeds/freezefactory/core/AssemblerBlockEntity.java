package dev.jackmeds.freezefactory.core;

import com.mojang.serialization.Codec;
import dev.jackmeds.freezefactory.api.ClientAssemblerView;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.api.ResourceCount;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.server.PackagedFactoryService;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Factory Assembler block entity (CR-5): holds an imprinted blueprint, exposes a smart-whitelist
 * {@link ResourceHandler} accepting only missing BOM materials (slot 0 = extract-only boxed output,
 * slots 1..N = per-BOM-entry insert-only input), toggles between {@link Mode#DEPLOY_IN_PLACE} and
 * {@link Mode#BOX_OUTPUT}, and syncs state to clients/Jade.
 */
public class AssemblerBlockEntity extends BlockEntity {
    private static final int DEPLOY_RETRY_TICKS = 20;
    private static final int DEPLOY_MAX_RETRY_TICKS = 320;

    private static final String KEY_MODE = "mode";
    private static final String KEY_BLUEPRINT = "blueprint";
    private static final String KEY_BOM_BUFFER = "bom_buffer";
    private static final String KEY_OUTPUT_STACK = "output_stack";
    private static final String KEY_BOM_READY = "bom_ready";
    private static final String KEY_POWERED = "powered";

    public enum Mode implements StringRepresentable {
        DEPLOY_IN_PLACE("deploy_in_place", FFLang.ASSEMBLER_MODE_DEPLOY),
        BOX_OUTPUT("box_output", FFLang.ASSEMBLER_MODE_BOX);

        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        private final String serializedName;
        private final String translationKey;

        Mode(String serializedName, String translationKey) {
            this.serializedName = serializedName;
            this.translationKey = translationKey;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }

        public Mode toggle() {
            return this == DEPLOY_IN_PLACE ? BOX_OUTPUT : DEPLOY_IN_PLACE;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public record PlacementPlan(
            Rotation rotation,
            BlockPos worldMin,
            BlockPos worldMax,
            SealBox candidateBox,
            PackagedFactoryService.DeployPlan deployPlan) {
    }

    private Mode mode = Mode.DEPLOY_IN_PLACE;
    private ItemStack blueprintStack = ItemStack.EMPTY;
    private final LinkedHashMap<ItemResource, Long> bomBuffer = new LinkedHashMap<>();
    private ItemStack outputStack = ItemStack.EMPTY;
    private boolean bomReady;
    private boolean powered;
    private int deployRetryCooldown;
    private int deployBackoffTicks = DEPLOY_RETRY_TICKS;
    private boolean deployAwaitTrigger;

    private List<ResourceCount> bomOrder = List.of();
    private Map<ItemResource, Integer> bomIndexMap = Map.of();

    private final BomBufferJournal bomJournal = new BomBufferJournal();
    private final OutputSlotJournal outputJournal = new OutputSlotJournal();

    private final ResourceHandler<ItemResource> sidedHandler = new SidedHandler(true);
    private final ResourceHandler<ItemResource> readOnlyHandler = new SidedHandler(false);

    public AssemblerBlockEntity(BlockPos worldPosition, BlockState blockState) {
        super(FFRegistry.ASSEMBLER_BE.get(), worldPosition, blockState);
    }

    public ResourceHandler<ItemResource> getSidedHandler(@Nullable Direction side) {
        return side == null ? readOnlyHandler : sidedHandler;
    }

    public Mode getMode() {
        return mode;
    }

    public boolean hasBlueprint() {
        return !blueprintStack.isEmpty() && BlueprintItem.isImprinted(blueprintStack);
    }

    public ItemStack getBlueprintStack() {
        return blueprintStack;
    }

    public @Nullable FactoryBlueprintData getBlueprintData() {
        return blueprintStack.isEmpty() ? null : BlueprintItem.getBlueprintData(blueprintStack);
    }

    public boolean hasBoxedOutput() {
        return !outputStack.isEmpty();
    }

    public ItemStack getOutputStack() {
        return outputStack;
    }

    public boolean isBomReady() {
        return bomReady;
    }

    public static PlacementPlan computePlacement(
            BlockPos assemblerPos,
            Direction assemblerFacing,
            FactoryBlueprintData data) {
        Direction behind = assemblerFacing.getOpposite();
        Rotation rotation = PackagedFactoryService.rotationFromFacing(behind);
        BlockPos size = data.size();
        BlockPos rotSize = FactoryBlueprintData.rotatedSize(size, rotation);

        int worldMinY = assemblerPos.getY();
        int worldMinX;
        int worldMinZ;
        switch (behind) {
            case SOUTH -> {
                worldMinX = assemblerPos.getX() - rotSize.getX() / 2;
                worldMinZ = assemblerPos.getZ() + 1;
            }
            case EAST -> {
                worldMinX = assemblerPos.getX() + 1;
                worldMinZ = assemblerPos.getZ() - rotSize.getZ() / 2;
            }
            case WEST -> {
                worldMinX = assemblerPos.getX() - rotSize.getX();
                worldMinZ = assemblerPos.getZ() - rotSize.getZ() / 2;
            }
            default -> {
                // NORTH (behind SOUTH-facing assembler)
                worldMinX = assemblerPos.getX() - rotSize.getX() / 2;
                worldMinZ = assemblerPos.getZ() - rotSize.getZ();
            }
        }

        BlockPos worldMin = new BlockPos(worldMinX, worldMinY, worldMinZ);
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
        PackagedFactoryService.DeployPlan deployPlan =
                new PackagedFactoryService.DeployPlan(rotation, worldMin, worldMax, candidateBox);
        return new PlacementPlan(rotation, worldMin, worldMax, candidateBox, deployPlan);
    }

    public InteractionResult tryInsertBlueprint(ServerLevel level, Player player, ItemStack heldStack) {
        if (hasBlueprint()) {
            player.sendSystemMessage(Component.translatable(FFLang.CHAT_ASSEMBLER_HAS_BLUEPRINT)
                    .withStyle(ChatFormatting.YELLOW));
            return InteractionResult.FAIL;
        }
        ItemStack inserted = heldStack.copyWithCount(1);
        FFServices.multiblocks().ifPresent(ms -> ms.hydrateBlueprintStack(level.getServer(), inserted));
        if (BlueprintItem.getBlueprintData(inserted) == null) {
            Identifier id = BlueprintItem.getBlueprintId(inserted);
            Object idArg = id != null ? id.toString() : Component.translatable(FFLang.UNKNOWN);
            Component unknown = Component.translatable(FFLang.CHAT_MULTIBLOCK_UNKNOWN, idArg);
            player.sendSystemMessage(unknown);
            player.sendOverlayMessage(unknown);
            level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
            return InteractionResult.FAIL;
        }
        blueprintStack = inserted;
        rebuildBomIndex();
        if (!player.hasInfiniteMaterials()) {
            heldStack.shrink(1);
        }
        deployRetryCooldown = 0;
        deployBackoffTicks = DEPLOY_RETRY_TICKS;
        deployAwaitTrigger = false;
        bomReady = isBomComplete();
        setChanged();
        syncToClient();
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0f, 1.1f);
        player.sendSystemMessage(Component.translatable(FFLang.CHAT_ASSEMBLER_INSERTED)
                .withStyle(ChatFormatting.GREEN));
        tryExecuteIfReady(level, player);
        return InteractionResult.SUCCESS_SERVER;
    }

    public InteractionResult tryRemoveBlueprint(ServerLevel level, Player player) {
        if (blueprintStack.isEmpty()) {
            return InteractionResult.FAIL;
        }
        ItemStack removed = blueprintStack.copy();
        blueprintStack = ItemStack.EMPTY;
        refundOrDropBomBuffer(level, player, worldPosition.getY() + 1.0);
        rebuildBomIndex();
        deployRetryCooldown = 0;
        deployBackoffTicks = DEPLOY_RETRY_TICKS;
        deployAwaitTrigger = false;
        bomReady = false;
        setChanged();
        syncToClient();
        if (!player.getInventory().add(removed)) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5, removed);
        }
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0f, 1.0f);
        player.sendSystemMessage(Component.translatable(FFLang.CHAT_ASSEMBLER_REMOVED)
                .withStyle(ChatFormatting.AQUA));
        return InteractionResult.SUCCESS_SERVER;
    }

    public InteractionResult tryInsertFromHand(ServerLevel level, Player player, ItemStack heldStack) {
        if (!hasBlueprint() || heldStack.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        ItemResource resource = ItemResource.of(heldStack);
        long missing = getMissingCount(resource);
        if (missing <= 0L) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        int wanted = (int) Math.min(heldStack.getCount(), missing);
        if (wanted <= 0) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = sidedHandler.insert(resource, wanted, tx);
            if (inserted > 0) {
                tx.commit();
                if (!player.hasInfiniteMaterials()) {
                    heldStack.shrink(inserted);
                }
                level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8f, 1.2f);
                tryExecuteIfReady(level, player);
                return InteractionResult.SUCCESS_SERVER;
            }
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    public boolean tryExtractOutput(ServerLevel level, Player player) {
        if (outputStack.isEmpty()) {
            return false;
        }
        ItemStack extracted = outputStack.copy();
        outputStack = ItemStack.EMPTY;
        setChanged();
        syncToClient();
        if (!player.getInventory().add(extracted)) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5, extracted);
        }
        level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.8f, 1.0f);
        player.sendOverlayMessage(Component.translatable(FFLang.CHAT_ASSEMBLER_OUTPUT_TAKEN));
        return true;
    }

    public Mode cycleMode(ServerLevel level, @Nullable Player player) {
        mode = mode.toggle();
        deployRetryCooldown = 0;
        deployBackoffTicks = DEPLOY_RETRY_TICKS;
        deployAwaitTrigger = false;
        setChanged();
        syncToClient();
        level.playSound(null, worldPosition, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.9f,
                mode == Mode.DEPLOY_IN_PLACE ? 1.1f : 0.85f);
        if (player != null) {
            player.sendOverlayMessage(Component.translatable(FFLang.CHAT_ASSEMBLER_MODE_CHANGED,
                    Component.translatable(mode.translationKey())));
        }
        tryExecuteIfReady(level, player);
        return mode;
    }

    public void onRedstone(ServerLevel level, boolean signal) {
        boolean rising = signal && !powered;
        if (signal != powered) {
            powered = signal;
            setChanged();
        }
        if (rising) {
            deployRetryCooldown = 0;
            deployBackoffTicks = DEPLOY_RETRY_TICKS;
            deployAwaitTrigger = false;
            tryExecuteIfReady(level, null);
        }
    }

    public void sendStatusOverlay(Player player) {
        if (!hasBlueprint()) {
            player.sendOverlayMessage(Component.translatable(FFLang.JADE_ASSEMBLER_EMPTY));
            return;
        }
        Map<ItemResource, Long> missing = getMissingBom();
        long totalMissing = 0L;
        for (long count : missing.values()) {
            totalMissing += count;
        }
        player.sendOverlayMessage(Component.translatable(FFLang.CHAT_ASSEMBLER_STATUS,
                Component.translatable(mode.translationKey()), missing.size(), totalMissing));
    }

    public Map<ItemResource, Long> getRequiredBom() {
        if (bomOrder.isEmpty()) {
            return Map.of();
        }
        Map<ItemResource, Long> required = new LinkedHashMap<>(bomOrder.size());
        for (ResourceCount rc : bomOrder) {
            required.put(rc.resource(), rc.count());
        }
        return required;
    }

    public Map<ItemResource, Long> getBufferedCounts() {
        return ResourceCounts.normalize(bomBuffer);
    }

    public long getBomRequiredCount(ItemResource resource) {
        Integer idx = bomIndexMap.get(resource);
        return idx != null ? bomOrder.get(idx).count() : 0L;
    }

    public long getMissingCount(ItemResource resource) {
        long req = getBomRequiredCount(resource);
        if (req <= 0L) {
            return 0L;
        }
        long have = bomBuffer.getOrDefault(resource, 0L);
        return Math.max(0L, req - have);
    }

    public Map<ItemResource, Long> getMissingBom() {
        if (bomOrder.isEmpty()) {
            return Map.of();
        }
        Map<ItemResource, Long> missing = new LinkedHashMap<>();
        for (ResourceCount entry : bomOrder) {
            long rem = entry.count() - bomBuffer.getOrDefault(entry.resource(), 0L);
            if (rem > 0L) {
                missing.put(entry.resource(), rem);
            }
        }
        return missing;
    }

    public boolean isBomComplete() {
        return hasBlueprint() && !bomOrder.isEmpty() && getMissingBom().isEmpty();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AssemblerBlockEntity assembler) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (assembler.isBomComplete()) {
            if (assembler.mode == Mode.BOX_OUTPUT && assembler.outputStack.isEmpty()) {
                assembler.tryBoxOutput(serverLevel, null);
            } else if (assembler.mode == Mode.DEPLOY_IN_PLACE && !assembler.deployAwaitTrigger) {
                if (assembler.deployRetryCooldown <= 0) {
                    assembler.tryDeployInPlace(serverLevel, null);
                } else {
                    assembler.deployRetryCooldown--;
                }
            }
        } else {
            assembler.deployRetryCooldown = 0;
            assembler.deployBackoffTicks = DEPLOY_RETRY_TICKS;
            assembler.deployAwaitTrigger = false;
        }

        boolean ready = assembler.isBomComplete();
        if (ready != assembler.bomReady) {
            assembler.bomReady = ready;
            assembler.setChanged();
            assembler.syncToClient();
        }
    }

    private boolean tryExecuteIfReady(ServerLevel level, @Nullable Player triggerPlayer) {
        if (!isBomComplete()) {
            return false;
        }
        if (mode == Mode.BOX_OUTPUT) {
            return outputStack.isEmpty() && tryBoxOutput(level, triggerPlayer);
        }
        return tryDeployInPlace(level, triggerPlayer);
    }

    private boolean tryBoxOutput(ServerLevel level, @Nullable Player triggerPlayer) {
        FactoryBlueprintData data = getBlueprintData();
        if (data == null || !outputStack.isEmpty() || !isBomComplete()) {
            return false;
        }
        PackagedFactoryData packed = new PackagedFactoryData(
                data.size(),
                data.controllerOffset(),
                data.inputPortOffset(),
                data.inputPortFacing(),
                data.outputPortOffset(),
                data.outputPortFacing(),
                data.palette(),
                data.stateIndices(),
                List.of(),
                List.of(),
                List.of(),
                data.recipe(),
                data.displayStyle(),
                data.blueprintId());
        consumeBomForBuild(data);
        outputStack = PackagedFactoryItem.createBoxed(packed);
        bomReady = isBomComplete();
        setChanged();
        syncToClient();
        level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0f, 1.1f);
        if (triggerPlayer != null) {
            Component msg = Component.translatable(FFLang.CHAT_ASSEMBLER_BUILT_BOXED);
            triggerPlayer.sendSystemMessage(msg);
            triggerPlayer.sendOverlayMessage(msg);
        }
        return true;
    }

    private boolean tryDeployInPlace(ServerLevel level, @Nullable Player triggerPlayer) {
        FactoryBlueprintData data = getBlueprintData();
        if (data == null || !isBomComplete()) {
            return false;
        }
        Direction facing = getBlockState().hasProperty(AssemblerBlock.FACING)
                ? getBlockState().getValue(AssemblerBlock.FACING)
                : Direction.NORTH;
        PlacementPlan placement = computePlacement(worldPosition, facing, data);
        PackagedFactoryService.DeployValidation validation =
                PackagedFactoryService.validateDeploy(level, placement.deployPlan(), data.palette());
        if (!validation.valid()) {
            deployRetryCooldown = deployBackoffTicks;
            deployBackoffTicks = Math.min(DEPLOY_MAX_RETRY_TICKS, deployBackoffTicks * 2);
            if (triggerPlayer != null) {
                BlockPos errPos = validation.errorPos() != null ? validation.errorPos() : placement.worldMin();
                Component posComp = Component.translatable(FFLang.POSITION, errPos.getX(), errPos.getY(), errPos.getZ());
                Component msg = Component.translatable(FFLang.CHAT_ASSEMBLER_BLOCKED, posComp);
                triggerPlayer.sendSystemMessage(msg);
                triggerPlayer.sendOverlayMessage(msg);
                level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
            }
            return false;
        }

        boolean prevCaptureSnapshots = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        Map<BlockPos, BlockState> replacedStates = new LinkedHashMap<>();
        try {
            int placeFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
            BlockPos size = data.size();
            Rotation rotation = placement.rotation();
            for (int y = 0; y < size.getY(); y++) {
                for (int z = 0; z < size.getZ(); z++) {
                    for (int x = 0; x < size.getX(); x++) {
                        BlockState canonical = data.stateAt(x, y, z);
                        BlockPos targetPos = placement.worldMin().offset(
                                FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rotation));
                        BlockState prev = level.getBlockState(targetPos);
                        if (!prev.isAir()) {
                            replacedStates.put(targetPos.immutable(), prev);
                        }
                        BlockState placed = rotation == Rotation.NONE
                                ? canonical
                                : canonical.rotate(level, targetPos, rotation);
                        if (targetPos.equals(placement.candidateBox().inputPortPos())
                                && placed.hasProperty(PortBlock.FACING)) {
                            placed = placed.setValue(PortBlock.FACING, rotation.rotate(data.inputPortFacing()));
                        } else if (targetPos.equals(placement.candidateBox().outputPortPos())
                                && placed.hasProperty(PortBlock.FACING)) {
                            placed = placed.setValue(PortBlock.FACING, rotation.rotate(data.outputPortFacing()));
                        }
                        level.setBlock(targetPos, placed, placeFlags);
                    }
                }
            }

            BlockPos ctrlPos = placement.candidateBox().controllerPos();
            boolean sealed = false;
            if (level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                controller.setDisplayStyle(level, data.displayStyle());
                Identifier effectivePresetId = Optional.ofNullable(BlueprintItem.getBlueprintId(blueprintStack))
                        .or(data::blueprintId)
                        .orElse(null);
                sealed = controller.sealFromSnapshot(
                        level,
                        placement.candidateBox(),
                        data.recipe(),
                        effectivePresetId,
                        triggerPlayer,
                        false);
            }

            if (!sealed) {
                PackagedFactoryService.clearAndRemoveBoxBlocks(level, placement.candidateBox());
                for (Map.Entry<BlockPos, BlockState> entry : replacedStates.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(), placeFlags);
                }
                SealDataAccess.remove(level, ctrlPos);
                // Pause automatic serverTick retries after BoundaryAudit/seal failure to avoid
                // repeated place -> REJECTED -> rollback + chunk-sync thrashing every 20 ticks;
                // retriggered by redstone rising edge, mode toggle, blueprint swap, or BOM update.
                deployAwaitTrigger = true;
                deployRetryCooldown = 0;
                if (triggerPlayer != null) {
                    Component posComp = Component.translatable(FFLang.POSITION, ctrlPos.getX(), ctrlPos.getY(), ctrlPos.getZ());
                    Component msg = Component.translatable(FFLang.CHAT_ASSEMBLER_BLOCKED, posComp);
                    triggerPlayer.sendSystemMessage(msg);
                    triggerPlayer.sendOverlayMessage(msg);
                }
                return false;
            }

            consumeBomForBuild(data);
        } finally {
            level.captureBlockSnapshots = prevCaptureSnapshots;
        }
        bomReady = isBomComplete();
        deployRetryCooldown = 0;
        deployBackoffTicks = DEPLOY_RETRY_TICKS;
        deployAwaitTrigger = false;
        setChanged();
        syncToClient();
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0f, 1.2f);
        if (triggerPlayer != null) {
            Component msg = Component.translatable(FFLang.CHAT_ASSEMBLER_BUILT_SEALED);
            triggerPlayer.sendSystemMessage(msg);
            triggerPlayer.sendOverlayMessage(msg);
        }
        return true;
    }

    private void consumeBomForBuild(FactoryBlueprintData data) {
        for (ResourceCount rc : bomOrder) {
            long cur = bomBuffer.getOrDefault(rc.resource(), 0L);
            long rem = cur - rc.count();
            if (rem <= 0L) {
                bomBuffer.remove(rc.resource());
            } else {
                bomBuffer.put(rc.resource(), rem);
            }
        }
    }

    private void rebuildBomIndex() {
        FactoryBlueprintData data = getBlueprintData();
        if (data == null || data.bom().isEmpty()) {
            bomOrder = List.of();
            bomIndexMap = Map.of();
            return;
        }
        Map<ItemResource, Long> merged = new LinkedHashMap<>();
        for (ResourceCount rc : data.bom()) {
            if (!rc.resource().isEmpty() && rc.count() > 0L) {
                merged.merge(rc.resource(), rc.count(), Long::sum);
            }
        }
        List<ResourceCount> order = new ArrayList<>(merged.size());
        Map<ItemResource, Integer> idxMap = new LinkedHashMap<>(merged.size());
        int idx = 0;
        for (Map.Entry<ItemResource, Long> e : merged.entrySet()) {
            order.add(new ResourceCount(e.getKey(), e.getValue()));
            idxMap.put(e.getKey(), idx++);
        }
        bomOrder = List.copyOf(order);
        bomIndexMap = Map.copyOf(idxMap);
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide()) {
            ClientAssemblerView.register(level.dimension(), worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide()) {
            ClientAssemblerView.unregister(level.dimension(), worldPosition);
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null && level.isClientSide()) {
            ClientAssemblerView.unregister(level.dimension(), worldPosition);
        }
        super.onChunkUnloaded();
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        mode = input.read(KEY_MODE, Mode.CODEC).orElse(Mode.DEPLOY_IN_PLACE);
        blueprintStack = input.read(KEY_BLUEPRINT, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        bomBuffer.clear();
        input.read(KEY_BOM_BUFFER, ResourceCounts.CODEC).ifPresent(bomBuffer::putAll);
        outputStack = input.read(KEY_OUTPUT_STACK, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        powered = input.getBooleanOr(KEY_POWERED, false);
        rebuildBomIndex();
        bomReady = input.getBooleanOr(KEY_BOM_READY, isBomComplete());
        if (level != null && level.isClientSide()) {
            ClientAssemblerView.register(level.dimension(), worldPosition);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store(KEY_MODE, Mode.CODEC, mode);
        if (!blueprintStack.isEmpty()) {
            output.store(KEY_BLUEPRINT, ItemStack.CODEC, blueprintStack);
        }
        if (!bomBuffer.isEmpty()) {
            output.store(KEY_BOM_BUFFER, ResourceCounts.CODEC, ResourceCounts.normalize(bomBuffer));
        }
        if (!outputStack.isEmpty()) {
            output.store(KEY_OUTPUT_STACK, ItemStack.CODEC, outputStack);
        }
        output.putBoolean(KEY_BOM_READY, bomReady);
        output.putBoolean(KEY_POWERED, powered);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null || level.isClientSide()) {
            return;
        }
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        if (!blueprintStack.isEmpty()) {
            Containers.dropItemStack(level, x, y, z, blueprintStack.copy());
            blueprintStack = ItemStack.EMPTY;
        }
        if (!outputStack.isEmpty()) {
            Containers.dropItemStack(level, x, y, z, outputStack.copy());
            outputStack = ItemStack.EMPTY;
        }
        if (level instanceof ServerLevel serverLevel) {
            refundOrDropBomBuffer(serverLevel, null, y);
        }
        rebuildBomIndex();
        bomReady = false;
    }

    private void refundOrDropBomBuffer(ServerLevel level, @Nullable Player player, double dropY) {
        if (bomBuffer.isEmpty()) {
            return;
        }
        double dropX = worldPosition.getX() + 0.5;
        double dropZ = worldPosition.getZ() + 0.5;
        for (Map.Entry<ItemResource, Long> entry : bomBuffer.entrySet()) {
            ItemResource res = entry.getKey();
            long remaining = entry.getValue();
            if (res.isEmpty() || remaining <= 0L) {
                continue;
            }
            int maxStack = Math.max(1, res.toStack(1).getMaxStackSize());
            while (remaining > 0L) {
                int chunk = (int) Math.min(remaining, maxStack);
                ItemStack stack = res.toStack(chunk);
                if (player != null) {
                    player.getInventory().add(stack);
                }
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(level, dropX, dropY, dropZ, stack);
                }
                remaining -= chunk;
            }
        }
        bomBuffer.clear();
    }

    private final class BomBufferJournal extends SnapshotJournal<LinkedHashMap<ItemResource, Long>> {
        @Override
        protected LinkedHashMap<ItemResource, Long> createSnapshot() {
            return new LinkedHashMap<>(bomBuffer);
        }

        @Override
        protected void revertToSnapshot(LinkedHashMap<ItemResource, Long> snapshot) {
            bomBuffer.clear();
            bomBuffer.putAll(snapshot);
        }

        @Override
        protected void onRootCommit(LinkedHashMap<ItemResource, Long> originalState) {
            bomReady = isBomComplete();
            deployRetryCooldown = 0;
            deployBackoffTicks = DEPLOY_RETRY_TICKS;
            deployAwaitTrigger = false;
            setChanged();
            syncToClient();
        }
    }

    private final class OutputSlotJournal extends SnapshotJournal<ItemStack> {
        @Override
        protected ItemStack createSnapshot() {
            return outputStack.copy();
        }

        @Override
        protected void revertToSnapshot(ItemStack snapshot) {
            outputStack = snapshot == null ? ItemStack.EMPTY : snapshot.copy();
        }

        @Override
        protected void onRootCommit(ItemStack originalState) {
            setChanged();
            syncToClient();
        }
    }

    private final class SidedHandler implements ResourceHandler<ItemResource> {
        private final boolean allowIo;

        private SidedHandler(boolean allowIo) {
            this.allowIo = allowIo;
        }

        @Override
        public int size() {
            return 1 + bomOrder.size();
        }

        @Override
        public ItemResource getResource(int index) {
            if (index < 0) {
                throw new IndexOutOfBoundsException("Index " + index + " < 0");
            }
            if (index == 0) {
                return ItemResource.of(outputStack);
            }
            int bomIdx = index - 1;
            if (bomIdx >= bomOrder.size()) {
                return ItemResource.EMPTY;
            }
            ItemResource req = bomOrder.get(bomIdx).resource();
            return bomBuffer.getOrDefault(req, 0L) > 0L ? req : ItemResource.EMPTY;
        }

        @Override
        public long getAmountAsLong(int index) {
            if (index < 0) {
                throw new IndexOutOfBoundsException("Index " + index + " < 0");
            }
            if (index == 0) {
                return outputStack.isEmpty() ? 0L : outputStack.getCount();
            }
            int bomIdx = index - 1;
            if (bomIdx >= bomOrder.size()) {
                return 0L;
            }
            return bomBuffer.getOrDefault(bomOrder.get(bomIdx).resource(), 0L);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            if (index < 0) {
                throw new IndexOutOfBoundsException("Index " + index + " < 0");
            }
            if (!allowIo || index == 0 || !hasBlueprint()) {
                return 0L;
            }
            int bomIdx = index - 1;
            if (bomIdx >= bomOrder.size()) {
                return 0L;
            }
            ResourceCount entry = bomOrder.get(bomIdx);
            if (resource.isEmpty()) {
                return getMissingCount(entry.resource()) > 0L ? entry.count() : 0L;
            }
            return isValid(index, resource) ? entry.count() : 0L;
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            if (index < 0) {
                throw new IndexOutOfBoundsException("Index " + index + " < 0");
            }
            if (!allowIo || index == 0 || resource.isEmpty() || !hasBlueprint()) {
                return false;
            }
            int bomIdx = index - 1;
            if (bomIdx >= bomOrder.size()) {
                return false;
            }
            ResourceCount entry = bomOrder.get(bomIdx);
            return resource.equals(entry.resource()) && getMissingCount(resource) > 0L;
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (index < 0) {
                throw new IndexOutOfBoundsException("Index " + index + " < 0");
            }
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!allowIo || amount == 0 || !isValid(index, resource)) {
                return 0;
            }
            long missing = getMissingCount(resource);
            if (missing <= 0L) {
                return 0;
            }
            int allowed = (int) Math.min(amount, missing);
            bomJournal.updateSnapshots(transaction);
            bomBuffer.merge(resource, (long) allowed, Long::sum);
            return allowed;
        }

        @Override
        public int insert(ItemResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!allowIo || amount == 0 || !hasBlueprint()) {
                return 0;
            }
            Integer bomIdx = bomIndexMap.get(resource);
            if (bomIdx == null) {
                return 0;
            }
            return insert(bomIdx + 1, resource, amount, transaction);
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (index < 0) {
                throw new IndexOutOfBoundsException("Index " + index + " < 0");
            }
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!allowIo || index != 0 || amount == 0 || outputStack.isEmpty() || !resource.matches(outputStack)) {
                return 0;
            }
            int taken = Math.min(amount, outputStack.getCount());
            if (taken <= 0) {
                return 0;
            }
            outputJournal.updateSnapshots(transaction);
            ItemStack remaining = outputStack.copy();
            remaining.shrink(taken);
            outputStack = remaining.isEmpty() ? ItemStack.EMPTY : remaining;
            return taken;
        }

        @Override
        public int extract(ItemResource resource, int amount, TransactionContext transaction) {
            return extract(0, resource, amount, transaction);
        }
    }
}
