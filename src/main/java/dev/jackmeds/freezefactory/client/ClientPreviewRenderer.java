package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.ClientSilentView;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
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
import org.jspecify.annotations.Nullable;

/**
 * Client-side throttled holographic preview (Item 2), 3D directional arrows, 3s inspect pulse (Item 5),
 * 12s see-through rejection red box (Item 6), and wrench silent thermal/node overlay (CR-3).
 */
public final class ClientPreviewRenderer {
    private static final Map<BlockPos, Long> REJECTION_MARKERS = new ConcurrentHashMap<>();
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
    }

    public static void invalidateCache() {
        lastScanGameTime = Long.MIN_VALUE;
    }

    public static void triggerControllerPulse(BlockPos pos) {
        pulsedController = pos.immutable();
        pulseEndTime = System.currentTimeMillis() + 3000L;
        invalidateCache();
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
            event.getSubmitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, buffer) -> renderBoxFilled(pose, buffer, aabb, fillColor));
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

        CachedCandidate candidate = getOrRefreshCandidate(level, playerPos, chunkPos);
        if (candidate == null) {
            return;
        }

        int boxColor = candidate.valid() ? 0xCC00FFAA : 0xFFFF2222;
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
