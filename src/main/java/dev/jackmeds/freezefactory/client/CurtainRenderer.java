package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jspecify.annotations.Nullable;

/**
 * 6-face armored seal curtain, 4-state indicator lights, and sampling progress laser scanning plane (PLAN §2.6.3).
 */
public class CurtainRenderer implements BlockEntityRenderer<ControllerBlockEntity, CurtainRenderState> {
    static final float EXPAND = 0.01f;

    private static final Identifier CURTAIN_TEXTURE = Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "textures/block/armored_curtain.png");
    private static final int CURTAIN_R = 70;
    private static final int CURTAIN_G = 95;
    private static final int CURTAIN_B = 120;
    private static final int CURTAIN_A = 240;

    private static final Map<BlockPos, Long> SEAL_START_TIMES = new ConcurrentHashMap<>();

    @Override
    public CurtainRenderState createRenderState() {
        return new CurtainRenderState();
    }

    @Override
    public void extractRenderState(ControllerBlockEntity blockEntity, CurtainRenderState state, float partialTicks,
            Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        Optional<SealBox> boxOpt = findBox(blockEntity);
        state.hasBox = boxOpt.isPresent();
        if (boxOpt.isPresent()) {
            SealBox box = boxOpt.get();
            state.state = box.state();
            state.sealed = box.state() == SealState.SEALED;
            state.samplingProgressPermille = box.samplingProgressPermille();
            Level level = blockEntity.getLevel();
            state.gameTime = level != null ? level.getGameTime() : 0;
            state.partialTicks = partialTicks;

            BlockPos origin = blockEntity.getBlockPos();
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

            if (state.sealed) {
                long now = System.currentTimeMillis();
                long start = SEAL_START_TIMES.computeIfAbsent(origin, k -> now);
                long elapsed = now - start;
                state.transitionProgress = elapsed >= 850L ? 1.0f : (float) elapsed / 850.0f;
            } else {
                SEAL_START_TIMES.remove(origin);
                state.transitionProgress = 0.0f;
            }
        } else {
            state.state = SealState.INACTIVE;
            state.sealed = false;
            SEAL_START_TIMES.remove(blockEntity.getBlockPos());
        }
    }

    @Override
    public void submit(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera) {
        // 1. Controller 4-state indicator light (top face)
        renderIndicatorLight(state, poseStack, submitNodeCollector);

        if (!state.hasBox) {
            return;
        }

        // 2. Sampling progress laser scanning plane (PREWARM / SAMPLING)
        if (state.state.isProfiling()) {
            renderLaserPlane(state, poseStack, submitNodeCollector);
        }

        // 3. Armored curtain with 1x1 UV tiling and cutouts (SEALED)
        if (state.sealed) {
            renderArmoredCurtain(state, poseStack, submitNodeCollector);
        }
    }

    private void renderIndicatorLight(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        int color;
        switch (state.state) {
            case PREWARM, SAMPLING -> {
                float intensity = 0.65f + 0.35f * (float) Math.sin((state.gameTime + state.partialTicks) * 0.2);
                int r = (int) (255 * intensity);
                int g = (int) (200 * intensity);
                color = ARGB.color(255, r, g, 0);
            }
            case SEALED -> color = ARGB.color(255, 100, 210, 255);
            case REJECTED -> {
                float intensity = 0.5f + 0.5f * (float) Math.sin((state.gameTime + state.partialTicks) * 0.5);
                int r = (int) (255 * intensity);
                int g = (int) (30 * intensity);
                int b = (int) (30 * intensity);
                color = ARGB.color(255, r, g, b);
            }
            default -> color = ARGB.color(255, 100, 100, 100);
        }

        float y = 1.002f;
        float x0 = 0.3125f;
        float x1 = 0.6875f;
        float z0 = 0.3125f;
        float z1 = 0.6875f;

        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
            buffer.addVertex(pose, x0, y, z0).setColor(color);
            buffer.addVertex(pose, x0, y, z1).setColor(color);
            buffer.addVertex(pose, x1, y, z1).setColor(color);
            buffer.addVertex(pose, x1, y, z0).setColor(color);
        });
    }

    private void renderLaserPlane(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        AABB boxAABB = new AABB(state.minX, state.minY, state.minZ, state.maxX, state.maxY, state.maxZ);
        int wireColor = state.state == SealState.PREWARM ? 0x80FFAA00 : 0x8000E5FF;
        collector.submitShapeOutline(poseStack, Shapes.create(boxAABB), RenderTypes.lines(), wireColor, 1.2f, false);

        float laserY = state.minY + (state.maxY - state.minY) * (state.samplingProgressPermille / 1000.0f);
        int laserColor = state.state == SealState.PREWARM ? ARGB.color(120, 255, 170, 30) : ARGB.color(120, 0, 220, 255);

        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
            // Top face
            buffer.addVertex(pose, state.minX, laserY, state.minZ).setColor(laserColor);
            buffer.addVertex(pose, state.minX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.maxX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.maxX, laserY, state.minZ).setColor(laserColor);
            // Bottom face
            buffer.addVertex(pose, state.maxX, laserY, state.minZ).setColor(laserColor);
            buffer.addVertex(pose, state.maxX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.minX, laserY, state.maxZ).setColor(laserColor);
            buffer.addVertex(pose, state.minX, laserY, state.minZ).setColor(laserColor);
        });
    }

    private void renderArmoredCurtain(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        RenderType type = RenderTypes.entityTranslucent(CURTAIN_TEXTURE);
        float prog = Math.clamp(state.transitionProgress, 0.05f, 1.0f);

        collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            // -X face
            for (int y = state.relMinY; y <= state.relMaxY; y++) {
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, state.relMinX, y, z)) continue;
                    float yTop = y + prog;
                    quad(pose, buffer, state.minX, y, z + 1, state.minX, yTop, z + 1, state.minX, yTop, z, state.minX, y, z, -1, 0, 0);
                }
            }
            // +X face
            for (int y = state.relMinY; y <= state.relMaxY; y++) {
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, state.relMaxX, y, z)) continue;
                    float yTop = y + prog;
                    quad(pose, buffer, state.maxX, y, z, state.maxX, yTop, z, state.maxX, yTop, z + 1, state.maxX, y, z + 1, 1, 0, 0);
                }
            }
            // -Y face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, x, state.relMinY, z)) continue;
                    quad(pose, buffer, x, state.minY, z, x + 1, state.minY, z, x + 1, state.minY, z + 1, x, state.minY, z + 1, 0, -1, 0);
                }
            }
            // +Y face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                for (int z = state.relMinZ; z <= state.relMaxZ; z++) {
                    if (isCutout(state, x, state.relMaxY, z)) continue;
                    quad(pose, buffer, x, state.maxY, z + 1, x + 1, state.maxY, z + 1, x + 1, state.maxY, z, x, state.maxY, z, 0, 1, 0);
                }
            }
            // -Z face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                for (int y = state.relMinY; y <= state.relMaxY; y++) {
                    if (isCutout(state, x, y, state.relMinZ)) continue;
                    float yTop = y + prog;
                    quad(pose, buffer, x + 1, y, state.minZ, x, y, state.minZ, x, yTop, state.minZ, x + 1, yTop, state.minZ, 0, 0, -1);
                }
            }
            // +Z face
            for (int x = state.relMinX; x <= state.relMaxX; x++) {
                for (int y = state.relMinY; y <= state.relMaxY; y++) {
                    if (isCutout(state, x, y, state.relMaxZ)) continue;
                    float yTop = y + prog;
                    quad(pose, buffer, x, y, state.maxZ, x + 1, y, state.maxZ, x + 1, yTop, state.maxZ, x, yTop, state.maxZ, 0, 0, 1);
                }
            }
        });
    }

    private static boolean isCutout(CurtainRenderState s, int x, int y, int z) {
        return (x == s.ctrlX && y == s.ctrlY && z == s.ctrlZ)
                || (x == s.inX && y == s.inY && z == s.inZ)
                || (x == s.outX && y == s.outY && z == s.outZ);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer,
            float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz,
            float nx, float ny, float nz) {
        vertex(pose, buffer, ax, ay, az, 0f, 1f, nx, ny, nz);
        vertex(pose, buffer, bx, by, bz, 1f, 1f, nx, ny, nz);
        vertex(pose, buffer, cx, cy, cz, 1f, 0f, nx, ny, nz);
        vertex(pose, buffer, dx, dy, dz, 0f, 0f, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v,
            float nx, float ny, float nz) {
        buffer.addVertex(pose, x, y, z)
                .setColor(CURTAIN_R, CURTAIN_G, CURTAIN_B, CURTAIN_A)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(ControllerBlockEntity blockEntity) {
        Optional<SealBox> box = findBox(blockEntity);
        return box.isPresent() ? box.get().toWorldAABB().inflate(EXPAND) : new AABB(blockEntity.getBlockPos());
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
