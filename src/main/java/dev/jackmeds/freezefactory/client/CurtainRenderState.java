package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.api.SealDisplayStyle;
import dev.jackmeds.freezefactory.api.SealState;
import java.util.List;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

/**
 * Render state of the controller recessed core, laser scanning plane, and 6 selectable seal display styles
 * (PLAN §2.6.3 + CR-4). Coordinates are relative to the controller position.
 */
public class CurtainRenderState extends BlockEntityRenderState {
    public record MonoQuad(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            float nx, float ny, float nz,
            int argbColor,
            int lightCoords) {
    }

    public SealState state = SealState.INACTIVE;
    public SealDisplayStyle displayStyle = SealDisplayStyle.MONOCHROME;
    /** True only while the box is SEALED. */
    public boolean sealed;
    public float minX;
    public float minY;
    public float minZ;
    public float maxX;
    public float maxY;
    public float maxZ;

    public int samplingProgressPermille;
    public long gameTime;
    public float partialTicks;

    public int relMinX;
    public int relMinY;
    public int relMinZ;
    public int relMaxX;
    public int relMaxY;
    public int relMaxZ;

    public int ctrlX;
    public int ctrlY;
    public int ctrlZ;
    public int inX;
    public int inY;
    public int inZ;
    public int outX;
    public int outY;
    public int outZ;

    public boolean hasBox;
    public boolean renderCurtain;
    public float transitionProgress = 1.0f;
    public List<MonoQuad> monoQuads = List.of();
}
