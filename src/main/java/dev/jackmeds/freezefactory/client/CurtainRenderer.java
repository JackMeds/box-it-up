package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Box It Up (BIU) controller recessed emissive core, laser sampling scanner, and 6 selectable seal visual styles
 * (PLAN §2.6.3, CR-2, CR-3, CR-4).
 */
public class CurtainRenderer implements BlockEntityRenderer<ControllerBlockEntity, CurtainRenderState> {
    static final float EXPAND = 0.01f;
    private static final long SEAL_ANIM_MS = 850L;
    private static final long UNSEAL_ANIM_MS = 650L;

    private static final Identifier CONTROLLER_CORE_TEXTURE =
            Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "textures/block/controller_core.png");
    private static final Identifier ARMORED_CTM_TEXTURE =
            Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "textures/block/armored_ctm.png");
    private static final Identifier FROST_CTM_TEXTURE =
            Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "textures/block/frost_ctm.png");
    private static final Identifier BARRIER_FIELD_TEXTURE =
            Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "textures/block/barrier_field.png");

    private record UnsealAnim(SealBox box, long startMs) {
    }

    private record CachedMono(
            BlockPos minPos,
            BlockPos maxPos,
            BlockPos inPos,
            BlockPos outPos,
            int atlasGen,
            List<CurtainRenderState.MonoQuad> quads) {
    }

    private static final Map<BlockPos, Long> SEAL_START_TIMES = new ConcurrentHashMap<>();
    private static final Map<BlockPos, UnsealAnim> UNSEAL_ANIMS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, CachedMono> MONO_CACHE = new ConcurrentHashMap<>();

    static void invalidateAllCaches() {
        MONO_CACHE.clear();
    }

    static void initListeners() {
        ClientSealView.addListener((dim, chunk, before, after) -> {
            for (SealBox prev : before) {
                MONO_CACHE.remove(prev.controllerPos());
                if (prev.state() != SealState.SEALED) {
                    continue;
                }
                SealBox matched = null;
                for (SealBox next : after) {
                    if (next.controllerPos().equals(prev.controllerPos())) {
                        matched = next;
                        break;
                    }
                }
                if (matched == null || matched.state() != SealState.SEALED) {
                    if (prev.displayStyle() == SealDisplayStyle.ARMORED_CTM
                            || prev.displayStyle() == SealDisplayStyle.FROST_SHELL
                            || prev.displayStyle() == SealDisplayStyle.BARRIER_FORCEFIELD
                            || prev.displayStyle() == SealDisplayStyle.GLINT_OVERLAY) {
                        UNSEAL_ANIMS.put(prev.controllerPos(), new UnsealAnim(prev, System.currentTimeMillis()));
                    }
                    SEAL_START_TIMES.remove(prev.controllerPos());
                }
            }
            for (SealBox next : after) {
                MONO_CACHE.remove(next.controllerPos());
            }
        });
    }

    @Override
    public CurtainRenderState createRenderState() {
        return new CurtainRenderState();
    }

    @Override
    public void extractRenderState(ControllerBlockEntity blockEntity, CurtainRenderState state, float partialTicks,
            Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        BlockPos origin = blockEntity.getBlockPos();
        Optional<SealBox> boxOpt = findBox(blockEntity);

        Level level = blockEntity.getLevel();
        state.gameTime = level != null ? level.getGameTime() : 0;
        state.partialTicks = partialTicks;

        if (boxOpt.isPresent()) {
            SealBox box = boxOpt.get();
            state.hasBox = true;
            state.state = box.state();
            state.displayStyle = box.displayStyle();
            state.sealed = box.state() == SealState.SEALED;
            state.samplingProgressPermille = box.samplingProgressPermille();
            fillGeometry(state, box, origin);

            if (state.sealed) {
                UNSEAL_ANIMS.remove(origin);
                long now = System.currentTimeMillis();
                long start = SEAL_START_TIMES.computeIfAbsent(origin, k -> now);
                long elapsed = now - start;
                state.transitionProgress = elapsed >= SEAL_ANIM_MS ? 1.0f : (float) elapsed / (float) SEAL_ANIM_MS;
                state.renderCurtain = true;
                if (box.displayStyle() == SealDisplayStyle.MONOCHROME && level != null && MonochromeBlockAtlas.isReady()) {
                    state.monoQuads = getOrBuildMonoQuads(level, box, origin);
                } else {
                    state.monoQuads = List.of();
                }
            } else {
                SEAL_START_TIMES.remove(origin);
                MONO_CACHE.remove(origin);
                state.monoQuads = List.of();
                state.renderCurtain = checkUnsealAnim(origin, state);
            }
            return;
        }

        state.hasBox = false;
        state.state = blockEntity.getLastState();
        state.displayStyle = SealDisplayStyle.MONOCHROME;
        state.sealed = false;
        state.monoQuads = List.of();
        SEAL_START_TIMES.remove(origin);
        MONO_CACHE.remove(origin);
        state.renderCurtain = checkUnsealAnim(origin, state);
    }

    private static boolean checkUnsealAnim(BlockPos origin, CurtainRenderState state) {
        UnsealAnim anim = UNSEAL_ANIMS.get(origin);
        if (anim == null) {
            state.transitionProgress = 0.0f;
            return false;
        }
        long elapsed = System.currentTimeMillis() - anim.startMs();
        if (elapsed >= UNSEAL_ANIM_MS) {
            UNSEAL_ANIMS.remove(origin);
            state.transitionProgress = 0.0f;
            return false;
        }
        fillGeometry(state, anim.box(), origin);
        state.displayStyle = anim.box().displayStyle();
        state.transitionProgress = 1.0f - (float) elapsed / (float) UNSEAL_ANIM_MS;
        return true;
    }

    private static void fillGeometry(CurtainRenderState state, SealBox box, BlockPos origin) {
        AABB rel = box.toWorldAABB().move(-origin.getX(), -origin.getY(), -origin.getZ()).inflate(EXPAND);
        state.minX = (float) rel.minX;
        state.minY = (float) rel.minY;
        state.minZ = (float) rel.minZ;
        state.maxX = (float) rel.maxX;
        state.maxY = (float) rel.maxY;
        state.maxZ = (float) rel.maxZ;

        state.relMinX = box.minX() - origin.getX();
        state.relMinY = box.minY() - origin.getY();
        state.relMinZ = box.minZ() - origin.getZ();
        state.relMaxX = box.maxX() - origin.getX();
        state.relMaxY = box.maxY() - origin.getY();
        state.relMaxZ = box.maxZ() - origin.getZ();

        state.ctrlX = 0;
        state.ctrlY = 0;
        state.ctrlZ = 0;

        BlockPos inPos = box.inputPortPos();
        state.inX = inPos.getX() - origin.getX();
        state.inY = inPos.getY() - origin.getY();
        state.inZ = inPos.getZ() - origin.getZ();

        BlockPos outPos = box.outputPortPos();
        state.outX = outPos.getX() - origin.getX();
        state.outY = outPos.getY() - origin.getY();
        state.outZ = outPos.getZ() - origin.getZ();
    }

    // ------------------------------------------------------------------ monochrome mesh builder

    private static List<CurtainRenderState.MonoQuad> getOrBuildMonoQuads(Level level, SealBox box, BlockPos origin) {
        int atlasGen = MonochromeBlockAtlas.generation();
        CachedMono cached = MONO_CACHE.get(origin);
        if (cached != null
                && cached.atlasGen() == atlasGen
                && cached.minPos().equals(box.minPos())
                && cached.maxPos().equals(box.maxPos())
                && cached.inPos().equals(box.inputPortPos())
                && cached.outPos().equals(box.outputPortPos())) {
            return cached.quads();
        }
        List<CurtainRenderState.MonoQuad> built = buildMonoQuads(level, box, origin);
        MONO_CACHE.put(origin.immutable(),
                new CachedMono(box.minPos(), box.maxPos(), box.inputPortPos(), box.outputPortPos(), atlasGen, built));
        return built;
    }

    private static List<CurtainRenderState.MonoQuad> buildMonoQuads(Level level, SealBox box, BlockPos origin) {
        List<CurtainRenderState.MonoQuad> out = new ArrayList<>();
        BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        RandomSource random = RandomSource.createThreadLocalInstance(0L);
        List<BlockStateModelPart> parts = new ArrayList<>();

        for (BlockPos cursor : box.allPositions()) {
            if (!box.isProtectedMember(cursor)) {
                continue;
            }
            BlockState blockState = level.getBlockState(cursor);
            if (blockState.isAir()) {
                continue;
            }
            float ox = cursor.getX() - origin.getX();
            float oy = cursor.getY() - origin.getY();
            float oz = cursor.getZ() - origin.getZ();

            if (blockState.getRenderShape() == RenderShape.INVISIBLE) {
                appendMonochromeChestFallback(level, cursor, ox, oy, oz, out);
                continue;
            }
            if (blockState.getRenderShape() != RenderShape.MODEL) {
                continue;
            }

            BlockStateModel model = models.get(blockState);
            parts.clear();
            random.setSeed(blockState.getSeed(cursor));
            if (level instanceof ClientLevel clientLevel) {
                model.collectParts(clientLevel, cursor, blockState, random, parts);
            } else {
                model.collectParts(random, parts);
            }

            for (BlockStateModelPart part : parts) {
                for (Direction d : Direction.values()) {
                    BlockPos neighborPos = cursor.relative(d);
                    if (level.getBlockState(neighborPos).isSolidRender()) {
                        continue;
                    }
                    int light = LightCoordsUtil.getLightCoords(level, neighborPos);
                    int tint = faceShadeARGB(d);
                    for (BakedQuad quad : part.getQuads(d)) {
                        appendBakedQuad(quad, ox, oy, oz, tint, light, out);
                    }
                }
                int selfLight = LightCoordsUtil.getLightCoords(level, cursor);
                for (BakedQuad quad : part.getQuads(null)) {
                    int tint = faceShadeARGB(quad.direction());
                    appendBakedQuad(quad, ox, oy, oz, tint, selfLight, out);
                }
            }
        }
        return List.copyOf(out);
    }

    private static void appendBakedQuad(BakedQuad quad, float ox, float oy, float oz, int tintArgb, int light,
            List<CurtainRenderState.MonoQuad> out) {
        if (!TextureAtlas.LOCATION_BLOCKS.equals(quad.materialInfo().sprite().atlasLocation())) {
            return;
        }
        Vector3fc p0 = quad.position(0);
        Vector3fc p1 = quad.position(1);
        Vector3fc p2 = quad.position(2);
        Vector3fc p3 = quad.position(3);
        long uv0 = quad.packedUV(0);
        long uv1 = quad.packedUV(1);
        long uv2 = quad.packedUV(2);
        long uv3 = quad.packedUV(3);
        Direction d = quad.direction() != null ? quad.direction() : Direction.UP;
        out.add(new CurtainRenderState.MonoQuad(
                ox + p0.x(), oy + p0.y(), oz + p0.z(), UVPair.unpackU(uv0), UVPair.unpackV(uv0),
                ox + p1.x(), oy + p1.y(), oz + p1.z(), UVPair.unpackU(uv1), UVPair.unpackV(uv1),
                ox + p2.x(), oy + p2.y(), oz + p2.z(), UVPair.unpackU(uv2), UVPair.unpackV(uv2),
                ox + p3.x(), oy + p3.y(), oz + p3.z(), UVPair.unpackU(uv3), UVPair.unpackV(uv3),
                d.getStepX(), d.getStepY(), d.getStepZ(), tintArgb, light));
    }

    private static void appendMonochromeChestFallback(Level level, BlockPos pos, float ox, float oy, float oz,
            List<CurtainRenderState.MonoQuad> out) {
        float x0 = ox + 0.0625f, x1 = ox + 0.9375f;
        float y0 = oy, y1 = oy + 0.875f;
        float z0 = oz + 0.0625f, z1 = oz + 0.9375f;
        float u0 = MonochromeBlockAtlas.oakU0(), u1 = MonochromeBlockAtlas.oakU1();
        float v0 = MonochromeBlockAtlas.oakV0(), v1 = MonochromeBlockAtlas.oakV1();
        int cUp = ARGB.color(255, 225, 232, 240);
        int cNs = ARGB.color(255, 185, 192, 200);
        int cEw = ARGB.color(255, 150, 158, 166);
        int cDn = ARGB.color(255, 125, 132, 140);
        int light = LightCoordsUtil.getLightCoords(level, pos.above());
        // +Y, -Y, -Z, +Z, -X, +X
        out.add(new CurtainRenderState.MonoQuad(x0, y1, z1, u0, v1, x1, y1, z1, u1, v1, x1, y1, z0, u1, v0, x0, y1, z0, u0, v0, 0, 1, 0, cUp, light));
        out.add(new CurtainRenderState.MonoQuad(x0, y0, z0, u0, v1, x1, y0, z0, u1, v1, x1, y0, z1, u1, v0, x0, y0, z1, u0, v0, 0, -1, 0, cDn, light));
        out.add(new CurtainRenderState.MonoQuad(x1, y0, z0, u0, v1, x0, y0, z0, u1, v1, x0, y1, z0, u1, v0, x1, y1, z0, u0, v0, 0, 0, -1, cNs, light));
        out.add(new CurtainRenderState.MonoQuad(x0, y0, z1, u0, v1, x1, y0, z1, u1, v1, x1, y1, z1, u1, v0, x0, y1, z1, u0, v0, 0, 0, 1, cNs, light));
        out.add(new CurtainRenderState.MonoQuad(x0, y0, z1, u0, v1, x0, y0, z0, u1, v1, x0, y1, z0, u1, v0, x0, y1, z1, u0, v0, -1, 0, 0, cEw, light));
        out.add(new CurtainRenderState.MonoQuad(x1, y0, z0, u0, v1, x1, y0, z1, u1, v1, x1, y1, z1, u1, v0, x1, y1, z0, u0, v0, 1, 0, 0, cEw, light));
    }

    private static int faceShadeARGB(@Nullable Direction d) {
        if (d == null || d == Direction.UP) {
            return ARGB.color(255, 255, 255, 255);
        }
        return switch (d) {
            case DOWN -> ARGB.color(255, 138, 144, 152);
            case NORTH, SOUTH -> ARGB.color(255, 208, 214, 222);
            case EAST, WEST -> ARGB.color(255, 174, 180, 190);
            default -> ARGB.color(255, 255, 255, 255);
        };
    }

    // ------------------------------------------------------------------ submit passes

    @Override
    public void submit(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera) {
        // 1. Recessed 3D glowing controller crystal core (4 side viewports + top emitter)
        renderControllerCore(state, poseStack, submitNodeCollector);

        // 2. Sampling progress laser scanning plane (PREWARM / SAMPLING)
        if (state.hasBox && state.state.isProfiling()) {
            renderLaserPlane(state, poseStack, submitNodeCollector);
        }

        // 3. Active seal visual mode (6 selectable styles)
        if (state.renderCurtain) {
            switch (state.displayStyle) {
                case MONOCHROME -> renderMonochromeBox(state, poseStack, submitNodeCollector);
                case ARMORED_CTM -> renderConnectedShell(state, poseStack, submitNodeCollector, ARMORED_CTM_TEXTURE, true);
                case FROST_SHELL -> renderConnectedShell(state, poseStack, submitNodeCollector, FROST_CTM_TEXTURE, false);
                case BARRIER_FORCEFIELD -> renderEnergyBarrier(state, poseStack, submitNodeCollector);
                case GLINT_OVERLAY -> renderEnchantGlintField(state, poseStack, submitNodeCollector);
                case MINIMAL -> renderCornerBrackets(state, poseStack, submitNodeCollector, 0xEE59E6FF);
            }
        }
    }

    private void renderControllerCore(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        int color = switch (state.state) {
            case PREWARM, SAMPLING -> {
                float intensity = 0.65f + 0.35f * (float) Math.sin((state.gameTime + state.partialTicks) * 0.22);
                yield ARGB.color(240, (int) (255 * intensity), (int) (188 * intensity), (int) (45 * intensity));
            }
            case SEALED -> {
                float shimmer = 0.85f + 0.15f * (float) Math.sin((state.gameTime + state.partialTicks) * 0.14);
                yield ARGB.color(245, (int) (95 * shimmer), (int) (232 * shimmer), 255);
            }
            case REJECTED -> {
                float intensity = 0.50f + 0.50f * (float) Math.sin((state.gameTime + state.partialTicks) * 0.50);
                yield ARGB.color(250, (int) (255 * intensity), (int) (42 * intensity), (int) (42 * intensity));
            }
            default -> ARGB.color(145, 110, 145, 175);
        };

        // Sit strictly outside the recessed inner chassis ([0.0625..0.9375]) inside the 3D frame
        float lo = 0.3125f;
        float hi = 0.6875f;
        float inF = 0.0615f;
        float outF = 0.9385f;

        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(CONTROLLER_CORE_TEXTURE),
                (pose, buffer) -> {
                    // +Y top emitter dish
                    emitCoreQuad(pose, buffer, lo, outF, hi, hi, outF, hi, hi, outF, lo, lo, outF, lo, 0, 1, 0, color);
                    // -Z north viewport
                    emitCoreQuad(pose, buffer, hi, lo, inF, lo, lo, inF, lo, hi, inF, hi, hi, inF, 0, 0, -1, color);
                    // +Z south viewport
                    emitCoreQuad(pose, buffer, lo, lo, outF, hi, lo, outF, hi, hi, outF, lo, hi, outF, 0, 0, 1, color);
                    // -X west viewport
                    emitCoreQuad(pose, buffer, inF, lo, hi, inF, lo, lo, inF, hi, lo, inF, hi, hi, -1, 0, 0, color);
                    // +X east viewport
                    emitCoreQuad(pose, buffer, outF, lo, lo, outF, lo, hi, outF, hi, hi, outF, hi, lo, 1, 0, 0, color);
                });
    }

    private void renderLaserPlane(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        AABB boxAABB = new AABB(state.minX, state.minY, state.minZ, state.maxX, state.maxY, state.maxZ);
        int wireColor = state.state == SealState.PREWARM ? 0x80FFAA00 : 0x8000E5FF;
        collector.submitShapeOutline(poseStack, Shapes.create(boxAABB), RenderTypes.lines(), wireColor, 1.2f, false);

        float laserY = state.minY + (state.maxY - state.minY) * (state.samplingProgressPermille / 1000.0f);
        int laserColor = state.state == SealState.PREWARM ? ARGB.color(120, 255, 170, 30) : ARGB.color(120, 0, 220, 255);

        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
            buffer.addVertex(pose, state.minX, laserY, state.minZ).setColor(laserColor);
            buffer.addVertex(pose, state.minX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.maxX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.maxX, laserY, state.minZ).setColor(laserColor);

            buffer.addVertex(pose, state.maxX, laserY, state.minZ).setColor(laserColor);
            buffer.addVertex(pose, state.maxX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.minX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.minX, laserY, state.minZ).setColor(laserColor);
        });
    }

    private void renderMonochromeBox(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (!state.monoQuads.isEmpty() && MonochromeBlockAtlas.isReady()) {
            collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutCull(MonochromeBlockAtlas.MONO_ATLAS_ID),
                    (pose, buffer) -> {
                        for (CurtainRenderState.MonoQuad q : state.monoQuads) {
                            emitMonoVertex(pose, buffer, q.x0(), q.y0(), q.z0(), q.u0(), q.v0(), q.nx(), q.ny(), q.nz(), q.argbColor(), q.lightCoords());
                            emitMonoVertex(pose, buffer, q.x1(), q.y1(), q.z1(), q.u1(), q.v1(), q.nx(), q.ny(), q.nz(), q.argbColor(), q.lightCoords());
                            emitMonoVertex(pose, buffer, q.x2(), q.y2(), q.z2(), q.u2(), q.v2(), q.nx(), q.ny(), q.nz(), q.argbColor(), q.lightCoords());
                            emitMonoVertex(pose, buffer, q.x3(), q.y3(), q.z3(), q.u3(), q.v3(), q.nx(), q.ny(), q.nz(), q.argbColor(), q.lightCoords());
                        }
                    });
        }
        renderCornerBrackets(state, poseStack, collector, 0xCC99E8FF);
    }

    private void renderConnectedShell(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
            Identifier ctmTexture, boolean armored) {
        RenderType type = RenderTypes.entityTranslucent(ctmTexture);
        float prog = Math.clamp(state.transitionProgress, 0.02f, 1.0f);
        int color = armored ? ARGB.color(250, 238, 244, 252) : ARGB.color(255, 255, 255, 255);

        collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            // -X face
            for (int y = state.relMinY; y <= state.relMaxY; y++) {
                float y0 = (y == state.relMinY) ? state.minY : y;
                float y1 = (y == state.relMaxY) ? state.maxY : y + 1.0f;
                float yTop = y0 + (y1 - y0) * prog;
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, state.relMinX, y, z)) continue;
                    float z0 = (z == state.relMinZ) ? state.minZ : z;
                    float z1 = (z == state.relMaxZ) ? state.maxZ : z + 1.0f;
                    emitCtmQuad(pose, buffer, state.minX, y0, z1, state.minX, y0, z0, state.minX, yTop, z0, state.minX, yTop, z1,
                            -1, 0, 0, z == state.relMaxZ, z == state.relMinZ, y == state.relMaxY, y == state.relMinY, 0, prog, color);
                }
            }
            // +X face
            for (int y = state.relMinY; y <= state.relMaxY; y++) {
                float y0 = (y == state.relMinY) ? state.minY : y;
                float y1 = (y == state.relMaxY) ? state.maxY : y + 1.0f;
                float yTop = y0 + (y1 - y0) * prog;
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, state.relMaxX, y, z)) continue;
                    float z0 = (z == state.relMinZ) ? state.minZ : z;
                    float z1 = (z == state.relMaxZ) ? state.maxZ : z + 1.0f;
                    emitCtmQuad(pose, buffer, state.maxX, y0, z0, state.maxX, y0, z1, state.maxX, yTop, z1, state.maxX, yTop, z0,
                            1, 0, 0, z == state.relMinZ, z == state.relMaxZ, y == state.relMaxY, y == state.relMinY, 0, prog, color);
                }
            }
            // -Y face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                float x0 = (x == state.relMinX) ? state.minX : x;
                float x1 = (x == state.relMaxX) ? state.maxX : x + 1.0f;
                float xFill = x0 + (x1 - x0) * prog;
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, x, state.relMinY, z)) continue;
                    float z0 = (z == state.relMinZ) ? state.minZ : z;
                    float z1 = (z == state.relMaxZ) ? state.maxZ : z + 1.0f;
                    emitCtmQuad(pose, buffer, x0, state.minY, z0, xFill, state.minY, z0, xFill, state.minY, z1, x0, state.minY, z1,
                            0, -1, 0, x == state.relMinX, x == state.relMaxX, z == state.relMaxZ, z == state.relMinZ, -1, prog, color);
                }
            }
            // +Y face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                float x0 = (x == state.relMinX) ? state.minX : x;
                float x1 = (x == state.relMaxX) ? state.maxX : x + 1.0f;
                float xFill = x0 + (x1 - x0) * prog;
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, x, state.relMaxY, z)) continue;
                    float z0 = (z == state.relMinZ) ? state.minZ : z;
                    float z1 = (z == state.relMaxZ) ? state.maxZ : z + 1.0f;
                    emitCtmQuad(pose, buffer, x0, state.maxY, z1, xFill, state.maxY, z1, xFill, state.maxY, z0, x0, state.maxY, z0,
                            0, 1, 0, x == state.relMinX, x == state.relMaxX, z == state.relMinZ, z == state.relMaxZ, 1, prog, color);
                }
            }
            // -Z face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                float x0 = (x == state.relMinX) ? state.minX : x;
                float x1 = (x == state.relMaxX) ? state.maxX : x + 1.0f;
                for (int y = state.relMinY; y <= state.relMaxY; y++) {
                    if (isCutout(state, x, y, state.relMinZ)) continue;
                    float y0 = (y == state.relMinY) ? state.minY : y;
                    float y1 = (y == state.relMaxY) ? state.maxY : y + 1.0f;
                    float yTop = y0 + (y1 - y0) * prog;
                    emitCtmQuad(pose, buffer, x1, y0, state.minZ, x0, y0, state.minZ, x0, yTop, state.minZ, x1, yTop, state.minZ,
                            0, 0, -1, x == state.relMaxX, x == state.relMinX, y == state.relMaxY, y == state.relMinY, 0, prog, color);
                }
            }
            // +Z face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                float x0 = (x == state.relMinX) ? state.minX : x;
                float x1 = (x == state.relMaxX) ? state.maxX : x + 1.0f;
                for (int y = state.relMinY; y <= state.relMaxY; y++) {
                    if (isCutout(state, x, y, state.relMaxZ)) continue;
                    float y0 = (y == state.relMinY) ? state.minY : y;
                    float y1 = (y == state.relMaxY) ? state.maxY : y + 1.0f;
                    float yTop = y0 + (y1 - y0) * prog;
                    emitCtmQuad(pose, buffer, x0, y0, state.maxZ, x1, y0, state.maxZ, x1, yTop, state.maxZ, x0, yTop, state.maxZ,
                            0, 0, 1, x == state.relMinX, x == state.relMaxX, y == state.relMaxY, y == state.relMinY, 0, prog, color);
                }
            }
        });
    }

    private void renderEnergyBarrier(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        float scroll = (state.gameTime + state.partialTicks) * 0.012f;
        RenderType veil = RenderTypes.entityTranslucent(BARRIER_FIELD_TEXTURE);
        submitOuterBoxWithCutouts(state, poseStack, collector, veil, ARGB.color(85, 25, 130, 175));
        RenderType swirl = RenderTypes.energySwirl(BARRIER_FIELD_TEXTURE, scroll, scroll * 0.65f);
        submitOuterBoxWithCutouts(state, poseStack, collector, swirl, ARGB.color(220, 115, 240, 255));
        AABB boxAABB = new AABB(state.minX, state.minY, state.minZ, state.maxX, state.maxY, state.maxZ);
        collector.submitShapeOutline(poseStack, Shapes.create(boxAABB), RenderTypes.lines(), 0xCC4FE8FF, 2.0f, false);
    }

    private void renderEnchantGlintField(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        float scroll = (state.gameTime + state.partialTicks) * 0.011f;
        RenderType veil = RenderTypes.entityTranslucent(ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR);
        submitOuterBoxWithCutouts(state, poseStack, collector, veil, ARGB.color(82, 85, 45, 145));
        RenderType glint = RenderTypes.energySwirl(ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR, scroll, scroll * 0.7f);
        submitOuterBoxWithCutouts(state, poseStack, collector, glint, ARGB.color(235, 200, 145, 255));
        AABB boxAABB = new AABB(state.minX, state.minY, state.minZ, state.maxX, state.maxY, state.maxZ);
        collector.submitShapeOutline(poseStack, Shapes.create(boxAABB), RenderTypes.lines(), 0xCCA878FF, 2.0f, false);
    }

    private void renderCornerBrackets(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
            int argb) {
        float x0 = state.minX, y0 = state.minY, z0 = state.minZ;
        float x1 = state.maxX, y1 = state.maxY, z1 = state.maxZ;
        float len = Math.min(0.45f, Math.min(x1 - x0, Math.min(y1 - y0, z1 - z0)) * 0.35f);
        collector.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
            float[] xs = {x0, x1};
            float[] ys = {y0, y1};
            float[] zs = {z0, z1};
            for (float x : xs) {
                float sx = (x == x0) ? len : -len;
                for (float y : ys) {
                    float sy = (y == y0) ? len : -len;
                    for (float z : zs) {
                        float sz = (z == z0) ? len : -len;
                        line(pose, buffer, x, y, z, x + sx, y, z, argb);
                        line(pose, buffer, x, y, z, x, y + sy, z, argb);
                        line(pose, buffer, x, y, z, x, y, z + sz, argb);
                    }
                }
            }
        });
    }

    private static void submitOuterBoxWithCutouts(CurtainRenderState state, PoseStack poseStack,
            SubmitNodeCollector collector, RenderType type, int color) {
        collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            for (int y = state.relMinY; y <= state.relMaxY; y++) {
                float y0 = (y == state.relMinY) ? state.minY : y;
                float y1 = (y == state.relMaxY) ? state.maxY : y + 1.0f;
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    float z0 = (z == state.relMinZ) ? state.minZ : z;
                    float z1 = (z == state.relMaxZ) ? state.maxZ : z + 1.0f;
                    if (!isCutout(state, state.relMinX, y, z)) {
                        quadUv(pose, buffer, state.minX, y0, z1, state.minX, y0, z0, state.minX, y1, z0, state.minX, y1, z1, -1, 0, 0, 0, 1, 0, 1, color);
                    }
                    if (!isCutout(state, state.relMaxX, y, z)) {
                        quadUv(pose, buffer, state.maxX, y0, z0, state.maxX, y0, z1, state.maxX, y1, z1, state.maxX, y1, z0, 1, 0, 0, 0, 1, 0, 1, color);
                    }
                }
            }
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                float x0 = (x == state.relMinX) ? state.minX : x;
                float x1 = (x == state.relMaxX) ? state.maxX : x + 1.0f;
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    float z0 = (z == state.relMinZ) ? state.minZ : z;
                    float z1 = (z == state.relMaxZ) ? state.maxZ : z + 1.0f;
                    if (!isCutout(state, x, state.relMinY, z)) {
                        quadUv(pose, buffer, x0, state.minY, z0, x1, state.minY, z0, x1, state.minY, z1, x0, state.minY, z1, 0, -1, 0, 0, 1, 0, 1, color);
                    }
                    if (!isCutout(state, x, state.relMaxY, z)) {
                        quadUv(pose, buffer, x0, state.maxY, z1, x1, state.maxY, z1, x1, state.maxY, z0, x0, state.maxY, z0, 0, 1, 0, 0, 1, 0, 1, color);
                    }
                }
            }
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                float x0 = (x == state.relMinX) ? state.minX : x;
                float x1 = (x == state.relMaxX) ? state.maxX : x + 1.0f;
                for (int y = state.relMinY; y <= state.relMaxY; y++) {
                    float y0 = (y == state.relMinY) ? state.minY : y;
                    float y1 = (y == state.relMaxY) ? state.maxY : y + 1.0f;
                    if (!isCutout(state, x, y, state.relMinZ)) {
                        quadUv(pose, buffer, x1, y0, state.minZ, x0, y0, state.minZ, x0, y1, state.minZ, x1, y1, state.minZ, 0, 0, -1, 0, 1, 0, 1, color);
                    }
                    if (!isCutout(state, x, y, state.relMaxZ)) {
                        quadUv(pose, buffer, x0, y0, state.maxZ, x1, y0, state.maxZ, x1, y1, state.maxZ, x0, y1, state.maxZ, 0, 0, 1, 0, 1, 0, 1, color);
                    }
                }
            }
        });
    }

    /** Selects the matching tile from the 4x4 connected sprite sheet. */
    private static void emitCtmQuad(PoseStack.Pose pose, VertexConsumer buffer,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz,
            float nx, float ny, float nz,
            boolean leftEdge, boolean rightEdge, boolean topEdge, boolean bottomEdge,
            int yFaceSign, float prog, int color) {
        int tx;
        int ty;
        if (leftEdge && rightEdge && topEdge && bottomEdge) {
            tx = 3; ty = 0;
        } else if (leftEdge && rightEdge && !topEdge && !bottomEdge) {
            tx = 3; ty = 1;
        } else if (topEdge && bottomEdge && !leftEdge && !rightEdge) {
            tx = 3; ty = 2;
        } else if (topEdge && leftEdge) {
            tx = 0; ty = 0;
        } else if (topEdge && rightEdge) {
            tx = 2; ty = 0;
        } else if (bottomEdge && leftEdge) {
            tx = 0; ty = 2;
        } else if (bottomEdge && rightEdge) {
            tx = 2; ty = 2;
        } else if (topEdge) {
            tx = (yFaceSign > 0) ? 1 : 1;
            ty = (yFaceSign > 0) ? 3 : 0;
        } else if (bottomEdge) {
            tx = 1; ty = 2;
        } else if (leftEdge) {
            tx = 0; ty = 1;
        } else if (rightEdge) {
            tx = 2; ty = 1;
        } else {
            tx = yFaceSign > 0 ? 0 : (yFaceSign < 0 ? 2 : 1);
            ty = yFaceSign != 0 ? 3 : 1;
        }
        float u0 = tx * 0.25f;
        float u1 = u0 + 0.25f;
        float v0 = ty * 0.25f;
        float v1 = v0 + 0.25f * prog;
        quadUv(pose, buffer, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx, ny, nz, u0, u1, v0, v1, color);
    }

    private static boolean isCutout(CurtainRenderState s, int x, int y, int z) {
        return (x == s.ctrlX && y == s.ctrlY && z == s.ctrlZ)
                || (x == s.inX && y == s.inY && z == s.inZ)
                || (x == s.outX && y == s.outY && z == s.outZ);
    }

    private static void emitCoreQuad(PoseStack.Pose pose, VertexConsumer buffer,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz,
            float nx, float ny, float nz, int color) {
        quadUv(pose, buffer, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx, ny, nz,
                0.25f, 0.75f, 0.25f, 0.75f, color);
    }

    private static void quadUv(PoseStack.Pose pose, VertexConsumer buffer,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz,
            float nx, float ny, float nz,
            float u0, float u1, float v0, float v1, int color) {
        entityVertex(pose, buffer, ax, ay, az, u0, v1, nx, ny, nz, color, LightCoordsUtil.FULL_BRIGHT);
        entityVertex(pose, buffer, bx, by, bz, u1, v1, nx, ny, nz, color, LightCoordsUtil.FULL_BRIGHT);
        entityVertex(pose, buffer, cx, cy, cz, u1, v0, nx, ny, nz, color, LightCoordsUtil.FULL_BRIGHT);
        entityVertex(pose, buffer, dx, dy, dz, u0, v0, nx, ny, nz, color, LightCoordsUtil.FULL_BRIGHT);
    }

    private static void emitMonoVertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z,
            float u, float v, float nx, float ny, float nz, int color, int light) {
        entityVertex(pose, buffer, x, y, z, u, v, nx, ny, nz, color, light);
    }

    private static void entityVertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z,
            float u, float v, float nx, float ny, float nz, int color, int light) {
        buffer.addVertex(pose, x, y, z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    private static void line(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float z0,
            float x1, float y1, float z1, int color) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = len > 1e-5f ? dx / len : 0f;
        float ny = len > 1e-5f ? dy / len : 1f;
        float nz = len > 1e-5f ? dz / len : 0f;
        buffer.addVertex(pose, x0, y0, z0).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(2.6f);
        buffer.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(2.6f);
    }

    @Override
    public AABB getRenderBoundingBox(ControllerBlockEntity blockEntity) {
        Optional<SealBox> box = findBox(blockEntity);
        if (box.isPresent()) {
            return box.get().toWorldAABB().inflate(EXPAND);
        }
        UnsealAnim anim = UNSEAL_ANIMS.get(blockEntity.getBlockPos());
        return anim != null ? anim.box().toWorldAABB().inflate(EXPAND) : new AABB(blockEntity.getBlockPos());
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public boolean shouldRender(ControllerBlockEntity blockEntity, Vec3 cameraPosition) {
        Optional<SealBox> box = findBox(blockEntity);
        return box.isPresent() ? box.get().toWorldAABB().distanceToSqr(cameraPosition) < 256.0 * 256.0 : true;
    }

    private static Optional<SealBox> findBox(ControllerBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return Optional.empty();
        }
        return ClientSealView.boxAt(level.dimension(), blockEntity.getBlockPos())
                .filter(b -> b.controllerPos().equals(blockEntity.getBlockPos()));
    }
}
