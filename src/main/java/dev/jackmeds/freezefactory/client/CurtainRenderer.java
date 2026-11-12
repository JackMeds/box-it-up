package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import java.util.Optional;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 6-face static construction curtain (PLAN §2.6.3), submitted by the controller block entity while its box is SEALED.
 * Reuses the vanilla {@code scaffolding_side} texture (no new assets) with a translucent tint. The render bounding box
 * is the whole box and the renderer is rendered off-screen (globally), so the curtain stays visible when the
 * controller itself is out of the frustum.
 */
public class CurtainRenderer implements BlockEntityRenderer<ControllerBlockEntity, CurtainRenderState> {
    /** Faces are pushed outwards by this many blocks so they do not z-fight with the shell blocks. */
    static final float EXPAND = 0.01f;

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/block/scaffolding_side.png");
    private static final int R = 150;
    private static final int G = 200;
    private static final int B = 255;
    private static final int A = 150;

    @Override
    public CurtainRenderState createRenderState() {
        return new CurtainRenderState();
    }

    @Override
    public void extractRenderState(ControllerBlockEntity blockEntity, CurtainRenderState state, float partialTicks,
            Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        Optional<SealBox> box = findBox(blockEntity);
        state.sealed = box.isPresent() && box.get().state() == SealState.SEALED;
        if (state.sealed) {
            BlockPos origin = blockEntity.getBlockPos();
            AABB rel = box.get().toWorldAABB().move(-origin.getX(), -origin.getY(), -origin.getZ()).inflate(EXPAND);
            state.minX = (float) rel.minX;
            state.minY = (float) rel.minY;
            state.minZ = (float) rel.minZ;
            state.maxX = (float) rel.maxX;
            state.maxY = (float) rel.maxY;
            state.maxZ = (float) rel.maxZ;
        }
    }

    @Override
    public void submit(CurtainRenderState state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera) {
        if (!state.sealed) {
            return;
        }
        // RenderTypes#entityTranslucent uses DefaultVertexFormat.ENTITY: Position, Color, UV0, UV1 (overlay),
        // UV2 (light) and Normal - every one of them is written for each vertex below.
        RenderType type = RenderTypes.entityTranslucent(TEXTURE);
        submitNodeCollector.submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            float x0 = state.minX;
            float y0 = state.minY;
            float z0 = state.minZ;
            float x1 = state.maxX;
            float y1 = state.maxY;
            float z1 = state.maxZ;
            // -X / +X
            quad(pose, buffer, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0);
            quad(pose, buffer, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0);
            // -Y / +Y
            quad(pose, buffer, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
            quad(pose, buffer, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0);
            // -Z / +Z
            quad(pose, buffer, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1);
            quad(pose, buffer, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
        });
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
                .setColor(R, G, B, A)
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
        return box.isPresent() ? box.get().toWorldAABB().distanceToSqr(cameraPosition) < 256.0 * 256.0 : false;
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
