package dev.jackmeds.freezefactory.compat;

import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.RejectDiagnostic;
import dev.jackmeds.freezefactory.api.RejectReason;
import dev.jackmeds.freezefactory.api.SamplingService;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import dev.jackmeds.freezefactory.api.ValidationResult;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.test.SingleChunkArena;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/** Shared dynamic registry, capability, blacklist, and boundary-leak helpers for 26.3 compat GameTests. */
final class CompatTestSupport {
    private CompatTestSupport() {
    }

    static Block requireBlock(GameTestHelper helper, String namespace, String path) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        Optional<Block> opt = BuiltInRegistries.BLOCK.getOptional(id);
        if (opt.isEmpty()) {
            helper.fail("Missing expected registered block: " + id);
            throw new IllegalStateException("Unreachable");
        }
        return opt.get();
    }

    static Item requireItem(GameTestHelper helper, String namespace, String path) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(id);
        if (opt.isEmpty()) {
            helper.fail("Missing expected registered item: " + id);
            throw new IllegalStateException("Unreachable");
        }
        return opt.get();
    }

    static SealControl requireControl(GameTestHelper helper) {
        Optional<SealControl> control = FFServices.control();
        if (control.isEmpty()) {
            helper.fail("FF_FAULT: SealControl not registered");
            throw new IllegalStateException("Unreachable");
        }
        return control.get();
    }

    static SamplingService requireSampling(GameTestHelper helper) {
        Optional<SamplingService> sampling = FFServices.sampling();
        if (sampling.isEmpty()) {
            helper.fail("FF_FAULT: SamplingService not registered");
            throw new IllegalStateException("Unreachable");
        }
        return sampling.get();
    }

    static PortLedgerAccess requirePort(GameTestHelper helper, ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof PortLedgerAccess port) {
            return port;
        }
        helper.fail("FF_FAULT: Expected PortLedgerAccess at " + pos);
        throw new IllegalStateException("Unreachable");
    }

    static BlockState withFacing(Block block, Direction dir) {
        BlockState state = block.defaultBlockState();
        for (Property<?> prop : state.getProperties()) {
            if ("facing".equals(prop.getName()) && prop instanceof EnumProperty<?> enumProp
                    && enumProp.getPossibleValues().contains(dir)) {
                @SuppressWarnings("unchecked")
                EnumProperty<Direction> dirProp = (EnumProperty<Direction>) enumProp;
                return state.setValue(dirProp, dir);
            }
        }
        return state;
    }

    static int insertItemCap(
            ServerLevel level, BlockPos pos, @Nullable Direction side, Item item, int amount) {
        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, pos, side);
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

    static int extractItemCap(
            ServerLevel level, BlockPos pos, @Nullable Direction side, Item item, int maxAmount) {
        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, pos, side);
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

    static long countItemCap(ServerLevel level, BlockPos pos, @Nullable Direction side, Item item) {
        ResourceHandler<ItemResource> cap = level.getCapability(Capabilities.Item.BLOCK, pos, side);
        if (cap == null) {
            return 0L;
        }
        long total = 0L;
        for (int i = 0; i < cap.size(); i++) {
            ItemResource res = cap.getResource(i);
            if (!res.isEmpty() && res.getItem() == item) {
                total += cap.getAmountAsLong(i);
            }
        }
        return total;
    }

    static int insertEnergyCap(ServerLevel level, BlockPos pos, @Nullable Direction side, int amount) {
        EnergyHandler cap = level.getCapability(Capabilities.Energy.BLOCK, pos, side);
        if (cap == null) {
            return 0;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = cap.insert(amount, tx);
            if (inserted > 0) {
                tx.commit();
            }
            return inserted;
        }
    }

    static int extractEnergyCap(ServerLevel level, BlockPos pos, @Nullable Direction side, int amount) {
        EnergyHandler cap = level.getCapability(Capabilities.Energy.BLOCK, pos, side);
        if (cap == null) {
            return 0;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = cap.extract(amount, tx);
            if (extracted > 0) {
                tx.commit();
            }
            return extracted;
        }
    }

    static long getEnergyAmount(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        EnergyHandler cap = level.getCapability(Capabilities.Energy.BLOCK, pos, side);
        return cap != null ? cap.getAmountAsLong() : 0L;
    }

    static CompoundTag snapshotBe(GameTestHelper helper, ServerLevel level, BlockPos pos, String label) {
        BlockEntity be = level.getBlockEntity(pos);
        helper.assertTrue(be != null, "FF_FAULT: Missing BlockEntity for " + label + " at " + pos);
        return be.saveWithoutMetadata(level.registryAccess());
    }

    static SealBox buildFrame(
            SingleChunkArena arena,
            BlockPos controllerPos,
            BlockPos inputPortPos,
            BlockPos outputPortPos) {
        arena.setBlock(controllerPos, FFRegistry.CONTROLLER.get());
        arena.placePort(inputPortPos, true, Direction.WEST);
        arena.placePort(outputPortPos, false, Direction.WEST);
        return SealBox.fromThreePoints(controllerPos, inputPortPos, outputPortPos);
    }

    static void clearFrame(
            SingleChunkArena arena,
            BlockPos controllerPos,
            BlockPos inputPortPos,
            BlockPos outputPortPos,
            BlockPos... extra) {
        SealDataAccess.remove(arena.level(), controllerPos);
        arena.setBlock(controllerPos, Blocks.AIR);
        arena.setBlock(inputPortPos, Blocks.AIR);
        arena.setBlock(outputPortPos, Blocks.AIR);
        for (BlockPos pos : extra) {
            arena.setBlock(pos, Blocks.AIR);
        }
    }

    static void assertBlacklistedViaCreate(
            GameTestHelper helper,
            SingleChunkArena arena,
            SealControl control,
            Block blacklistedBlock,
            String label) {
        ServerLevel level = arena.level();
        BlockPos controllerPos = arena.pos(2, 1, 2);
        BlockPos inputPortPos = arena.pos(6, 4, 2);
        BlockPos outputPortPos = arena.pos(6, 1, 6);
        BlockPos targetPos = arena.pos(4, 2, 4);

        buildFrame(arena, controllerPos, inputPortPos, outputPortPos);
        arena.setBlock(targetPos, blacklistedBlock);

        ValidationResult result = control.validateAndCreateBox(level, controllerPos);
        helper.assertFalse(result.isOk(),
                "FF_FAULT: validateAndCreateBox must reject blacklisted " + label + " at " + targetPos);
        RejectDiagnostic diag = result.error();
        helper.assertTrue(diag != null && diag.reason() == RejectReason.BLACKLISTED_BLOCK,
                "FF_FAULT: Expected BLACKLISTED_BLOCK for " + label + ", got: " + diag);
        helper.assertTrue(diag.positions().contains(targetPos),
                "FF_FAULT: Expected BLACKLISTED_BLOCK positions " + diag.positions() + " to contain " + targetPos);

        clearFrame(arena, controllerPos, inputPortPos, outputPortPos, targetPos);
    }

    static void assertExternalLeak(
            GameTestHelper helper,
            SingleChunkArena arena,
            SealControl control,
            BlockPos surfaceBePos,
            BlockState surfaceBeState,
            BlockPos externalPos,
            BlockState externalState,
            String label) {
        ServerLevel level = arena.level();
        BlockPos controllerPos = arena.pos(3, 1, 3);
        BlockPos inputPortPos = arena.pos(6, 4, 3);
        BlockPos outputPortPos = arena.pos(6, 1, 6);

        SealBox box = buildFrame(arena, controllerPos, inputPortPos, outputPortPos);
        arena.setBlock(surfaceBePos, surfaceBeState);

        Optional<RejectDiagnostic> clean = control.auditBoundary(level, box);
        helper.assertTrue(clean.isEmpty(),
                "FF_FAULT: Clean box before placing external " + label + " should pass auditBoundary, got: " + clean);

        arena.setBlock(externalPos, externalState);
        Optional<RejectDiagnostic> leak = control.auditBoundary(level, box);
        helper.assertTrue(leak.isPresent(),
                "FF_FAULT: External " + label + " touching surface BE must fail auditBoundary");
        helper.assertTrue(leak.get().reason() == RejectReason.BOUNDARY_LEAK,
                "FF_FAULT: Expected BOUNDARY_LEAK for external " + label + ", got: " + leak.get().reason());
        helper.assertTrue(leak.get().positions().contains(surfaceBePos),
                "FF_FAULT: Expected BOUNDARY_LEAK positions " + leak.get().positions()
                        + " to contain surface BE " + surfaceBePos);

        clearFrame(arena, controllerPos, inputPortPos, outputPortPos, externalPos, surfaceBePos);
    }

    static void assertValidAndClean(
            GameTestHelper helper,
            SealControl control,
            ServerLevel level,
            BlockPos controllerPos,
            SealBox box,
            String label) {
        ValidationResult res = control.validateAndCreateBox(level, controllerPos);
        helper.assertTrue(res.isOk(),
                "FF_FAULT: Expected valid box for " + label + ", got: " + res.error());
        Optional<RejectDiagnostic> audit = control.auditBoundary(level, box);
        helper.assertTrue(audit.isEmpty(),
                "FF_FAULT: Expected clean auditBoundary for " + label + ", got: " + audit);
    }
}
