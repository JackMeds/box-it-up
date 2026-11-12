package dev.jackmeds.freezefactory.test;

import dev.jackmeds.freezefactory.api.ChunkSealData;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/**
 * Allocates a guaranteed single-chunk {@code 10x8x10} world-space sub-arena inside the cleared GameTest padded bounds,
 * leaving at least a 1-block margin on all sides within the same {@link ChunkPos} for external hoppers/pistons/TNT
 * (PLAN §5.3).
 */
public final class SingleChunkArena {
    public static final int SIZE_X = 10;
    public static final int SIZE_Y = 8;
    public static final int SIZE_Z = 10;

    private final GameTestHelper helper;
    private final ServerLevel level;
    private final ChunkPos chunkPos;
    private final BlockPos basePos;

    private SingleChunkArena(GameTestHelper helper, ServerLevel level, ChunkPos chunkPos, BlockPos basePos) {
        this.helper = helper;
        this.level = level;
        this.chunkPos = chunkPos;
        this.basePos = basePos;
    }

    /**
     * Removes the 1x1x1 structure barrier shell, enables PLAN §2.5.7 fast test config defaults, and locates a clean
     * single-chunk {@code 10x8x10} sub-region inside {@code getTestBoundingBox()}.
     */
    public static SingleChunkArena prepare(GameTestHelper helper) {
        helper.testInfo.getTestInstanceBlockEntity().removeBarriers();
        FFConfig.useTestDefaults();

        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        BoundingBox testBounds = helper.testInfo.getTestInstanceBlockEntity().getTestBoundingBox();

        ChunkPos chosenChunk = null;
        int chosenX = 0;
        int chosenZ = 0;

        int minChunkX = testBounds.minX() >> 4;
        int maxChunkX = testBounds.maxX() >> 4;
        int minChunkZ = testBounds.minZ() >> 4;
        int maxChunkZ = testBounds.maxZ() >> 4;

        ChunkPos originChunk = ChunkPos.containing(origin);
        outer:
        for (int pass = 0; pass < 2; pass++) {
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    ChunkPos candidate = new ChunkPos(cx, cz);
                    if (pass == 0 && !candidate.equals(originChunk)) {
                        continue;
                    }
                    int ixMin = Math.max(testBounds.minX(), candidate.getMinBlockX());
                    int ixMax = Math.min(testBounds.maxX(), candidate.getMaxBlockX());
                    int izMin = Math.max(testBounds.minZ(), candidate.getMinBlockZ());
                    int izMax = Math.min(testBounds.maxZ(), candidate.getMaxBlockZ());
                    if ((ixMax - ixMin + 1) >= SIZE_X + 2 && (izMax - izMin + 1) >= SIZE_Z + 2) {
                        chosenChunk = candidate;
                        chosenX = ixMin + 1;
                        chosenZ = izMin + 1;
                        break outer;
                    }
                }
            }
        }

        if (chosenChunk == null) {
            helper.fail("Failed to find a 10x8x10 single-chunk region with 1-block margin inside " + testBounds);
            throw new IllegalStateException("Unreachable");
        }

        int chosenY = Math.max(testBounds.minY() + 2, origin.getY() - 4);
        BlockPos base = new BlockPos(chosenX, chosenY, chosenZ);

        if ((base.getX() >> 4) != ((base.getX() + SIZE_X - 1) >> 4)
                || (base.getZ() >> 4) != ((base.getZ() + SIZE_Z - 1) >> 4)) {
            helper.fail("Allocated arena crosses chunk boundary: " + base);
        }

        level.setChunkForced(chosenChunk.x(), chosenChunk.z(), true);

        for (BlockPos p : BlockPos.betweenClosed(
                base.getX() - 1, base.getY() - 1, base.getZ() - 1,
                base.getX() + SIZE_X, base.getY() + SIZE_Y, base.getZ() + SIZE_Z)) {
            if (!level.getBlockState(p).isAir()) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        AABB clearEntitiesBox = new AABB(
                base.getX() - 1, base.getY() - 1, base.getZ() - 1,
                base.getX() + SIZE_X + 1, base.getY() + SIZE_Y + 1, base.getZ() + SIZE_Z + 1);
        List<Entity> stray = level.getEntitiesOfClass(Entity.class, clearEntitiesBox, e -> !(e instanceof Player));
        for (Entity e : stray) {
            e.discard();
        }

        SealDataAccess.write(level.getChunkAt(base), ChunkSealData.EMPTY);
        return new SingleChunkArena(helper, level, chosenChunk, base);
    }

    public GameTestHelper helper() {
        return helper;
    }

    public ServerLevel level() {
        return level;
    }

    public ChunkPos chunkPos() {
        return chunkPos;
    }

    public BlockPos basePos() {
        return basePos;
    }

    public int baseX() {
        return basePos.getX();
    }

    public int baseY() {
        return basePos.getY();
    }

    public int baseZ() {
        return basePos.getZ();
    }

    /** World coordinate at offset {@code (dx, dy, dz)} inside this single-chunk arena. */
    public BlockPos pos(int dx, int dy, int dz) {
        return basePos.offset(dx, dy, dz);
    }

    public void setBlock(BlockPos worldPos, BlockState state) {
        level.setBlock(worldPos, state, Block.UPDATE_ALL);
    }

    public void setBlock(BlockPos worldPos, Block block) {
        setBlock(worldPos, block.defaultBlockState());
    }

    public void placePort(BlockPos worldPos, boolean input, Direction innerFacing) {
        Block block = input ? FFRegistry.INPUT_PORT.get() : FFRegistry.OUTPUT_PORT.get();
        setBlock(worldPos, block.defaultBlockState().setValue(BlockStateProperties.FACING, innerFacing));
    }

    public void placeHopper(BlockPos worldPos, Direction facing) {
        setBlock(worldPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, facing));
    }

    public static int countItem(Container container, Item item) {
        int total = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty() && s.is(item)) {
                total += s.getCount();
            }
        }
        return total;
    }

    public static int countAllItems(Container container) {
        int total = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty()) {
                total += s.getCount();
            }
        }
        return total;
    }

    public static long countHandlerItem(ResourceHandler<ItemResource> handler, Item item) {
        long total = 0L;
        for (int i = 0; i < handler.size(); i++) {
            ItemResource r = handler.getResource(i);
            if (!r.isEmpty() && r.getItem() == item) {
                total += handler.getAmountAsLong(i);
            }
        }
        return total;
    }

    public int insertCapability(BlockPos worldPos, @Nullable Direction side, Item item, int amount) {
        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, worldPos, side);
        if (cap == null) {
            return 0;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = cap.insert(ItemResource.of(item), amount, tx);
            if (inserted > 0) {
                tx.commit();
            }
            return inserted;
        }
    }

    public int extractCapability(BlockPos worldPos, @Nullable Direction side, Item item, int maxAmount) {
        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, worldPos, side);
        if (cap == null) {
            return 0;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = cap.extract(ItemResource.of(item), maxAmount, tx);
            if (extracted > 0) {
                tx.commit();
            }
            return extracted;
        }
    }

    /**
     * Standard 3x4x3 single-chunk blast furnace line (used by {@code profiling_recipe_*} and {@code e2e_full_flow}):
     * controller at (3,1,3), input_port at (4,4,4) facing DOWN -> hopper (4,3,4) -> blast_furnace (4,2,4) ->
     * hopper (4,1,4) EAST -> hopper (5,1,4) SOUTH <- output_port (5,1,5) facing NORTH.
     */
    public BlastLine buildBlastFurnaceLine() {
        BlockPos controllerPos = pos(3, 1, 3);
        BlockPos inputPortPos = pos(4, 4, 4);
        BlockPos inHopperPos = pos(4, 3, 4);
        BlockPos furnacePos = pos(4, 2, 4);
        BlockPos outHopper1Pos = pos(4, 1, 4);
        BlockPos outHopper2Pos = pos(5, 1, 4);
        BlockPos outputPortPos = pos(5, 1, 5);

        setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        placePort(inputPortPos, true, Direction.DOWN);
        placeHopper(inHopperPos, Direction.DOWN);
        setBlock(furnacePos, Blocks.BLAST_FURNACE);
        placeHopper(outHopper1Pos, Direction.EAST);
        placeHopper(outHopper2Pos, Direction.SOUTH);
        placePort(outputPortPos, false, Direction.NORTH);

        SealBox box = SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
        return new BlastLine(
                controllerPos,
                inputPortPos,
                Direction.UP,
                inHopperPos,
                furnacePos,
                outHopper1Pos,
                outHopper2Pos,
                outputPortPos,
                Direction.EAST,
                box);
    }

    public record BlastLine(
            BlockPos controllerPos,
            BlockPos inputPortPos,
            Direction inputOuterSide,
            BlockPos inHopperPos,
            BlockPos furnacePos,
            BlockPos outHopper1Pos,
            BlockPos outHopper2Pos,
            BlockPos outputPortPos,
            Direction outputOuterSide,
            SealBox box) {
    }
}
