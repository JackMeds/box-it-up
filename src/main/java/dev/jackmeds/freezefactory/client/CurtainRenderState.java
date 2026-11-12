package dev.jackmeds.freezefactory.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

/** Render state of the 6-face seal curtain (PLAN §2.6.3). Coordinates are relative to the controller position. */
public class CurtainRenderState extends BlockEntityRenderState {
    /** True only while the box is SEALED. */
    public boolean sealed;
    public float minX;
    public float minY;
    public float minZ;
    public float maxX;
    public float maxY;
    public float maxZ;
}
