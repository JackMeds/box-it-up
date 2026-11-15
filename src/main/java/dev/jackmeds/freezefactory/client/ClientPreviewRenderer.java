package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.profiling.PortBlock;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.BoxValidation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * Client-side in-hand holographic preview (Item 2), 3s holographic pulse (Item 5),
 * and 12-second see-through pulse red box on REJECTED (Item 6).
 */
public final class ClientPreviewRenderer {
    private static final Map<BlockPos, Long> REJECTION_MARKERS = new ConcurrentHashMap<>();
    private static volatile BlockPos pulsedController = null;
    private static volatile long pulseEndTime = 0;

    private ClientPreviewRenderer() {
    }

    public static void init() {
        ClientSealView.addListener((dim, chunk, before, after) -> {
            for (SealBox box : after) {
                if (box.state() == SealState.REJECTED && box.rejectDiagnostic().isPresent()) {
                    triggerRejection(box);
                }
            }
        });
    }

    public static void triggerControllerPulse(BlockPos pos) {
        pulsedController = pos.immutable();
        pulseEndTime = System.currentTimeMillis() + 3000L;
    }

    public static void triggerRejection(SealBox box) {
        long expire = System.currentTimeMillis() + 12000L;
        if (box.rejectDiagnostic().isPresent()) {
            for (BlockPos p : box.rejectDiagnostic().get().positions()) {
                REJECTION_MARKERS.put(p.immutable(), expire);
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

        // 1. Render active 12-second see-through pulsing red boxes around rejection violation coordinates
        renderRejectionMarkers(event, poseStack, level, now);

        // 2. Render in-hand holographic preview & 3s pulse
        boolean isHoldingFF = isHoldingFreezeFactoryItem(player);
        boolean isPulseActive = pulsedController != null && now < pulseEndTime;

        if (isHoldingFF || isPulseActive) {
            renderHolographicPreview(event, poseStack, level, player);
        }

        poseStack.popPose();
    }

    private static void renderRejectionMarkers(SubmitCustomGeometryEvent event, PoseStack poseStack, Level level, long now) {
        REJECTION_MARKERS.entrySet().removeIf(entry -> now > entry.getValue());
        if (REJECTION_MARKERS.isEmpty()) {
            return;
        }

        float gameTime = level.getGameTime();
        float pulse = 0.25f + 0.25f * (float) Math.sin(gameTime * 0.4);
        int fillColor = ARGB.color((int) (pulse * 255), 255, 34, 34);
        int wireColor = 0xFFFF2222;

        for (BlockPos pos : REJECTION_MARKERS.keySet()) {
            AABB aabb = new AABB(pos).inflate(0.02);
            event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(aabb), RenderTypes.lines(), wireColor, 2.5f, false);
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
                renderBoxFilled(pose, buffer, aabb, fillColor);
            });
        }
    }

    private static void renderHolographicPreview(SubmitCustomGeometryEvent event, PoseStack poseStack, Level level, Player player) {
        BlockPos playerPos = player.blockPosition();
        ChunkPos chunkPos = ChunkPos.containing(playerPos);

        // Safe Chunk Boundary: 0x6000E5FF semi-transparent cyan lines
        int minY = Math.max(level.getMinY(), playerPos.getY() - 16);
        int maxY = Math.min(level.getMaxY(), playerPos.getY() + 16);
        AABB chunkAABB = new AABB(chunkPos.getMinBlockX(), minY, chunkPos.getMinBlockZ(),
                chunkPos.getMaxBlockX() + 1, maxY, chunkPos.getMaxBlockZ() + 1);
        event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(chunkAABB), RenderTypes.lines(), 0x6000E5FF, 1.5f, false);

        // Scan chunk for candidate controller, input_port, output_port within ±16 blocks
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
                    if (s.is(FFRegistry.CONTROLLER.get())) controllers.add(p);
                    else if (s.is(FFRegistry.INPUT_PORT.get())) inputs.add(p);
                    else if (s.is(FFRegistry.OUTPUT_PORT.get())) outputs.add(p);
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

            int boxColor = valid ? 0xCC00FFAA : 0xFFFF2222;
            AABB previewAABB = box.toWorldAABB().inflate(0.01);
            event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(previewAABB), RenderTypes.lines(), boxColor, 2.0f, false);

            // 3D Directional arrows on ports: Blue in / Orange out
            BlockState inState = level.getBlockState(in);
            if (inState.hasProperty(PortBlock.FACING)) {
                renderDirectionalArrow(event, poseStack, in, inState.getValue(PortBlock.FACING), ARGB.color(200, 0, 200, 255));
            }
            BlockState outState = level.getBlockState(out);
            if (outState.hasProperty(PortBlock.FACING)) {
                renderDirectionalArrow(event, poseStack, out, outState.getValue(PortBlock.FACING), ARGB.color(200, 255, 140, 0));
            }
        }
    }

    private static void renderDirectionalArrow(SubmitCustomGeometryEvent event, PoseStack poseStack, BlockPos pos, Direction dir, int color) {
        Vec3 center = Vec3.atCenterOf(pos);
        double dx = dir.getStepX() * 0.45;
        double dy = dir.getStepY() * 0.45;
        double dz = dir.getStepZ() * 0.45;
        Vec3 tip = center.add(dx, dy, dz);

        // Arrowhead bounding box near tip
        AABB arrowBox = new AABB(tip.x - 0.08, tip.y - 0.08, tip.z - 0.08, tip.x + 0.08, tip.y + 0.08, tip.z + 0.08);
        event.getSubmitNodeCollector().submitShapeOutline(poseStack, Shapes.create(arrowBox), RenderTypes.lines(), color, 3.0f, false);
    }

    private static boolean isHoldingFreezeFactoryItem(Player player) {
        return isFFItem(player.getMainHandItem()) || isFFItem(player.getOffhandItem());
    }

    private static boolean isFFItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(FFRegistry.CONTROLLER.get().asItem())
                || stack.is(FFRegistry.INPUT_PORT.get().asItem())
                || stack.is(FFRegistry.OUTPUT_PORT.get().asItem());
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
