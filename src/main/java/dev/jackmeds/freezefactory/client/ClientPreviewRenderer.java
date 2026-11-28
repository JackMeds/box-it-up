package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jackmeds.freezefactory.api.ClientAssemblerView;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.FactoryBlueprintData;
import dev.jackmeds.freezefactory.api.PackagedFactoryData;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import dev.jackmeds.freezefactory.core.AssemblerBlock;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.BlueprintItem;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.PackagedFactoryItem;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BlueprintService;
import dev.jackmeds.freezefactory.server.BoxValidation;
import dev.jackmeds.freezefactory.server.PackagedFactoryService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jspecify.annotations.Nullable;

/**
 * Client-side holographic preview (Item 2), 3D directional arrows, 3s inspect pulse (Item 5),
 * 12s see-through rejection red box (Item 6), silent thermal/node overlay (CR-3), and
 * CR-5 3D block ghost rendering for Packaged Factory, Blueprint, and Assembler (M4).
 */
public final class ClientPreviewRenderer {
    private static final long REJECTION_DURATION_MS = 12000L;
    private static final int ASSEMBLER_PREVIEW_RADIUS = 48;
    private static final int BLUEPRINT_CONTROLLER_SCAN_RADIUS = 8;

    private static final int GHOST_CYAN = ARGB.color(145, 95, 235, 255);
    private static final int GHOST_EMERALD = ARGB.color(150, 80, 255, 170);
    private static final int GHOST_SOFT_CYAN = ARGB.color(85, 95, 235, 255);
    private static final int GHOST_RED = ARGB.color(185, 255, 65, 65);
    private static final int FALLBACK_RED_AIR = ARGB.color(115, 255, 45, 45);
    private static final int WIRE_VALID = 0xCC00FFAA;
    private static final int WIRE_INVALID = 0xFFFF2222;
    private static final int WIRE_PENDING = 0x9900E5FF;
    private static final int WIRE_SOFT = 0x8000E5FF;

    private record MarkerEntry(@Nullable BlockPos controllerPos, long expireMs) {
    }

    private record GhostQuad(float x, float y, float z, float scale, BakedQuad quad, int argb) {
    }

    private record FallbackBox(AABB aabb, int argb) {
    }

    private static final class GhostBatch {
        final List<GhostQuad> quads = new ArrayList<>();
        final List<FallbackBox> fallbackBoxes = new ArrayList<>();
        final List<AABB> redOutlines = new ArrayList<>();

        void addCell(
                Level level,
                BlockStateModelSet models,
                RandomSource random,
                List<BlockStateModelPart> parts,
                BlockPos pos,
                BlockState state,
                int tintArgb,
                float scale,
                boolean redOutline) {
            if (state.isAir()) {
                if (redOutline) {
                    AABB aabb = new AABB(pos).inflate(0.004);
                    fallbackBoxes.add(new FallbackBox(aabb, FALLBACK_RED_AIR));
                    redOutlines.add(new AABB(pos).inflate(0.008));
                }
                return;
            }
            if (state.getRenderShape() != RenderShape.MODEL) {
                AABB aabb = redOutline ? new AABB(pos).inflate(0.004) : new AABB(pos).deflate(0.04);
                fallbackBoxes.add(new FallbackBox(aabb, tintArgb));
                if (redOutline) {
                    redOutlines.add(new AABB(pos).inflate(0.008));
                }
                return;
            }

            BlockStateModel model = models.get(state);
            parts.clear();
            random.setSeed(state.getSeed(pos));
            if (level instanceof ClientLevel clientLevel) {
                model.collectParts(clientLevel, pos, state, random, parts);
            } else {
                model.collectParts(random, parts);
            }

            int addedBefore = quads.size();
            for (BlockStateModelPart part : parts) {
                for (Direction d : Direction.values()) {
                    for (BakedQuad quad : part.getQuads(d)) {
                        if (TextureAtlas.LOCATION_BLOCKS.equals(quad.materialInfo().sprite().atlasLocation())) {
                            quads.add(new GhostQuad(
                                    pos.getX(), pos.getY(), pos.getZ(), scale,
                                    quad, shadeColor(tintArgb, quad.direction())));
                        }
                    }
                }
                for (BakedQuad quad : part.getQuads(null)) {
                    if (TextureAtlas.LOCATION_BLOCKS.equals(quad.materialInfo().sprite().atlasLocation())) {
                        quads.add(new GhostQuad(
                                pos.getX(), pos.getY(), pos.getZ(), scale,
                                quad, shadeColor(tintArgb, quad.direction())));
                    }
                }
            }

            if (quads.size() == addedBefore) {
                AABB aabb = redOutline ? new AABB(pos).inflate(0.004) : new AABB(pos).deflate(0.04);
                fallbackBoxes.add(new FallbackBox(aabb, tintArgb));
            }
            if (redOutline) {
                redOutlines.add(new AABB(pos).inflate(0.008));
            }
        }

        boolean isEmpty() {
            return quads.isEmpty() && fallbackBoxes.isEmpty() && redOutlines.isEmpty();
        }
    }

    private static final Map<BlockPos, MarkerEntry> REJECTION_MARKERS = new ConcurrentHashMap<>();
    private static volatile @Nullable BlockPos pulsedController;
    private static volatile long pulseEndTime;

    private record CachedCandidate(
            SealBox box,
            boolean valid,
            BlockPos inputPos,
            @Nullable Direction inDir,
            BlockPos outputPos,
            @Nullable Direction outDir) {
    }

    private static volatile long lastScanGameTime = Long.MIN_VALUE;
    private static volatile @Nullable ChunkPos lastScanChunk;
    private static volatile int lastScanY = Integer.MIN_VALUE;
    private static volatile @Nullable CachedCandidate cachedCandidate;

    private ClientPreviewRenderer() {
    }

    public static void init() {
        ClientSealView.addListener((dim, chunk, before, after) -> {
            invalidateCache();
            for (SealBox box : after) {
                if (box.state() == SealState.REJECTED && box.rejectDiagnostic().isPresent()) {
                    triggerRejection(box);
                }
            }
        });
        ControllerBlockEntity.registerRejectMarkersClientHook(ClientPreviewRenderer::handleRejectionMarkers);
    }

    public static void invalidateCache() {
        lastScanGameTime = Long.MIN_VALUE;
    }

    public static void clearAll() {
        REJECTION_MARKERS.clear();
        pulsedController = null;
        pulseEndTime = 0L;
        cachedCandidate = null;
        invalidateCache();
    }

    public static void triggerControllerPulse(BlockPos pos) {
        pulsedController = pos.immutable();
        pulseEndTime = System.currentTimeMillis() + 3000L;
        invalidateCache();
    }

    public static void triggerRejection(SealBox box) {
        long expire = System.currentTimeMillis() + REJECTION_DURATION_MS;
        if (box.rejectDiagnostic().isPresent()) {
            BlockPos ctrl = box.controllerPos().immutable();
            for (BlockPos p : box.rejectDiagnostic().get().positions()) {
                REJECTION_MARKERS.put(p.immutable(), new MarkerEntry(ctrl, expire));
            }
        }
    }

    public static void handleRejectionMarkers(BlockPos controllerPos, List<BlockPos> positions) {
        BlockPos ctrl = controllerPos.immutable();
        REJECTION_MARKERS.entrySet().removeIf(entry -> ctrl.equals(entry.getValue().controllerPos()));
        if (positions != null && !positions.isEmpty()) {
            long expire = System.currentTimeMillis() + REJECTION_DURATION_MS;
            for (BlockPos pos : positions) {
                REJECTION_MARKERS.put(pos.immutable(), new MarkerEntry(ctrl, expire));
            }
        }
    }

    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        Level level = mc.level;
        Player player = mc.player;
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);

        long now = System.currentTimeMillis();

        // 1. Active 12-second see-through pulsing red boxes around rejection violation coordinates
        renderRejectionMarkers(event, poseStack, level, now);

        // 2. Throttled in-hand holographic preview & 3s inspect pulse
        boolean isHoldingFFBlock = isHoldingFreezeFactoryBlock(player);
        boolean isHoldingWrench = isHoldingWrench(player);
        boolean isPulseActive = pulsedController != null && now < pulseEndTime;

        if (isHoldingFFBlock || isPulseActive) {
            renderHolographicPreview(event, poseStack, level, player);
        }

        // 3. Holding Seal Diagnostic Wrench: highlight silent L1/L2/exempt nodes nearby
        if (isHoldingWrench) {
            renderSilentOverlay(event, poseStack, level, player);
        }

        // 4. CR-5 3D Block Ghost previews (Packaged Factory, Blueprint, Assembler)
        render3DBlockGhosts(mc, event, poseStack, level, player);

        poseStack.popPose();
    }

    private static void render3DBlockGhosts(
            Minecraft mc,
            SubmitCustomGeometryEvent event,
            PoseStack poseStack,
            Level level,
            Player player) {
        GhostBatch batch = new GhostBatch();
        BlockStateModelSet models = mc.getModelManager().getBlockStateModelSet();
        RandomSource random = RandomSource.createThreadLocalInstance(0L);
        List<BlockStateModelPart> parts = new ArrayList<>();

        ItemStack boxedFactory = findHeldBoxedFactory(player);
        if (!boxedFactory.isEmpty() && mc.hitResult instanceof BlockHitResult bhr
                && bhr.getType() == HitResult.Type.BLOCK) {
            renderPackagedFactoryGhost(event, poseStack, level, player, boxedFactory, bhr, batch, models, random, parts);
        }

        ItemStack blueprintStack = findHeldImprintedBlueprint(player);
        if (!blueprintStack.isEmpty()) {
            renderBlueprintGhost(mc, event, poseStack, level, player, blueprintStack, batch, models, random, parts);
        }

        renderAssemblerGhosts(event, poseStack, level, player, batch, models, random, parts);

        if (batch.isEmpty()) {
            return;
        }

        if (!batch.quads.isEmpty()) {
            event.getSubmitNodeCollector().submitCustomGeometry(
                    poseStack,
                    RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS),
                    (pose, buffer) -> {
                        PoseStack localPose = new PoseStack();
                        localPose.last().set(pose);
                        QuadInstance instance = new QuadInstance();
                        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
                        instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
                        for (GhostQuad gq : batch.quads) {
                            localPose.pushPose();
                            localPose.translate(gq.x() + 0.5f, gq.y() + 0.5f, gq.z() + 0.5f);
                            localPose.scale(gq.scale(), gq.scale(), gq.scale());
                            localPose.translate(-0.5f, -0.5f, -0.5f);
                            instance.setColor(gq.argb());
                            buffer.putBakedQuad(localPose.last(), gq.quad(), instance);
                            localPose.popPose();
                        }
                    });
        }

        if (!batch.fallbackBoxes.isEmpty()) {
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, buffer) -> {
                        for (FallbackBox fb : batch.fallbackBoxes) {
                            renderBoxFilled(pose, buffer, fb.aabb(), fb.argb());
                        }
                    });
        }

        for (AABB redBox : batch.redOutlines) {
            event.getSubmitNodeCollector().submitShapeOutline(
                    poseStack, Shapes.create(redBox), RenderTypes.lines(), WIRE_INVALID, 2.2f, false);
        }
    }

    private static void renderPackagedFactoryGhost(
            SubmitCustomGeometryEvent event,
            PoseStack poseStack,
            Level level,
            Player player,
            ItemStack stack,
            BlockHitResult bhr,
            GhostBatch batch,
            BlockStateModelSet models,
            RandomSource random,
            List<BlockStateModelPart> parts) {
        PackagedFactoryData data = PackagedFactoryItem.getFactoryData(stack);
        if (data == null) {
            return;
        }
        BlockPos worldMin = PackagedFactoryService.resolveDeployOrigin(level, bhr.getBlockPos(), bhr.getDirection());
        Rotation rotation = PackagedFactoryService.resolveDeployRotation(stack, player.getDirection());
        PackagedFactoryService.DeployPlan plan = PackagedFactoryService.planDeploy(worldMin, rotation, data);

        renderSafeChunkBoundary(event, poseStack, level, ChunkPos.containing(worldMin), worldMin.getY());

        boolean allValid = collectDeployValidationGhost(
                level,
                plan.candidateBox(),
                data.size(),
                data.palette(),
                data::stateAt,
                data.inputPortFacing(),
                data.outputPortFacing(),
                rotation,
                worldMin,
                GHOST_CYAN,
                false,
                batch,
                models,
                random,
                parts);

        AABB previewAABB = plan.candidateBox().toWorldAABB().inflate(0.015);
        event.getSubmitNodeCollector().submitShapeOutline(
                poseStack, Shapes.create(previewAABB), RenderTypes.lines(),
                allValid ? WIRE_VALID : WIRE_INVALID, 2.0f, false);
        renderDirectionalArrow(event, poseStack, plan.candidateBox().inputPortPos(),
                rotation.rotate(data.inputPortFacing()), 0xFF00D8FF);
        renderDirectionalArrow(event, poseStack, plan.candidateBox().outputPortPos(),
                rotation.rotate(data.outputPortFacing()), 0xFFFF9500);
    }

    private static void renderBlueprintGhost(
            Minecraft mc,
            SubmitCustomGeometryEvent event,
            PoseStack poseStack,
            Level level,
            Player player,
            ItemStack stack,
            GhostBatch batch,
            BlockStateModelSet models,
            RandomSource random,
            List<BlockStateModelPart> parts) {
        FactoryBlueprintData data = BlueprintItem.resolveData(stack);
        if (data == null) {
            return;
        }
        BlockPos ctrlPos = findTargetUnsealedController(mc, level, player);
        if (ctrlPos == null) {
            return;
        }

        Rotation rotation;
        if (stack.has(FFRegistry.PREVIEW_ROTATION.get())) {
            rotation = PackagedFactoryItem.getRotation(stack);
        } else {
            rotation = pickBestBlueprintRotation(level, ctrlPos, data);
        }

        BlockPos size = data.size();
        BlockPos rotController = FactoryBlueprintData.rotateOffset(data.controllerOffset(), size, rotation);
        BlockPos worldMin = ctrlPos.subtract(rotController);
        BlockPos rotSize = FactoryBlueprintData.rotatedSize(size, rotation);
        BlockPos worldMax = worldMin.offset(rotSize.getX() - 1, rotSize.getY() - 1, rotSize.getZ() - 1);
        BlockPos inPos = worldMin.offset(FactoryBlueprintData.rotateOffset(data.inputPortOffset(), size, rotation));
        BlockPos outPos = worldMin.offset(FactoryBlueprintData.rotateOffset(data.outputPortOffset(), size, rotation));

        renderSafeChunkBoundary(event, poseStack, level, ChunkPos.containing(ctrlPos), ctrlPos.getY());

        int missing = 0;
        int conflicting = 0;

        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    BlockState canonical = BlueprintService.normalizeBlueprintState(data.stateAt(x, y, z));
                    BlockPos worldPos = worldMin.offset(
                            FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rotation));
                    BlockState expected = rotation == Rotation.NONE
                            ? canonical
                            : canonical.rotate(level, worldPos, rotation);
                    if (worldPos.equals(inPos) && expected.hasProperty(PortBlock.FACING)) {
                        expected = expected.setValue(PortBlock.FACING, rotation.rotate(data.inputPortFacing()));
                    } else if (worldPos.equals(outPos) && expected.hasProperty(PortBlock.FACING)) {
                        expected = expected.setValue(PortBlock.FACING, rotation.rotate(data.outputPortFacing()));
                    }

                    BlockState worldState = level.getBlockState(worldPos);
                    boolean matches;
                    if (canonical.isAir()) {
                        matches = worldState.isAir();
                    } else {
                        BlockState rotatedBack = rotation == Rotation.NONE
                                ? worldState
                                : worldState.rotate(level, worldPos, rotation.getInverse());
                        matches = BlueprintService.normalizeBlueprintState(rotatedBack).equals(canonical);
                    }

                    if (matches) {
                        continue;
                    }
                    if (worldState.isAir()) {
                        missing++;
                        batch.addCell(level, models, random, parts, worldPos, expected, GHOST_CYAN, 0.998f, false);
                    } else {
                        conflicting++;
                        batch.addCell(level, models, random, parts, worldPos, expected, GHOST_RED, 1.003f, true);
                    }
                }
            }
        }

        AABB boxAABB = new AABB(worldMin.getX(), worldMin.getY(), worldMin.getZ(),
                worldMax.getX() + 1, worldMax.getY() + 1, worldMax.getZ() + 1).inflate(0.015);
        int boxColor = conflicting > 0 ? WIRE_INVALID : (missing == 0 ? WIRE_VALID : WIRE_PENDING);
        event.getSubmitNodeCollector().submitShapeOutline(
                poseStack, Shapes.create(boxAABB), RenderTypes.lines(), boxColor, 2.0f, false);
        renderDirectionalArrow(event, poseStack, inPos, rotation.rotate(data.inputPortFacing()), 0xFF00D8FF);
        renderDirectionalArrow(event, poseStack, outPos, rotation.rotate(data.outputPortFacing()), 0xFFFF9500);
    }

    private static void renderAssemblerGhosts(
            SubmitCustomGeometryEvent event,
            PoseStack poseStack,
            Level level,
            Player player,
            GhostBatch batch,
            BlockStateModelSet models,
            RandomSource random,
            List<BlockStateModelPart> parts) {
        List<BlockPos> assemblers = ClientAssemblerView.positionsNear(
                level.dimension(), player.blockPosition(), ASSEMBLER_PREVIEW_RADIUS);
        if (assemblers.isEmpty()) {
            return;
        }
        for (BlockPos pos : assemblers) {
            if (!(level.getBlockEntity(pos) instanceof AssemblerBlockEntity asm) || !asm.hasBlueprint()) {
                continue;
            }
            FactoryBlueprintData data = BlueprintItem.resolveData(asm.getBlueprintStack());
            if (data == null) {
                continue;
            }
            Direction facing = asm.getBlockState().hasProperty(AssemblerBlock.FACING)
                    ? asm.getBlockState().getValue(AssemblerBlock.FACING)
                    : Direction.NORTH;
            AssemblerBlockEntity.PlacementPlan placement =
                    AssemblerBlockEntity.computePlacement(pos, facing, data);
            boolean softPreview = asm.getMode() == AssemblerBlockEntity.Mode.BOX_OUTPUT;
            int validTint = softPreview ? GHOST_SOFT_CYAN : (asm.isBomReady() ? GHOST_EMERALD : GHOST_CYAN);

            boolean allValid = collectDeployValidationGhost(
                    level,
                    placement.candidateBox(),
                    data.size(),
                    data.palette(),
                    data::stateAt,
                    data.inputPortFacing(),
                    data.outputPortFacing(),
                    placement.rotation(),
                    placement.worldMin(),
                    validTint,
                    softPreview,
                    batch,
                    models,
                    random,
                    parts);

            AABB boxAABB = placement.candidateBox().toWorldAABB().inflate(0.015);
            int outlineColor = softPreview ? WIRE_SOFT : (allValid ? WIRE_VALID : WIRE_INVALID);
            event.getSubmitNodeCollector().submitShapeOutline(
                    poseStack, Shapes.create(boxAABB), RenderTypes.lines(), outlineColor, 1.8f, false);
        }
    }

    @FunctionalInterface
    private interface CellStateLookup {
        BlockState at(int x, int y, int z);
    }

    private static boolean collectDeployValidationGhost(
            Level level,
            SealBox candidateBox,
            BlockPos size,
            List<BlockState> palette,
            CellStateLookup stateLookup,
            Direction inputFacing,
            Direction outputFacing,
            Rotation rotation,
            BlockPos worldMin,
            int validTint,
            boolean softPreview,
            GhostBatch batch,
            BlockStateModelSet models,
            RandomSource random,
            List<BlockStateModelPart> parts) {
        int baseChunkX = worldMin.getX() >> 4;
        int baseChunkZ = worldMin.getZ() >> 4;
        boolean singleChunkAndSize = candidateBox.isSingleChunk() && candidateBox.isWithinMaxEdge();

        List<SealBox> overlappingBoxes = new ArrayList<>();
        for (SealBox other : ClientSealView.allBoxes(level.dimension())) {
            if (other.intersects(candidateBox)) {
                overlappingBoxes.add(other);
            }
        }
        List<Entity> nonPlayers = softPreview
                ? List.of()
                : level.getEntitiesOfClass(Entity.class, candidateBox.toWorldAABB(),
                        e -> !(e instanceof Player) && !e.isRemoved());
        boolean anyBlacklist = false;
        for (BlockState s : palette) {
            if (s.is(FFRegistry.SEAL_BLACKLIST)) {
                anyBlacklist = true;
                break;
            }
        }

        boolean allValid = singleChunkAndSize
                && level.isInWorldBounds(candidateBox.minPos())
                && level.isInWorldBounds(candidateBox.maxPos())
                && overlappingBoxes.isEmpty()
                && nonPlayers.isEmpty()
                && !anyBlacklist;

        for (int y = 0; y < size.getY(); y++) {
            for (int z = 0; z < size.getZ(); z++) {
                for (int x = 0; x < size.getX(); x++) {
                    BlockState canonical = stateLookup.at(x, y, z);
                    BlockPos targetPos = worldMin.offset(
                            FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rotation));
                    BlockState placed = rotation == Rotation.NONE
                            ? canonical
                            : canonical.rotate(level, targetPos, rotation);
                    if (targetPos.equals(candidateBox.inputPortPos()) && placed.hasProperty(PortBlock.FACING)) {
                        placed = placed.setValue(PortBlock.FACING, rotation.rotate(inputFacing));
                    } else if (targetPos.equals(candidateBox.outputPortPos()) && placed.hasProperty(PortBlock.FACING)) {
                        placed = placed.setValue(PortBlock.FACING, rotation.rotate(outputFacing));
                    }

                    if (softPreview) {
                        if (!canonical.isAir()) {
                            batch.addCell(level, models, random, parts, targetPos, placed, validTint, 0.998f, false);
                        }
                        continue;
                    }

                    boolean crossChunk = (targetPos.getX() >> 4) != baseChunkX
                            || (targetPos.getZ() >> 4) != baseChunkZ
                            || !candidateBox.isWithinMaxEdge();
                    boolean outOfBounds = !level.isInWorldBounds(targetPos);
                    BlockState existing = level.getBlockState(targetPos);
                    boolean blocked = !existing.isAir() && !existing.canBeReplaced();
                    boolean blacklisted = canonical.is(FFRegistry.SEAL_BLACKLIST);
                    boolean overlap = false;
                    for (SealBox other : overlappingBoxes) {
                        if (other.contains(targetPos)) {
                            overlap = true;
                            break;
                        }
                    }
                    boolean entityHere = false;
                    if (!nonPlayers.isEmpty()) {
                        AABB cellAabb = new AABB(targetPos);
                        for (Entity e : nonPlayers) {
                            if (e.getBoundingBox().intersects(cellAabb)) {
                                entityHere = true;
                                break;
                            }
                        }
                    }

                    boolean cellInvalid = crossChunk || outOfBounds || blocked || blacklisted || overlap || entityHere;
                    if (cellInvalid) {
                        allValid = false;
                        batch.addCell(level, models, random, parts, targetPos, placed, GHOST_RED, 1.003f, true);
                    } else if (!canonical.isAir()) {
                        batch.addCell(level, models, random, parts, targetPos, placed, validTint, 0.998f, false);
                    }
                }
            }
        }
        return allValid;
    }

    private static @Nullable BlockPos findTargetUnsealedController(Minecraft mc, Level level, Player player) {
        if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = bhr.getBlockPos();
            if (isUnsealedController(level, hitPos)) {
                return hitPos.immutable();
            }
        }
        BlockPos origin = player.blockPosition();
        int minY = Math.max(level.getMinY(), origin.getY() - BLUEPRINT_CONTROLLER_SCAN_RADIUS);
        int maxY = Math.min(level.getMaxY(), origin.getY() + BLUEPRINT_CONTROLLER_SCAN_RADIUS);
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -BLUEPRINT_CONTROLLER_SCAN_RADIUS; dx <= BLUEPRINT_CONTROLLER_SCAN_RADIUS; dx++) {
            for (int dz = -BLUEPRINT_CONTROLLER_SCAN_RADIUS; dz <= BLUEPRINT_CONTROLLER_SCAN_RADIUS; dz++) {
                for (int y = minY; y <= maxY; y++) {
                    BlockPos p = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                    if (!isUnsealedController(level, p)) {
                        continue;
                    }
                    double d2 = p.distSqr(origin);
                    if (d2 < bestDistSq) {
                        bestDistSq = d2;
                        best = p.immutable();
                    }
                }
            }
        }
        return best;
    }

    private static boolean isUnsealedController(Level level, BlockPos pos) {
        if (!level.getBlockState(pos).is(FFRegistry.CONTROLLER.get())) {
            return false;
        }
        return ClientSealView.boxAt(level.dimension(), pos)
                .map(box -> !box.state().isIsolated())
                .orElse(true);
    }

    private static Rotation pickBestBlueprintRotation(Level level, BlockPos ctrlPos, FactoryBlueprintData data) {
        BlockPos size = data.size();
        Rotation bestRot = Rotation.NONE;
        int bestMatches = -1;
        for (Rotation rot : Rotation.values()) {
            BlockPos rotController = FactoryBlueprintData.rotateOffset(data.controllerOffset(), size, rot);
            BlockPos worldMin = ctrlPos.subtract(rotController);
            int matches = 0;
            for (int y = 0; y < size.getY(); y++) {
                for (int z = 0; z < size.getZ(); z++) {
                    for (int x = 0; x < size.getX(); x++) {
                        BlockState canonical = BlueprintService.normalizeBlueprintState(data.stateAt(x, y, z));
                        if (canonical.isAir()) {
                            continue;
                        }
                        BlockPos worldPos = worldMin.offset(
                                FactoryBlueprintData.rotateOffset(new BlockPos(x, y, z), size, rot));
                        BlockState worldState = level.getBlockState(worldPos);
                        BlockState rotatedBack = rot == Rotation.NONE
                                ? worldState
                                : worldState.rotate(level, worldPos, rot.getInverse());
                        if (BlueprintService.normalizeBlueprintState(rotatedBack).equals(canonical)) {
                            matches++;
                        }
                    }
                }
            }
            if (matches > bestMatches) {
                bestMatches = matches;
                bestRot = rot;
            }
        }
        return bestRot;
    }

    private static int shadeColor(int argb, @Nullable Direction dir) {
        float shade = switch (dir) {
            case DOWN -> 0.65f;
            case NORTH, SOUTH -> 0.88f;
            case EAST, WEST -> 0.76f;
            case null, default -> 1.0f;
        };
        int a = ARGB.alpha(argb);
        int r = (int) (ARGB.red(argb) * shade);
        int g = (int) (ARGB.green(argb) * shade);
        int b = (int) (ARGB.blue(argb) * shade);
        return ARGB.color(a, r, g, b);
    }

    private static ItemStack findHeldBoxedFactory(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof PackagedFactoryItem && PackagedFactoryItem.isBoxed(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof PackagedFactoryItem && PackagedFactoryItem.isBoxed(off)) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack findHeldImprintedBlueprint(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof BlueprintItem && BlueprintItem.isImprinted(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof BlueprintItem && BlueprintItem.isImprinted(off)) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    private static void renderSafeChunkBoundary(
            SubmitCustomGeometryEvent event,
            PoseStack poseStack,
            Level level,
            ChunkPos chunkPos,
            int centerY) {
        int minY = Math.max(level.getMinY(), centerY - 16);
        int maxY = Math.min(level.getMaxY(), centerY + 16);
        AABB chunkAABB = new AABB(chunkPos.getMinBlockX(), minY, chunkPos.getMinBlockZ(),
                chunkPos.getMaxBlockX() + 1, maxY, chunkPos.getMaxBlockZ() + 1);
        event.getSubmitNodeCollector().submitShapeOutline(
                poseStack, Shapes.create(chunkAABB), RenderTypes.lines(), 0x6000E5FF, 1.5f, false);
    }

    private static void renderRejectionMarkers(SubmitCustomGeometryEvent event, PoseStack poseStack, Level level, long now) {
        REJECTION_MARKERS.entrySet().removeIf(entry -> now > entry.getValue().expireMs());
        if (REJECTION_MARKERS.isEmpty()) {
            return;
        }

        float gameTime = level.getGameTime();
        float pulse = 0.25f + 0.25f * (float) Math.sin(gameTime * 0.4);
        int fillColor = ARGB.color((int) (pulse * 255), 255, 34, 34);
        int wireColor = WIRE_INVALID;

        for (BlockPos pos : REJECTION_MARKERS.keySet()) {
            AABB aabb = new AABB(pos).inflate(0.02);
            event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(aabb), RenderTypes.lines(), wireColor, 2.5f, false);
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, buffer) -> renderBoxFilled(pose, buffer, aabb, fillColor));
        }
    }

    private static void renderHolographicPreview(SubmitCustomGeometryEvent event, PoseStack poseStack, Level level, Player player) {
        BlockPos playerPos = player.blockPosition();
        ChunkPos chunkPos = ChunkPos.containing(playerPos);

        // Safe Chunk Boundary: 0x6000E5FF semi-transparent cyan lines
        renderSafeChunkBoundary(event, poseStack, level, chunkPos, playerPos.getY());

        CachedCandidate candidate = getOrRefreshCandidate(level, playerPos, chunkPos);
        if (candidate == null) {
            return;
        }

        int boxColor = candidate.valid() ? WIRE_VALID : WIRE_INVALID;
        AABB previewAABB = candidate.box().toWorldAABB().inflate(0.015);
        event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(previewAABB), RenderTypes.lines(), boxColor, 2.0f, false);

        if (candidate.inDir() != null) {
            renderDirectionalArrow(event, poseStack, candidate.inputPos(), candidate.inDir(), 0xFF00D8FF);
        }
        if (candidate.outDir() != null) {
            renderDirectionalArrow(event, poseStack, candidate.outputPos(), candidate.outDir(), 0xFFFF9500);
        }
    }

    private static @Nullable CachedCandidate getOrRefreshCandidate(Level level, BlockPos playerPos, ChunkPos chunkPos) {
        long gt = level.getGameTime();
        boolean stale = gt - lastScanGameTime >= 10L
                || gt < lastScanGameTime
                || !chunkPos.equals(lastScanChunk)
                || Math.abs(playerPos.getY() - lastScanY) >= 2;
        if (!stale) {
            return cachedCandidate;
        }

        lastScanGameTime = gt;
        lastScanChunk = chunkPos;
        lastScanY = playerPos.getY();

        List<BlockPos> controllers = new ArrayList<>();
        List<BlockPos> inputs = new ArrayList<>();
        List<BlockPos> outputs = new ArrayList<>();

        int scanMinY = Math.max(level.getMinY(), playerPos.getY() - 15);
        int scanMaxY = Math.min(level.getMaxY(), playerPos.getY() + 15);

        for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
            for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
                for (int y = scanMinY; y <= scanMaxY; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (s.is(FFRegistry.CONTROLLER.get())) {
                        controllers.add(p);
                    } else if (s.is(FFRegistry.INPUT_PORT.get())) {
                        inputs.add(p);
                    } else if (s.is(FFRegistry.OUTPUT_PORT.get())) {
                        outputs.add(p);
                    }
                }
            }
        }

        if (controllers.size() == 1 && inputs.size() == 1 && outputs.size() == 1) {
            BlockPos ctrl = controllers.get(0);
            BlockPos in = inputs.get(0);
            BlockPos out = outputs.get(0);
            SealBox box = BoxValidation.computeEnvelope(level, ctrl, in, out);
            boolean valid = box.isWithinMaxEdge() && box.isSingleChunk()
                    && box.isOnSurface(ctrl) && box.isOnSurface(in) && box.isOnSurface(out);
            BlockState inState = level.getBlockState(in);
            BlockState outState = level.getBlockState(out);
            Direction inDir = inState.hasProperty(PortBlock.FACING) ? inState.getValue(PortBlock.FACING) : null;
            Direction outDir = outState.hasProperty(PortBlock.FACING) ? outState.getValue(PortBlock.FACING) : null;
            cachedCandidate = new CachedCandidate(box, valid, in, inDir, out, outDir);
        } else {
            cachedCandidate = null;
        }
        return cachedCandidate;
    }

    /** True 3D directional arrow pointing into the box from the port's center. */
    private static void renderDirectionalArrow(SubmitCustomGeometryEvent event, PoseStack poseStack, BlockPos pos,
            Direction dir, int color) {
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 forward = new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        Vec3 start = center.add(forward.scale(0.54));
        Vec3 tip = center.add(forward.scale(1.18));

        Vec3 orthoA = Math.abs(forward.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = forward.cross(orthoA).normalize().scale(0.22);
        Vec3 v = forward.cross(u).normalize().scale(0.22);
        Vec3 barbBase = tip.subtract(forward.scale(0.26));

        event.getSubmitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
            line(pose, buffer, start, tip, color);
            line(pose, buffer, tip, barbBase.add(u), color);
            line(pose, buffer, tip, barbBase.subtract(u), color);
            line(pose, buffer, tip, barbBase.add(v), color);
            line(pose, buffer, tip, barbBase.subtract(v), color);
        });
    }

    private static void renderSilentOverlay(SubmitCustomGeometryEvent event, PoseStack poseStack, Level level, Player player) {
        List<SilentNodeInfo> nodes = ClientSilentView.allNodesNear(level.dimension(),
                ChunkPos.containing(player.blockPosition()), 2);
        if (nodes.isEmpty()) {
            return;
        }
        float pulse = 0.5f + 0.5f * (float) Math.sin(level.getGameTime() * 0.25);
        for (SilentNodeInfo node : nodes) {
            AABB aabb = new AABB(node.pos()).inflate(0.012);
            int wire;
            int fill;
            if (node.mode() == SilentMode.L1_IDLE_SLEEP) {
                wire = 0xCC4FC3F7;
                fill = ARGB.color(45, 79, 195, 247);
            } else if (node.mode() == SilentMode.L2_ACTIVE_VIRTUAL) {
                wire = 0xEE00E676;
                fill = ARGB.color(35 + (int) (45 * pulse), 0, 230, 118);
            } else {
                wire = 0xCCFFB300;
                fill = ARGB.color(45, 255, 179, 0);
            }
            event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(aabb), RenderTypes.lines(), wire, 1.8f, false);
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, buffer) -> renderBoxFilled(pose, buffer, aabb, fill));
        }
    }

    private static void line(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, int color) {
        float dx = (float) (b.x - a.x);
        float dy = (float) (b.y - a.y);
        float dz = (float) (b.z - a.z);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = len > 1e-5f ? dx / len : 0f;
        float ny = len > 1e-5f ? dy / len : 1f;
        float nz = len > 1e-5f ? dz / len : 0f;
        buffer.addVertex(pose, (float) a.x, (float) a.y, (float) a.z)
                .setColor(color)
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(3.0f);
        buffer.addVertex(pose, (float) b.x, (float) b.y, (float) b.z)
                .setColor(color)
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(3.0f);
    }

    private static boolean isHoldingFreezeFactoryBlock(Player player) {
        return isFFBlockItem(player.getMainHandItem()) || isFFBlockItem(player.getOffhandItem());
    }

    private static boolean isFFBlockItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(FFRegistry.CONTROLLER.get().asItem())
                || stack.is(FFRegistry.INPUT_PORT.get().asItem())
                || stack.is(FFRegistry.OUTPUT_PORT.get().asItem());
    }

    private static boolean isHoldingWrench(Player player) {
        return player.getMainHandItem().is(FFRegistry.SEAL_WRENCH.get())
                || player.getOffhandItem().is(FFRegistry.SEAL_WRENCH.get());
    }

    private static void renderBoxFilled(PoseStack.Pose pose, VertexConsumer buffer, AABB bb, int color) {
        float x0 = (float) bb.minX, y0 = (float) bb.minY, z0 = (float) bb.minZ;
        float x1 = (float) bb.maxX, y1 = (float) bb.maxY, z1 = (float) bb.maxZ;
        // -X / +X
        buffer.addVertex(pose, x0, y0, z1).setColor(color);
        buffer.addVertex(pose, x0, y1, z1).setColor(color);
        buffer.addVertex(pose, x0, y1, z0).setColor(color);
        buffer.addVertex(pose, x0, y0, z0).setColor(color);

        buffer.addVertex(pose, x1, y0, z0).setColor(color);
        buffer.addVertex(pose, x1, y1, z0).setColor(color);
        buffer.addVertex(pose, x1, y1, z1).setColor(color);
        buffer.addVertex(pose, x1, y0, z1).setColor(color);

        // -Y / +Y
        buffer.addVertex(pose, x0, y0, z0).setColor(color);
        buffer.addVertex(pose, x1, y0, z0).setColor(color);
        buffer.addVertex(pose, x1, y0, z1).setColor(color);
        buffer.addVertex(pose, x0, y0, z1).setColor(color);

        buffer.addVertex(pose, x0, y1, z1).setColor(color);
        buffer.addVertex(pose, x1, y1, z1).setColor(color);
        buffer.addVertex(pose, x1, y1, z0).setColor(color);
        buffer.addVertex(pose, x0, y1, z0).setColor(color);

        // -Z / +Z
        buffer.addVertex(pose, x1, y0, z0).setColor(color);
        buffer.addVertex(pose, x0, y0, z0).setColor(color);
        buffer.addVertex(pose, x0, y1, z0).setColor(color);
        buffer.addVertex(pose, x1, y1, z0).setColor(color);

        buffer.addVertex(pose, x0, y0, z1).setColor(color);
        buffer.addVertex(pose, x1, y0, z1).setColor(color);
        buffer.addVertex(pose, x1, y1, z1).setColor(color);
        buffer.addVertex(pose, x0, y1, z1).setColor(color);
    }
}
