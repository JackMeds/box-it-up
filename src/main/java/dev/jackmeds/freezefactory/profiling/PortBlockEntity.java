package dev.jackmeds.freezefactory.profiling;

import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealState;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * 9-slot proxy port (PLAN §2.5.1), shared by input_port and output_port.
 * <ul>
 *   <li>input_port: outer faces insert-only; inner face read-only; while the owning box is PREWARM/SAMPLING the
 *       server tick pushes up to {@link #PUSH_PER_TICK} items into the in-box neighbour, counting {@code In[r]}.</li>
 *   <li>output_port: inner face insert-only, counting {@code Out[r]}; outer faces extract-only.</li>
 *   <li>null side: read-only view (no face can bypass the ledger).</li>
 * </ul>
 */
public class PortBlockEntity extends BlockEntity implements PortLedgerAccess {
    public static final int SLOTS = 9;
    public static final int PUSH_PER_TICK = 64;

    private final ItemStacksResourceHandler buffer = new ItemStacksResourceHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int index, ItemStack previousContents) {
            setChanged();
        }
    };
    private final Ledger ledger = new Ledger();
    private final ResourceHandler<ItemResource> readOnlyView = new FaceView(false, false, false);
    private final ResourceHandler<ItemResource> insertOnlyView = new FaceView(true, false, false);
    private final ResourceHandler<ItemResource> extractOnlyView = new FaceView(false, true, false);
    private final ResourceHandler<ItemResource> ledgerInsertView = new FaceView(true, false, true);

    private boolean hasTicked;
    private boolean emptyLastTick = true;
    private boolean fullLastTick;

    public PortBlockEntity(BlockPos worldPosition, BlockState blockState) {
        super(FFRegistry.PORT_BE.get(), worldPosition, blockState);
    }

    // ---------------------------------------------------------------- capability

    /** Capability provider for {@code Capabilities.Item.BLOCK} (registered in {@code FFRegistry}). */
    public ResourceHandler<ItemResource> getSidedHandler(@Nullable Direction side) {
        if (side == null) {
            return readOnlyView;
        }
        boolean inner = side == getInnerFacing();
        if (isInputPort()) {
            return inner ? readOnlyView : insertOnlyView;
        }
        return inner ? ledgerInsertView : extractOnlyView;
    }

    // ---------------------------------------------------------------- PortLedgerAccess

    @Override
    public boolean isInputPort() {
        return getBlockState().getBlock() instanceof PortBlock port && port.isInput();
    }

    @Override
    public Direction getInnerFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(PortBlock.FACING) ? state.getValue(PortBlock.FACING) : Direction.NORTH;
    }

    @Override
    public ResourceHandler<ItemResource> getBufferHandler() {
        return buffer;
    }

    @Override
    public Map<ItemResource, Long> getLedgerCounts() {
        return ResourceCounts.normalize(ledger.counts);
    }

    @Override
    public void resetLedger() {
        ledger.counts.clear();
        setChanged();
    }

    @Override
    public boolean wasBufferEmptyLastTick() {
        return hasTicked ? emptyLastTick : computeEmpty();
    }

    @Override
    public boolean wasBufferFullLastTick() {
        return hasTicked ? fullLastTick : computeFull();
    }

    // ---------------------------------------------------------------- ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, PortBlockEntity port) {
        port.hasTicked = true;
        port.emptyLastTick = port.computeEmpty();
        port.fullLastTick = port.computeFull();
        if (port.isInputPort() && !port.emptyLastTick) {
            Optional<SealBox> box = FFServices.query().boxAt(level, pos);
            boolean isSealed = box.isPresent() && box.get().state() == SealState.SEALED;
            if (!isSealed) {
                boolean recordLedger = box.isPresent()
                        && box.get().inputPortPos().equals(pos)
                        && box.get().state().isProfiling();
                port.pushInto(level, PUSH_PER_TICK, recordLedger);
            }
        }
    }

    /**
     * Moves up to {@code budget} items into the neighbour behind the inner face, in one root transaction, recording
     * {@code In[r]} for every moved item. Returns the number of items moved.
     */
    public int pushInto(Level level, int budget) {
        return pushInto(level, budget, true);
    }

    public int pushInto(Level level, int budget, boolean recordLedger) {
        Direction facing = getInnerFacing();
        ResourceHandler<ItemResource> target = level.getCapability(Capabilities.Item.BLOCK,
                worldPosition.relative(facing), facing.getOpposite());
        if (target == null) {
            return 0;
        }
        int moved = 0;
        try (Transaction tx = Transaction.openRoot()) {
            for (int i = 0; i < buffer.size() && moved < budget; i++) {
                ItemResource resource = buffer.getResource(i);
                int amount = buffer.getAmountAsInt(i);
                if (resource.isEmpty() || amount <= 0) {
                    continue;
                }
                int want = Math.min(amount, budget - moved);
                int inserted = target.insert(resource, want, tx);
                if (inserted <= 0) {
                    continue;
                }
                int extracted = buffer.extract(i, resource, inserted, tx);
                if (extracted != inserted) {
                    return 0;
                }
                if (recordLedger) {
                    ledger.add(resource, extracted, tx);
                }
                moved += extracted;
            }
            if (moved > 0) {
                tx.commit();
            }
        }
        return moved;
    }

    private boolean computeEmpty() {
        for (int i = 0; i < buffer.size(); i++) {
            if (buffer.getAmountAsLong(i) > 0) {
                return false;
            }
        }
        return true;
    }

    private boolean computeFull() {
        for (int i = 0; i < buffer.size(); i++) {
            ItemResource r = buffer.getResource(i);
            if (r.isEmpty() || buffer.getAmountAsLong(i) < buffer.getCapacityAsLong(i, r)) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- persistence / removal

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        buffer.deserialize(input.childOrEmpty("buffer"));
        emptyLastTick = computeEmpty();
        fullLastTick = computeFull();
        ledger.counts.clear();
        input.read("ledger", ResourceCounts.CODEC).ifPresent(ledger.counts::putAll);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        buffer.serialize(output.child("buffer"));
        output.store("ledger", ResourceCounts.CODEC, ResourceCounts.normalize(ledger.counts));
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null) {
            return;
        }
        for (int i = 0; i < buffer.size(); i++) {
            ItemResource r = buffer.getResource(i);
            int amount = buffer.getAmountAsInt(i);
            if (!r.isEmpty() && amount > 0) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), r.toStack(amount));
            }
        }
    }

    // ---------------------------------------------------------------- internals

    /** Transactional ledger: changes inside an aborted transaction are reverted. */
    private final class Ledger extends SnapshotJournal<Map<ItemResource, Long>> {
        final LinkedHashMap<ItemResource, Long> counts = new LinkedHashMap<>();

        void add(ItemResource resource, long amount, TransactionContext tx) {
            updateSnapshots(tx);
            counts.merge(resource, amount, Long::sum);
        }

        @Override
        protected Map<ItemResource, Long> createSnapshot() {
            return new LinkedHashMap<>(counts);
        }

        @Override
        protected void revertToSnapshot(Map<ItemResource, Long> snapshot) {
            counts.clear();
            counts.putAll(snapshot);
        }

        @Override
        protected void onRootCommit(Map<ItemResource, Long> originalState) {
            setChanged();
        }
    }

    /** Face-restricted view over {@link #buffer}. */
    private final class FaceView implements ResourceHandler<ItemResource> {
        private final boolean allowInsert;
        private final boolean allowExtract;
        private final boolean countInsert;

        FaceView(boolean allowInsert, boolean allowExtract, boolean countInsert) {
            this.allowInsert = allowInsert;
            this.allowExtract = allowExtract;
            this.countInsert = countInsert;
        }

        @Override
        public int size() {
            return buffer.size();
        }

        @Override
        public ItemResource getResource(int index) {
            return buffer.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            return buffer.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            return buffer.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return allowInsert && buffer.isValid(index, resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            if (!allowInsert) {
                return 0;
            }
            int inserted = buffer.insert(index, resource, amount, transaction);
            if (countInsert && inserted > 0) {
                ledger.add(resource, inserted, transaction);
            }
            return inserted;
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return allowExtract ? buffer.extract(index, resource, amount, transaction) : 0;
        }
    }
}
