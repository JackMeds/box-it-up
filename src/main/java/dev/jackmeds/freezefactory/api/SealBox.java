package dev.jackmeds.freezefactory.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/**
 * One registered seal box (PLAN §2.1 / D3). Immutable; use the {@code withXxx} methods to derive updated copies.
 * <p>
 * <b>Geometry convention (single source of truth for every track):</b> {@code minPos} / {@code maxPos} are
 * <i>inclusive block coordinates</i> of the minimal AABB spanned by controller, input port and output port.
 * <ul>
 *   <li>{@link #contains} — inside the closed block range.</li>
 *   <li>{@link #isOnSurface} — contained and at least one axis equals min or max (the "shell").</li>
 *   <li>{@link #isInterior} — contained and not on the surface (Track C culls these, §2.6.1).</li>
 *   <li>{@link #isControlOrPort} — controller / input port / output port (never frozen, never culled, D3).</li>
 *   <li>{@link #isProtectedMember} — contained and not control/port: isolated (§2.3), frozen (§2.4),
 *       protected, BER/particle suppressed (§2.6.2).</li>
 * </ul>
 *
 * @param minPos                   inclusive minimum block corner
 * @param maxPos                   inclusive maximum block corner
 * @param controllerPos            controller block position (key of the box inside {@link ChunkSealData})
 * @param inputPortPos             input_port position
 * @param outputPortPos            output_port position
 * @param state                    current state machine state
 * @param rejectDiagnostic         last rejection (present iff state == REJECTED, by convention of S2)
 * @param activeRecipe             measured recipe (present from SEALED on)
 * @param sleepingBlockEntityCount number of frozen block entities (Jade line 3)
 * @param samplingProgressPermille 0..1000 progress of PREWARM+SAMPLING (Jade line 1)
 * @param savedTicks               scheduled ticks extracted on freeze (§2.4.2)
 */
public record SealBox(
        BlockPos minPos,
        BlockPos maxPos,
        BlockPos controllerPos,
        BlockPos inputPortPos,
        BlockPos outputPortPos,
        SealState state,
        Optional<RejectDiagnostic> rejectDiagnostic,
        Optional<Recipe> activeRecipe,
        int sleepingBlockEntityCount,
        int samplingProgressPermille,
        List<SavedScheduledTick> savedTicks,
        SealDisplayStyle displayStyle) {

    /** Maximum box edge length in blocks (PLAN §2.1.2). */
    public static final int MAX_EDGE = 16;

    public static final MapCodec<SealBox> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockPos.CODEC.fieldOf("min").forGetter(SealBox::minPos),
            BlockPos.CODEC.fieldOf("max").forGetter(SealBox::maxPos),
            BlockPos.CODEC.fieldOf("controller").forGetter(SealBox::controllerPos),
            BlockPos.CODEC.fieldOf("input_port").forGetter(SealBox::inputPortPos),
            BlockPos.CODEC.fieldOf("output_port").forGetter(SealBox::outputPortPos),
            SealState.CODEC.optionalFieldOf("state", SealState.INACTIVE).forGetter(SealBox::state),
            RejectDiagnostic.CODEC.optionalFieldOf("reject").forGetter(SealBox::rejectDiagnostic),
            Recipe.CODEC.optionalFieldOf("recipe").forGetter(SealBox::activeRecipe),
            Codec.INT.optionalFieldOf("sleeping", 0).forGetter(SealBox::sleepingBlockEntityCount),
            Codec.INT.optionalFieldOf("progress", 0).forGetter(SealBox::samplingProgressPermille),
            SavedScheduledTick.CODEC.listOf().optionalFieldOf("saved_ticks", List.of()).forGetter(SealBox::savedTicks),
            SealDisplayStyle.CODEC.optionalFieldOf("display_style", SealDisplayStyle.MONOCHROME).forGetter(SealBox::displayStyle)
    ).apply(i, SealBox::new));
    public static final Codec<SealBox> CODEC = MAP_CODEC.codec();
    public static final StreamCodec<RegistryFriendlyByteBuf, SealBox> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SealBox::minPos,
            BlockPos.STREAM_CODEC, SealBox::maxPos,
            BlockPos.STREAM_CODEC, SealBox::controllerPos,
            BlockPos.STREAM_CODEC, SealBox::inputPortPos,
            BlockPos.STREAM_CODEC, SealBox::outputPortPos,
            SealState.STREAM_CODEC, SealBox::state,
            ByteBufCodecs.optional(RejectDiagnostic.STREAM_CODEC), SealBox::rejectDiagnostic,
            ByteBufCodecs.optional(Recipe.STREAM_CODEC), SealBox::activeRecipe,
            ByteBufCodecs.VAR_INT, SealBox::sleepingBlockEntityCount,
            ByteBufCodecs.VAR_INT, SealBox::samplingProgressPermille,
            SavedScheduledTick.STREAM_CODEC.apply(ByteBufCodecs.list()), SealBox::savedTicks,
            SealDisplayStyle.STREAM_CODEC, SealBox::displayStyle,
            SealBox::new);

    public SealBox(
            BlockPos minPos,
            BlockPos maxPos,
            BlockPos controllerPos,
            BlockPos inputPortPos,
            BlockPos outputPortPos,
            SealState state,
            Optional<RejectDiagnostic> rejectDiagnostic,
            Optional<Recipe> activeRecipe,
            int sleepingBlockEntityCount,
            int samplingProgressPermille,
            List<SavedScheduledTick> savedTicks) {
        this(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, rejectDiagnostic, activeRecipe,
                sleepingBlockEntityCount, samplingProgressPermille, savedTicks, SealDisplayStyle.MONOCHROME);
    }

    public SealBox {
        Objects.requireNonNull(minPos, "minPos");
        Objects.requireNonNull(maxPos, "maxPos");
        BlockPos lo = new BlockPos(Math.min(minPos.getX(), maxPos.getX()), Math.min(minPos.getY(), maxPos.getY()),
                Math.min(minPos.getZ(), maxPos.getZ()));
        BlockPos hi = new BlockPos(Math.max(minPos.getX(), maxPos.getX()), Math.max(minPos.getY(), maxPos.getY()),
                Math.max(minPos.getZ(), maxPos.getZ()));
        minPos = lo;
        maxPos = hi;
        controllerPos = Objects.requireNonNull(controllerPos, "controllerPos").immutable();
        inputPortPos = Objects.requireNonNull(inputPortPos, "inputPortPos").immutable();
        outputPortPos = Objects.requireNonNull(outputPortPos, "outputPortPos").immutable();
        state = state == null ? SealState.INACTIVE : state;
        rejectDiagnostic = rejectDiagnostic == null ? Optional.empty() : rejectDiagnostic;
        activeRecipe = activeRecipe == null ? Optional.empty() : activeRecipe;
        sleepingBlockEntityCount = Math.max(0, sleepingBlockEntityCount);
        samplingProgressPermille = Math.clamp(samplingProgressPermille, 0, 1000);
        savedTicks = savedTicks == null ? List.of() : List.copyOf(savedTicks);
        displayStyle = displayStyle == null ? SealDisplayStyle.MONOCHROME : displayStyle;
    }

    /**
     * Minimal AABB spanned by the three points (D3), state {@link SealState#INACTIVE}, no diagnostic / recipe.
     * Performs no validation; see {@code SealControl#validateBox}.
     */
    public static SealBox fromThreePoints(BlockPos controller, BlockPos inputPort, BlockPos outputPort) {
        int minX = Math.min(controller.getX(), Math.min(inputPort.getX(), outputPort.getX()));
        int minY = Math.min(controller.getY(), Math.min(inputPort.getY(), outputPort.getY()));
        int minZ = Math.min(controller.getZ(), Math.min(inputPort.getZ(), outputPort.getZ()));
        int maxX = Math.max(controller.getX(), Math.max(inputPort.getX(), outputPort.getX()));
        int maxY = Math.max(controller.getY(), Math.max(inputPort.getY(), outputPort.getY()));
        int maxZ = Math.max(controller.getZ(), Math.max(inputPort.getZ(), outputPort.getZ()));
        return new SealBox(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ), controller, inputPort,
                outputPort, SealState.INACTIVE, Optional.empty(), Optional.empty(), 0, 0, List.of(),
                FFConfig.defaultDisplayStyle());
    }

    // ---------------------------------------------------------------- geometry

    public int minX() { return minPos.getX(); }
    public int minY() { return minPos.getY(); }
    public int minZ() { return minPos.getZ(); }
    public int maxX() { return maxPos.getX(); }
    public int maxY() { return maxPos.getY(); }
    public int maxZ() { return maxPos.getZ(); }

    /** Edge length in blocks along X ({@code maxX - minX + 1}). */
    public int sizeX() { return maxX() - minX() + 1; }
    public int sizeY() { return maxY() - minY() + 1; }
    public int sizeZ() { return maxZ() - minZ() + 1; }

    /** Total number of block positions in the box. */
    public int volume() { return sizeX() * sizeY() * sizeZ(); }

    public boolean contains(BlockPos pos) {
        return contains(pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX() && x <= maxX() && y >= minY() && y <= maxY() && z >= minZ() && z <= maxZ();
    }

    /** Contained and on the outermost shell (at least one axis equals its min or max). */
    public boolean isOnSurface(BlockPos pos) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        return contains(x, y, z)
                && (x == minX() || x == maxX() || y == minY() || y == maxY() || z == minZ() || z == maxZ());
    }

    /** Contained and strictly inside the shell. Track C culls exactly these positions (§2.6.1). */
    public boolean isInterior(BlockPos pos) {
        return contains(pos) && !isOnSurface(pos);
    }

    /** Controller, input port or output port (D3: never frozen, isolated or culled). */
    public boolean isControlOrPort(BlockPos pos) {
        return controllerPos.equals(pos) || inputPortPos.equals(pos) || outputPortPos.equals(pos);
    }

    /** Contained and not controller/port: the positions that get isolated, frozen and protected. */
    public boolean isProtectedMember(BlockPos pos) {
        return contains(pos) && !isControlOrPort(pos);
    }

    /** True if both boxes share at least one block position. */
    public boolean intersects(SealBox other) {
        return minX() <= other.maxX() && maxX() >= other.minX()
                && minY() <= other.maxY() && maxY() >= other.minY()
                && minZ() <= other.maxZ() && maxZ() >= other.minZ();
    }

    /** World-space AABB covering whole blocks: {@code (min, max + 1)}. */
    public AABB toWorldAABB() {
        return new AABB(minX(), minY(), minZ(), maxX() + 1, maxY() + 1, maxZ() + 1);
    }

    /** Inclusive integer bounding box (same coordinates as min/max). */
    public BoundingBox toBoundingBox() {
        return BoundingBox.fromCorners(minPos, maxPos);
    }

    /** All positions of the box (mutable cursor; call {@code immutable()} before storing). */
    public Iterable<BlockPos> allPositions() {
        return BlockPos.betweenClosed(minX(), minY(), minZ(), maxX(), maxY(), maxZ());
    }

    /** Chunk owning the box: {@code ChunkPos.containing(controllerPos)}. */
    public ChunkPos chunkPos() {
        return ChunkPos.containing(controllerPos);
    }

    /** True if x and z stay within a single chunk (§2.1.2 CROSS_CHUNK check). */
    public boolean isSingleChunk() {
        return (minX() >> 4) == (maxX() >> 4) && (minZ() >> 4) == (maxZ() >> 4);
    }

    /** True if every edge is &lt;= {@link #MAX_EDGE} (§2.1.2 OUT_OF_BOUNDS check). */
    public boolean isWithinMaxEdge() {
        return sizeX() <= MAX_EDGE && sizeY() <= MAX_EDGE && sizeZ() <= MAX_EDGE;
    }

    // ---------------------------------------------------------------- immutable updates

    public SealBox withState(SealState newState) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, newState, rejectDiagnostic,
                activeRecipe, sleepingBlockEntityCount, samplingProgressPermille, savedTicks, displayStyle);
    }

    /** State REJECTED with the given diagnostic; recipe, progress and saved ticks are cleared. */
    public SealBox withRejection(RejectDiagnostic diagnostic) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, SealState.REJECTED,
                Optional.of(diagnostic), Optional.empty(), 0, 0, List.of(), displayStyle);
    }

    public SealBox withRejectDiagnostic(Optional<RejectDiagnostic> diagnostic) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, diagnostic,
                activeRecipe, sleepingBlockEntityCount, samplingProgressPermille, savedTicks, displayStyle);
    }

    public SealBox withRecipe(Optional<Recipe> recipe) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, rejectDiagnostic,
                recipe, sleepingBlockEntityCount, samplingProgressPermille, savedTicks, displayStyle);
    }

    public SealBox withRecipe(Recipe recipe) {
        return withRecipe(Optional.of(recipe));
    }

    public SealBox withSleepingBlockEntityCount(int count) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, rejectDiagnostic,
                activeRecipe, count, samplingProgressPermille, savedTicks, displayStyle);
    }

    public SealBox withSamplingProgress(int permille) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, rejectDiagnostic,
                activeRecipe, sleepingBlockEntityCount, permille, savedTicks, displayStyle);
    }

    public SealBox withSavedTicks(List<SavedScheduledTick> ticks) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, rejectDiagnostic,
                activeRecipe, sleepingBlockEntityCount, samplingProgressPermille, ticks, displayStyle);
    }

    public SealBox withDisplayStyle(SealDisplayStyle newStyle) {
        return new SealBox(minPos, maxPos, controllerPos, inputPortPos, outputPortPos, state, rejectDiagnostic,
                activeRecipe, sleepingBlockEntityCount, samplingProgressPermille, savedTicks, newStyle);
    }
}
