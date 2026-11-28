package dev.jackmeds.freezefactory.core;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import dev.jackmeds.freezefactory.api.BlackBoxExecutor;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFLang;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.MultiRecipeExecutor;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.MultiblockService;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SamplingSession;
import dev.jackmeds.freezefactory.api.SamplingStepResult;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.network.RejectionMarkersPayload;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Controller block entity: drives the §2.2 state machine (S2, §2.8.3).
 * <ul>
 *   <li>Activation (empty-hand use / redstone rising edge): INACTIVE/REJECTED → AUDIT → PREWARM (or REJECTED);
 *       PREWARM/SAMPLING/SEALED → cancel / unseal back to INACTIVE.</li>
 *   <li>The server ticker drives the {@link SamplingSession} (PREWARM/SAMPLING) and the {@link BlackBoxExecutor}
 *       (SEALED, every {@code pollTicks}) for boxes this controller activated itself ({@link #owned}); boxes whose
 *       state was written by somebody else are only observed.</li>
 *   <li>Removal by any means → {@link #preRemoveSideEffects} (plus {@link ControllerBlock}'s
 *       {@code affectNeighborsAfterRemoval}) unseals losslessly (§2.8.4).</li>
 * </ul>
 */
public class ControllerBlockEntity extends BlockEntity {
    /** Progress is re-published at most this often while the phase is unchanged (phase changes publish at once). */
    static final int PROGRESS_PUBLISH_TICKS = 20;

    private static final String KEY_LAST_STATE = "last_state";
    private static final String KEY_LAST_DIAGNOSTIC = "last_diagnostic";
    private static final String KEY_POWERED = "powered";
    private static final String KEY_OWNED = "owned";
    private static final String KEY_POLL_COUNTER = "poll_counter";
    private static final String KEY_EXEC_RECIPE = "executor_recipe";
    private static final String KEY_EXEC_STATE = "executor_state";
    private static final String KEY_PREFERRED_STYLE = "preferred_style";
    private static final String KEY_MULTIBLOCK_ID = "multiblock_id";
    private static final String KEY_ALLOW_UNSEAL = "allow_unseal_to_blocks";
    private static final String KEY_MULTI_RECIPES = "multi_recipes";
    private static final String KEY_EXTRA_CHANNELS = "extra_channels";
    private static final String KEY_REJECT_MARKERS = "reject_markers";

    private SealState lastState = SealState.INACTIVE;
    private Optional<RejectDiagnostic> lastDiagnostic = Optional.empty();
    private boolean powered;
    /** True while this controller is the driver of its box (it activated it and has not been cancelled since). */
    private boolean owned;
    private int pollCounter;
    private long lastPublishTick;
    private @Nullable SealDisplayStyle preferredStyle;
    private @Nullable Identifier multiblockId;
    private boolean allowUnsealToBlocks = true;
    private List<MultiblockDefinition.MultiRecipeEntry> multiRecipes = List.of();
    private Map<Identifier, JsonElement> extraChannels = Map.of();
    private List<BlockPos> rejectMarkers = List.of();
    private static volatile @Nullable BiConsumer<BlockPos, List<BlockPos>> rejectMarkersClientHook;

    private @Nullable SamplingSession session;
    private @Nullable BlackBoxExecutor executor;

    public ControllerBlockEntity(BlockPos worldPosition, BlockState blockState) {
        super(FFRegistry.CONTROLLER_BE.get(), worldPosition, blockState);
    }

    public SealState getLastState() {
        return lastState;
    }

    public Optional<RejectDiagnostic> getLastDiagnostic() {
        return lastDiagnostic;
    }

    public boolean isOwned() {
        return owned;
    }

    public Optional<Identifier> getMultiblockId() {
        return Optional.ofNullable(multiblockId);
    }

    public boolean isAllowUnsealToBlocks() {
        return allowUnsealToBlocks;
    }

    public List<MultiblockDefinition.MultiRecipeEntry> getActiveMultiRecipes() {
        return multiRecipes;
    }

    public Map<Identifier, JsonElement> getExtraChannels() {
        return extraChannels;
    }

    public @Nullable BlackBoxExecutor getActiveExecutor() {
        return executor;
    }

    public static void registerRejectMarkersClientHook(@Nullable BiConsumer<BlockPos, List<BlockPos>> hook) {
        rejectMarkersClientHook = hook;
    }

    public List<BlockPos> getRejectMarkers() {
        return rejectMarkers;
    }

    public void setRejectMarkers(List<BlockPos> positions) {
        List<BlockPos> next = positions == null
                ? List.of()
                : positions.stream().limit(RejectDiagnostic.MAX_POSITIONS).map(BlockPos::immutable).toList();
        boolean changed = !next.equals(this.rejectMarkers);
        if (changed) {
            this.rejectMarkers = next;
            setChanged();
        }
        if ((changed || !next.isEmpty()) && level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            for (ServerPlayer tracking : serverLevel.getChunkSource().chunkMap.getPlayers(
                    ChunkPos.containing(worldPosition), false)) {
                if (tracking.connection != null && tracking.connection.hasChannel(RejectionMarkersPayload.TYPE)) {
                    PacketDistributor.sendToPlayer(tracking, new RejectionMarkersPayload(worldPosition, next));
                }
            }
        }
    }

    public void prepareForPack() {
        owned = false;
        session = null;
        executor = null;
        multiblockId = null;
        allowUnsealToBlocks = true;
        multiRecipes = List.of();
        extraChannels = Map.of();
        pollCounter = 0;
        lastState = SealState.INACTIVE;
        lastDiagnostic = Optional.empty();
        rejectMarkers = List.of();
        setChanged();
    }

    public boolean canUnsealToBlocks(ServerLevel level) {
        if (multiblockId != null) {
            Optional<MultiblockDefinition> live = FFServices.multiblocks()
                    .flatMap(ms -> ms.getDefinition(level.getServer(), multiblockId));
            if (live.isPresent()) {
                return live.get().allowUnsealToBlocks();
            }
        }
        return allowUnsealToBlocks;
    }

    public void setLastResult(SealState state, Optional<RejectDiagnostic> diagnostic) {
        if (state != lastState || !diagnostic.equals(lastDiagnostic)) {
            this.lastState = state;
            this.lastDiagnostic = diagnostic;
            setChanged();
        }
    }

    // ------------------------------------------------------------------ redstone (§2.2)

    /** Called by {@link ControllerBlock#neighborChanged}; only a false → true transition activates. */
    void onRedstone(ServerLevel level, boolean signal) {
        boolean rising = signal && !powered;
        if (signal != powered) {
            powered = signal;
            setChanged();
        }
        if (rising) {
            activate(level, null);
        }
    }

    // ------------------------------------------------------------------ activation (§2.2)

    /** Empty-hand right click ({@code player != null}) or redstone rising edge ({@code player == null}). */
    public void activate(ServerLevel level, @Nullable Player player) {
        Optional<SealControl> controlOpt = FFServices.control();
        Optional<SamplingService> samplingOpt = FFServices.sampling();
        if (controlOpt.isEmpty() || samplingOpt.isEmpty() || FFServices.executorFactory().isEmpty()) {
            tell(player, Component.translatable(FFLang.CHAT_SERVICE_UNAVAILABLE));
            return;
        }
        SealControl control = controlOpt.get();
        Optional<SealBox> existing = SealDataAccess.boxByController(level, worldPosition);
        if (existing.isPresent() && existing.get().state().isIsolated()) {
            SealBox box = existing.get();
            if (player == null || player.isShiftKeyDown()) {
                boolean wasSealed = box.state().isFrozen();
                if (!releaseBox(level, control, player, false)) {
                    return;
                }
                setLastResult(SealState.INACTIVE, Optional.empty());
                tell(player, Component.translatable(wasSealed ? FFLang.CHAT_UNSEALED : FFLang.CHAT_CANCELLED));
                if (wasSealed) {
                    level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 1.0f);
                    level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0f, 1.0f);
                }
                return;
            }
            sendInspectActionBar(player, box);
            return;
        }

        Optional<MultiblockService.MatchResult> multiblockMatch = FFServices.multiblocks()
                .flatMap(ms -> ms.matchAtController(level, worldPosition));
        if (multiblockMatch.isPresent()) {
            MultiblockService.MatchResult match = multiblockMatch.get();
            SealDisplayStyle style = preferredStyle != null ? preferredStyle : match.definition().defaultDisplayStyle();
            sealWithMultiblock(level, match.definition(), match.toSealBox(style), player);
            return;
        }

        multiblockId = null;
        allowUnsealToBlocks = true;
        multiRecipes = List.of();
        extraChannels = Map.of();
        setRejectMarkers(List.of());

        // AUDIT: §2.1 validation, then the §2.3 boundary audit.
        setLastResult(SealState.AUDIT, Optional.empty());
        ValidationResult result = control.validateAndCreateBox(level, worldPosition);
        SealBox box = result.box();
        if (box != null && preferredStyle != null) {
            box = box.withDisplayStyle(preferredStyle);
        }
        if (!result.isOk() || box == null) {
            RejectDiagnostic diagnostic = result.error() != null ? result.error()
                    : RejectDiagnostic.of(RejectReason.PORTS_NOT_FOUND);
            if (box != null) {
                SealDataAccess.upsert(level, box.withRejection(diagnostic));
            } else {
                // No three-point box: drop any stale entry; the diagnostic lives on this BE (ThroughputView reads it).
                SealDataAccess.remove(level, worldPosition);
            }
            reject(player, diagnostic);
            return;
        }
        Optional<RejectDiagnostic> leak = control.auditBoundary(level, box);
        if (leak.isPresent()) {
            SealDataAccess.upsert(level, box.withRejection(leak.get()));
            reject(player, leak.get());
            return;
        }

        // Audit passed → PREWARM: fresh ledgers, isolation on, new sampling session.
        resetLedger(level, box.inputPortPos());
        resetLedger(level, box.outputPortPos());
        control.isolate(level, box.withState(SealState.PREWARM).withSamplingProgress(0));
        session = samplingOpt.get().createSession(box);
        executor = null;
        owned = true;
        pollCounter = 0;
        lastPublishTick = level.getGameTime();
        setLastResult(SealState.PREWARM, Optional.empty());
        setChanged();
        tell(player, Component.translatable(FFLang.CHAT_AUDIT_PASSED));
        tell(player, Component.translatable(FFLang.CHAT_PREWARM_STARTED));
        if (player != null) {
            player.sendOverlayMessage(Component.translatable(FFLang.CHAT_SAMPLING_STARTED));
        }
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0f, 1.0f);
    }

    private void reject(@Nullable Player player, RejectDiagnostic diagnostic) {
        owned = false;
        session = null;
        executor = null;
        multiblockId = null;
        allowUnsealToBlocks = true;
        multiRecipes = List.of();
        extraChannels = Map.of();
        setLastResult(SealState.REJECTED, Optional.of(diagnostic));
        setChanged();
        Component msg = rejectionMessage(diagnostic);
        tell(player, msg);
        if (player != null) {
            player.sendOverlayMessage(msg);
        }
        level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
    }

    /** Cancel / unseal: enforces {@code allow_unseal_to_blocks} unless forced (admin/benchmark/removal). */
    private boolean releaseBox(ServerLevel level, SealControl control, @Nullable Player player, boolean force) {
        boolean wasSealed = SealDataAccess.boxByController(level, worldPosition)
                .map(b -> b.state().isFrozen())
                .orElse(false);
        if (!force && wasSealed && !canUnsealToBlocks(level)) {
            Component denied = Component.translatable(FFLang.CHAT_UNSEAL_DISALLOWED);
            tell(player, denied);
            if (player != null) {
                player.sendOverlayMessage(denied);
            }
            level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
            return false;
        }
        control.unfreeze(level, worldPosition);
        control.deisolate(level, worldPosition);
        SealDataAccess.remove(level, worldPosition);
        owned = false;
        session = null;
        executor = null;
        multiblockId = null;
        allowUnsealToBlocks = true;
        multiRecipes = List.of();
        extraChannels = Map.of();
        pollCounter = 0;
        setRejectMarkers(List.of());
        setChanged();
        return true;
    }

    public boolean tryMatchAndSealPreset(ServerLevel level, Identifier presetId, @Nullable Player player) {
        Optional<MultiblockService> serviceOpt = FFServices.multiblocks();
        if (serviceOpt.isEmpty()) {
            tell(player, Component.translatable(FFLang.CHAT_SERVICE_UNAVAILABLE));
            return false;
        }
        MultiblockService service = serviceOpt.get();
        Optional<MultiblockDefinition> defOpt = service.getDefinition(level.getServer(), presetId);
        if (defOpt.isEmpty()) {
            setRejectMarkers(List.of());
            Component unknown = Component.translatable(FFLang.CHAT_MULTIBLOCK_UNKNOWN, presetId.toString());
            tell(player, unknown);
            if (player != null) {
                player.sendOverlayMessage(unknown);
            }
            level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
            return false;
        }
        Optional<MultiblockService.MatchResult> matchOpt =
                service.matchDefinitionAtController(level, worldPosition, presetId);
        if (matchOpt.isPresent()) {
            MultiblockService.MatchResult match = matchOpt.get();
            SealDisplayStyle style = preferredStyle != null ? preferredStyle : match.definition().defaultDisplayStyle();
            return sealWithMultiblock(level, match.definition(), match.toSealBox(style), player);
        }
        BlockPos mismatch = service.findFirstMismatch(level, worldPosition, presetId).orElse(worldPosition);
        setRejectMarkers(List.of(mismatch));
        Component posComp = Component.translatable(FFLang.POSITION, mismatch.getX(), mismatch.getY(), mismatch.getZ());
        Component msg = Component.translatable(FFLang.CHAT_BLUEPRINT_MATCH_FAILED, posComp);
        tell(player, msg);
        if (player != null) {
            player.sendOverlayMessage(msg);
        }
        level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
        return false;
    }

    public boolean sealWithMultiblock(
            ServerLevel level,
            MultiblockDefinition def,
            SealBox candidateBox,
            @Nullable Player player) {
        return sealWithMultiblock(level, def, candidateBox, player, true);
    }

    private boolean sealWithMultiblock(
            ServerLevel level,
            MultiblockDefinition def,
            SealBox candidateBox,
            @Nullable Player player,
            boolean notifySuccess) {
        Optional<SealControl> controlOpt = FFServices.control();
        Optional<MultiRecipeExecutor.Factory> multiFactoryOpt = FFServices.multiExecutorFactory();
        if (controlOpt.isEmpty() || multiFactoryOpt.isEmpty()) {
            tell(player, Component.translatable(FFLang.CHAT_SERVICE_UNAVAILABLE));
            return false;
        }
        SealControl control = controlOpt.get();
        SealDisplayStyle style = preferredStyle != null ? preferredStyle : def.defaultDisplayStyle();
        SealBox styledBox = candidateBox.withDisplayStyle(style);

        setLastResult(SealState.AUDIT, Optional.empty());
        Optional<RejectDiagnostic> validationErr = control.validateExplicitBox(level, styledBox);
        if (validationErr.isPresent()) {
            SealDataAccess.upsert(level, styledBox.withRejection(validationErr.get()));
            reject(player, validationErr.get());
            return false;
        }
        Optional<RejectDiagnostic> leak = control.auditBoundary(level, styledBox);
        if (leak.isPresent()) {
            SealDataAccess.upsert(level, styledBox.withRejection(leak.get()));
            reject(player, leak.get());
            return false;
        }

        resetLedger(level, styledBox.inputPortPos());
        resetLedger(level, styledBox.outputPortPos());
        MultiRecipeExecutor multiExec = multiFactoryOpt.get().create(def.recipes(), def.extraChannels());
        Recipe summaryRecipe = multiExec.recipe();

        SealBox prewarm = styledBox.withState(SealState.PREWARM).withSamplingProgress(1000);
        control.isolate(level, prewarm);
        SealBox withRecipe = prewarm.withRecipe(summaryRecipe);
        SealDataAccess.upsert(level, withRecipe);
        control.freeze(level, withRecipe);

        this.multiblockId = def.id().orElse(null);
        this.allowUnsealToBlocks = def.allowUnsealToBlocks();
        this.multiRecipes = List.copyOf(def.recipes());
        this.extraChannels = Map.copyOf(def.extraChannels());
        this.executor = multiExec;
        this.session = null;
        this.owned = true;
        this.pollCounter = 0;
        setRejectMarkers(List.of());
        setLastResult(SealState.SEALED, Optional.empty());
        setChanged();
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0f, 1.2f);
        if (notifySuccess) {
            Component sealedMsg = def.id().isPresent()
                    ? Component.translatable(FFLang.CHAT_MULTIBLOCK_SEALED, def.id().get().toString())
                    : Component.translatable(FFLang.CHAT_BLUEPRINT_SEALED);
            tell(player, sealedMsg);
            if (player != null) {
                player.sendOverlayMessage(sealedMsg);
            }
        }
        return true;
    }

    public boolean sealFromSnapshot(
            ServerLevel level,
            SealBox candidateBox,
            Recipe recipe,
            @Nullable Identifier presetId,
            @Nullable Player player) {
        return sealFromSnapshot(level, candidateBox, recipe, presetId, player, true);
    }

    public boolean sealFromSnapshot(
            ServerLevel level,
            SealBox candidateBox,
            Recipe recipe,
            @Nullable Identifier presetId,
            @Nullable Player player,
            boolean notifySuccess) {
        if (presetId != null) {
            Optional<MultiblockDefinition> preset = FFServices.multiblocks()
                    .flatMap(ms -> ms.getDefinition(level.getServer(), presetId));
            if (preset.isPresent()) {
                return sealWithMultiblock(level, preset.get(), candidateBox, player, notifySuccess);
            }
        }
        Optional<SealControl> controlOpt = FFServices.control();
        if (controlOpt.isEmpty() || FFServices.executorFactory().isEmpty()) {
            tell(player, Component.translatable(FFLang.CHAT_SERVICE_UNAVAILABLE));
            return false;
        }
        SealControl control = controlOpt.get();
        SealDisplayStyle style = preferredStyle != null ? preferredStyle : candidateBox.displayStyle();
        SealBox styledBox = candidateBox.withDisplayStyle(style);
        setLastResult(SealState.AUDIT, Optional.empty());
        Optional<RejectDiagnostic> validationErr = control.validateExplicitBox(level, styledBox);
        if (validationErr.isPresent()) {
            SealDataAccess.upsert(level, styledBox.withRejection(validationErr.get()));
            reject(player, validationErr.get());
            return false;
        }
        Optional<RejectDiagnostic> leak = control.auditBoundary(level, styledBox);
        if (leak.isPresent()) {
            SealDataAccess.upsert(level, styledBox.withRejection(leak.get()));
            reject(player, leak.get());
            return false;
        }
        resetLedger(level, styledBox.inputPortPos());
        resetLedger(level, styledBox.outputPortPos());
        this.multiblockId = null;
        this.allowUnsealToBlocks = true;
        this.multiRecipes = List.of();
        SealBox prewarm = styledBox.withState(SealState.PREWARM).withSamplingProgress(1000);
        control.isolate(level, prewarm);
        this.owned = true;
        seal(level, prewarm, recipe, controlOpt);
        setRejectMarkers(List.of());
        if (notifySuccess) {
            Component msg = Component.translatable(FFLang.CHAT_BLUEPRINT_SEALED);
            tell(player, msg);
            if (player != null) {
                player.sendOverlayMessage(msg);
            }
        }
        return true;
    }

    private static void resetLedger(ServerLevel level, BlockPos portPos) {
        if (level.getBlockEntity(portPos) instanceof PortLedgerAccess port) {
            port.resetLedger();
        }
    }

    private static void tell(@Nullable Player player, Component message) {
        if (player != null) {
            player.sendSystemMessage(message);
        }
    }

    /** {@code freezefactory.chat.rejected}: reason + up to 8 positions. */
    public static Component rejectionMessage(RejectDiagnostic diagnostic) {
        MutableComponent positions = Component.empty();
        for (int i = 0; i < diagnostic.positions().size(); i++) {
            BlockPos p = diagnostic.positions().get(i);
            if (i > 0) {
                positions.append(" ");
            }
            positions.append(Component.translatable(FFLang.POSITION, p.getX(), p.getY(), p.getZ()));
        }
        return Component.translatable(FFLang.CHAT_REJECTED,
                Component.translatable(diagnostic.reason().translationKey()), positions);
    }

    private void sendInspectActionBar(Player player, SealBox box) {
        Component msg;
        if (box.state() == SealState.SEALED) {
            Optional<Recipe> recipeOpt = box.activeRecipe();
            if (recipeOpt.isEmpty()) {
                Component none = Component.translatable(FFLang.JADE_THROUGHPUT_NONE);
                msg = Component.translatable(FFLang.JADE_THROUGHPUT, none, none);
            } else {
                Recipe recipe = recipeOpt.get();
                Component inComp = formatSide(recipe.inputs(), recipe::inputsPerMinute);
                Component outComp = formatSide(recipe.outputs(), recipe::outputsPerMinute);
                msg = Component.translatable(FFLang.JADE_THROUGHPUT, inComp, outComp);
            }
        } else {
            int percent = Math.clamp(box.samplingProgressPermille() / 10, 0, 100);
            msg = switch (box.state()) {
                case PREWARM -> Component.translatable(FFLang.JADE_STATUS_PREWARM, percent);
                case SAMPLING -> Component.translatable(FFLang.JADE_STATUS_SAMPLING, percent);
                default -> Component.translatable(FFLang.JADE_STATUS_SEALED);
            };
        }
        player.sendOverlayMessage(msg);
    }

    private static Component formatSide(Map<ItemResource, Long> items, java.util.function.ToDoubleFunction<ItemResource> rateFn) {
        if (items.isEmpty()) {
            return Component.translatable(FFLang.JADE_THROUGHPUT_NONE);
        }
        MutableComponent result = Component.empty();
        boolean first = true;
        for (ItemResource resource : items.keySet()) {
            if (!first) {
                result.append(Component.translatable(FFLang.JADE_THROUGHPUT_SEPARATOR));
            }
            first = false;
            String formattedRate = formatRate(rateFn.applyAsDouble(resource));
            Component itemName = resource.toStack().getHoverName();
            result.append(Component.translatable(FFLang.JADE_THROUGHPUT_ENTRY, formattedRate, itemName));
        }
        return result;
    }

    private static String formatRate(double rate) {
        java.text.DecimalFormat df = new java.text.DecimalFormat("0.#", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT));
        return df.format(rate);
    }

    // ------------------------------------------------------------------ ticker (§2.8.3)

    public static void serverTick(Level level, BlockPos pos, BlockState state, ControllerBlockEntity controller) {
        if (level instanceof ServerLevel serverLevel) {
            controller.tickServer(serverLevel);
        }
    }

    private void tickServer(ServerLevel level) {
        Optional<SealBox> entry = SealDataAccess.boxByController(level, worldPosition);
        if (entry.isEmpty()) {
            if (owned || session != null || executor != null || multiblockId != null || !multiRecipes.isEmpty()) {
                owned = false;
                session = null;
                executor = null;
                multiblockId = null;
                allowUnsealToBlocks = true;
                multiRecipes = List.of();
        extraChannels = Map.of();
                setChanged();
            }
            if (lastState.isIsolated()) {
                setLastResult(SealState.INACTIVE, Optional.empty());
            }
            return;
        }
        SealBox box = entry.get();
        if (!owned) {
            // Somebody else (tests, commands) owns this entry: mirror it, never drive it.
            mirror(box);
            return;
        }
        switch (box.state()) {
            case PREWARM, SAMPLING -> tickSampling(level, box);
            case SEALED -> tickSealed(level, box);
            default -> {
                // Unsealed externally (unsealall, reconcile, deisolate): stop driving.
                owned = false;
                session = null;
                executor = null;
                multiblockId = null;
                allowUnsealToBlocks = true;
                multiRecipes = List.of();
        extraChannels = Map.of();
                setChanged();
                mirror(box);
            }
        }
    }

    private void mirror(SealBox box) {
        if (box.state() == SealState.REJECTED) {
            setLastResult(SealState.REJECTED, box.rejectDiagnostic());
        } else if (box.state() != lastState) {
            setLastResult(box.state(), Optional.empty());
        }
    }

    private void tickSampling(ServerLevel level, SealBox box) {
        Optional<SealControl> control = FFServices.control();
        if (session == null) {
            Optional<SamplingService> sampling = FFServices.sampling();
            if (sampling.isEmpty()) {
                return;
            }
            // Fresh session (activation or reload): restart the steady-state measurement from PREWARM.
            session = sampling.get().createSession(box);
        }
        SamplingStepResult step = session.tick(level, box);
        long now = level.getGameTime();
        switch (step) {
            case SamplingStepResult.Prewarming prewarming -> publishProgress(level, box, SealState.PREWARM,
                    prewarming.permille(), now);
            case SamplingStepResult.Sampling sampling -> publishProgress(level, box, SealState.SAMPLING,
                    sampling.permille(), now);
            case SamplingStepResult.Rejected rejected -> {
                control.ifPresent(c -> {
                    c.unfreeze(level, worldPosition);
                    c.deisolate(level, worldPosition);
                });
                SealBox current = SealDataAccess.boxByController(level, worldPosition).orElse(box);
                SealDataAccess.upsert(level, current.withRejection(rejected.diagnostic()));
                owned = false;
                session = null;
                executor = null;
                setLastResult(SealState.REJECTED, Optional.of(rejected.diagnostic()));
                setChanged();
                level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0f, 0.8f);
            }
            case SamplingStepResult.Converged converged -> seal(level, box, converged.recipe(), control);
        }
    }

    private void publishProgress(ServerLevel level, SealBox box, SealState phase, int permille, long now) {
        boolean phaseChanged = box.state() != phase;
        boolean due = now - lastPublishTick >= PROGRESS_PUBLISH_TICKS && box.samplingProgressPermille() != permille;
        if (phaseChanged || due) {
            SealDataAccess.upsert(level, box.withState(phase).withSamplingProgress(permille));
            lastPublishTick = now;
            setLastResult(phase, Optional.empty());
        }
    }

    /** Lossless benchmark helper: transitions a valid factory directly into SEALED with active black-box executor. */
    public boolean sealForBenchmark(ServerLevel level, Recipe recipe) {
        Optional<SealControl> controlOpt = FFServices.control();
        if (controlOpt.isEmpty()) {
            return false;
        }
        SealControl control = controlOpt.get();
        ValidationResult res = control.validateAndCreateBox(level, worldPosition);
        if (!res.isOk() || res.box() == null) {
            return false;
        }
        SealBox box = preferredStyle != null ? res.box().withDisplayStyle(preferredStyle) : res.box();
        control.isolate(level, box.withState(SealState.PREWARM).withSamplingProgress(1000));
        owned = true;
        seal(level, box.withState(SealState.PREWARM), recipe, controlOpt);
        return true;
    }

    /** Lossless unseal helper for benchmark phase transitions. */
    public void unsealForBenchmark(ServerLevel level) {
        Optional<SealControl> controlOpt = FFServices.control();
        if (controlOpt.isPresent()) {
            releaseBox(level, controlOpt.get(), null, true);
        }
        setLastResult(SealState.INACTIVE, Optional.empty());
    }

    private void seal(ServerLevel level, SealBox box, Recipe recipe, Optional<SealControl> control) {
        Optional<BlackBoxExecutor.Factory> factory = FFServices.executorFactory();
        if (control.isEmpty() || factory.isEmpty()) {
            return;
        }
        multiblockId = null;
        allowUnsealToBlocks = true;
        multiRecipes = List.of();
        extraChannels = Map.of();
        // freeze() rebuilds the SEALED entry from the stored one, so the recipe must be stored first.
        SealBox withRecipe = box.withRecipe(recipe).withSamplingProgress(1000);
        SealDataAccess.upsert(level, withRecipe);
        control.get().freeze(level, withRecipe);
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0f, 1.2f);
        executor = factory.get().create(recipe);
        session = null;
        pollCounter = 0;
        setRejectMarkers(List.of());
        setLastResult(SealState.SEALED, Optional.empty());
        setChanged();
    }

    private void tickSealed(ServerLevel level, SealBox box) {
        session = null;
        if (!multiRecipes.isEmpty()) {
            if (!(executor instanceof MultiRecipeExecutor multiExec) || !multiExec.entries().equals(multiRecipes)) {
                Optional<MultiRecipeExecutor.Factory> factory = FFServices.multiExecutorFactory();
                if (factory.isEmpty()) {
                    return;
                }
                executor = factory.get().create(multiRecipes, extraChannels);
            }
            MultiRecipeExecutor multiExec = (MultiRecipeExecutor) executor;
            setLastResult(SealState.SEALED, Optional.empty());
            if (++pollCounter >= Math.max(1, FFConfig.pollTicks())) {
                pollCounter = 0;
                long prevProgress = multiExec.totalProgressTicks();
                boolean committed = multiExec.tickPoll(level, box, level.getGameTime());
                if (committed || multiExec.totalProgressTicks() != prevProgress) {
                    setChanged();
                }
            }
            return;
        }
        if (box.activeRecipe().isEmpty()) {
            return;
        }
        Recipe recipe = box.activeRecipe().get();
        if (executor == null || executor instanceof MultiRecipeExecutor || !executor.recipe().equals(recipe)) {
            Optional<BlackBoxExecutor.Factory> factory = FFServices.executorFactory();
            if (factory.isEmpty()) {
                return;
            }
            executor = factory.get().create(recipe);
        }
        setLastResult(SealState.SEALED, Optional.empty());
        if (++pollCounter >= Math.max(1, FFConfig.pollTicks())) {
            pollCounter = 0;
            if (executor.tickPoll(level, box, level.getGameTime())) {
                setChanged();
            }
        }
    }

    // ------------------------------------------------------------------ removal (§2.8.4)

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel serverLevel) {
            unsealRemoved(serverLevel, pos);
        }
        owned = false;
        session = null;
        executor = null;
        multiblockId = null;
        allowUnsealToBlocks = true;
        multiRecipes = List.of();
        extraChannels = Map.of();
    }

    /** Lossless unseal of the box keyed by {@code pos} (idempotent): unfreeze → deisolate → remove entry. */
    static void unsealRemoved(ServerLevel level, BlockPos pos) {
        if (SealDataAccess.boxByController(level, pos).isEmpty()) {
            return;
        }
        FFServices.control().ifPresent(c -> {
            c.unfreeze(level, pos);
            c.deisolate(level, pos);
        });
        SealDataAccess.remove(level, pos);
    }

    public SealDisplayStyle cycleDisplayStyle(ServerLevel level, @Nullable Player player) {
        Optional<SealBox> existing = SealDataAccess.boxByController(level, worldPosition);
        SealDisplayStyle current = existing.map(SealBox::displayStyle)
                .orElseGet(() -> preferredStyle != null ? preferredStyle : FFConfig.defaultDisplayStyle());
        SealDisplayStyle next = current.next();
        setDisplayStyle(level, next);
        level.playSound(null, worldPosition, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.9f, 1.15f);
        if (player != null) {
            player.sendOverlayMessage(Component.translatable(FFLang.WRENCH_STYLE_CHANGED,
                    Component.translatable(next.translationKey())));
        }
        return next;
    }

    public void setDisplayStyle(ServerLevel level, SealDisplayStyle style) {
        this.preferredStyle = style;
        setChanged();
        SealDataAccess.boxByController(level, worldPosition)
                .ifPresent(box -> SealDataAccess.upsert(level, box.withDisplayStyle(style)));
    }

    // ------------------------------------------------------------------ persistence (§2.8.1)

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        lastState = input.read(KEY_LAST_STATE, SealState.CODEC).orElse(SealState.INACTIVE);
        lastDiagnostic = input.read(KEY_LAST_DIAGNOSTIC, RejectDiagnostic.CODEC);
        powered = input.getBooleanOr(KEY_POWERED, false);
        owned = input.getBooleanOr(KEY_OWNED, false);
        pollCounter = Math.max(0, input.getIntOr(KEY_POLL_COUNTER, 0));
        preferredStyle = input.read(KEY_PREFERRED_STYLE, SealDisplayStyle.CODEC).orElse(null);
        multiblockId = input.read(KEY_MULTIBLOCK_ID, Identifier.CODEC).orElse(null);
        allowUnsealToBlocks = input.getBooleanOr(KEY_ALLOW_UNSEAL, true);
        multiRecipes = input.read(KEY_MULTI_RECIPES, MultiblockDefinition.MultiRecipeEntry.CODEC.listOf())
                .orElse(List.of());
        extraChannels = input.read(KEY_EXTRA_CHANNELS, Codec.unboundedMap(Identifier.CODEC, ExtraCodecs.JSON))
                .orElse(Map.of());
        rejectMarkers = input.read(KEY_REJECT_MARKERS, BlockPos.CODEC.listOf()).orElse(List.of());
        session = null;
        executor = null;
        if (!multiRecipes.isEmpty()) {
            Optional<MultiRecipeExecutor.Factory> multiFactory = FFServices.multiExecutorFactory();
            if (multiFactory.isPresent()) {
                MultiRecipeExecutor restored = multiFactory.get().create(multiRecipes, extraChannels);
                input.child(KEY_EXEC_STATE).ifPresent(restored::loadState);
                executor = restored;
                return;
            }
        }
        Optional<Recipe> recipe = input.read(KEY_EXEC_RECIPE, Recipe.CODEC);
        Optional<BlackBoxExecutor.Factory> factory = FFServices.executorFactory();
        if (recipe.isPresent() && factory.isPresent()) {
            BlackBoxExecutor restored = factory.get().create(recipe.get());
            input.child(KEY_EXEC_STATE).ifPresent(restored::loadState);
            executor = restored;
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store(KEY_LAST_STATE, SealState.CODEC, lastState);
        lastDiagnostic.ifPresent(d -> output.store(KEY_LAST_DIAGNOSTIC, RejectDiagnostic.CODEC, d));
        output.putBoolean(KEY_POWERED, powered);
        output.putBoolean(KEY_OWNED, owned);
        output.putInt(KEY_POLL_COUNTER, pollCounter);
        if (preferredStyle != null) {
            output.store(KEY_PREFERRED_STYLE, SealDisplayStyle.CODEC, preferredStyle);
        }
        if (multiblockId != null) {
            output.store(KEY_MULTIBLOCK_ID, Identifier.CODEC, multiblockId);
        }
        output.putBoolean(KEY_ALLOW_UNSEAL, allowUnsealToBlocks);
        if (!multiRecipes.isEmpty()) {
            output.store(KEY_MULTI_RECIPES, MultiblockDefinition.MultiRecipeEntry.CODEC.listOf(), multiRecipes);
        }
        if (!extraChannels.isEmpty()) {
            output.store(KEY_EXTRA_CHANNELS, Codec.unboundedMap(Identifier.CODEC, ExtraCodecs.JSON), extraChannels);
        }
        if (!rejectMarkers.isEmpty()) {
            output.store(KEY_REJECT_MARKERS, BlockPos.CODEC.listOf(), rejectMarkers);
        }
        if (executor != null) {
            output.store(KEY_EXEC_RECIPE, Recipe.CODEC, executor.recipe());
            executor.saveState(output.child(KEY_EXEC_STATE));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        if (!rejectMarkers.isEmpty()) {
            output.store(KEY_REJECT_MARKERS, BlockPos.CODEC.listOf(), rejectMarkers);
        }
        return output.buildResult();
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ValueInput valueInput) {
        handleUpdateTag(valueInput);
        BiConsumer<BlockPos, List<BlockPos>> hook = rejectMarkersClientHook;
        if (hook != null && level != null && level.isClientSide()) {
            hook.accept(worldPosition, rejectMarkers);
        }
    }

    @Override
    public void handleUpdateTag(ValueInput input) {
        rejectMarkers = input.read(KEY_REJECT_MARKERS, BlockPos.CODEC.listOf()).orElse(List.of());
    }
}
