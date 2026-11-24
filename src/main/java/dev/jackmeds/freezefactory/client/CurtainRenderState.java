package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.api.SealState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

/**
 * Render state of the seal curtain, laser scanning plane, and controller indicator light (PLAN §2.6.3).
 * Coordinates are relative to the controller position.
 */
public class CurtainRenderState extends BlockEntityRenderState {
    public SealState state = SealState.INACTIVE;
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
}
