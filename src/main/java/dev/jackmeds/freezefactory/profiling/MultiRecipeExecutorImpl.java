package dev.jackmeds.freezefactory.profiling;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.MultiRecipeExecutor;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import dev.jackmeds.freezefactory.api.PortLedgerAccess;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceChannelRegistry;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SealBox;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * Deterministic ordered multi-recipe black-box executor (CR-5, R3.1).
 * Executes all recipe entries in order under a single {@link Transaction#openRoot()} with nested
 * per-cycle {@link Transaction#open(TransactionContext)} rollback protection and independent progress timers.
 */
public final class MultiRecipeExecutorImpl implements MultiRecipeExecutor {
    private static final String KEY_LAST_GAME_TIME = "last_game_time";
    private static final String KEY_SLOTS = "slots";
    private static final String KEY_CONSUMED = "consumed";
    private static final String KEY_PRODUCED = "produced";
    private static final long MAX_LCM_SUMMARY_TICKS = 72_000L;

    private record SlotSnapshot(long progressTicks, long completedCycles) {
        private static final Codec<SlotSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("progress_ticks").forGetter(SlotSnapshot::progressTicks),
                Codec.LONG.fieldOf("completed_cycles").forGetter(SlotSnapshot::completedCycles)
        ).apply(i, (p, c) -> new SlotSnapshot(Math.max(0L, p), Math.max(0L, c))));
    }

    private record CompiledEntry(
            long ticks,
            Map<ItemResource, Long> itemInputs,
            Map<ItemResource, Long> itemOutputs,
            List<MultiblockDefinition.ChannelResourceSpec> nonItemInputs,
            List<MultiblockDefinition.ChannelResourceSpec> nonItemOutputs) {

        boolean hasActiveTransfers() {
            if (!itemInputs.isEmpty() || !itemOutputs.isEmpty()) {
                return ResourceChannelRegistry.isActiveChannel(ResourceChannelRegistry.ITEM_CHANNEL_ID);
            }
            for (MultiblockDefinition.ChannelResourceSpec spec : nonItemInputs) {
                if (ResourceChannelRegistry.isActiveChannel(spec.type())) {
                    return true;
                }
            }
            for (MultiblockDefinition.ChannelResourceSpec spec : nonItemOutputs) {
                if (ResourceChannelRegistry.isActiveChannel(spec.type())) {
                    return true;
                }
            }
            return false;
        }
    }

    private final List<MultiblockDefinition.MultiRecipeEntry> entries;
    private final Recipe summaryRecipe;
    private final Map<Identifier, ResourceChannelRegistry.ExecutorChannelSlot> channelSlots;
    private final List<CompiledEntry> compiledEntries;

    private long lastGameTime = -1L;
    private final long[] progressTicks;
    private final long[] completedCycles;
    private final Map<ItemResource, Long> consumed = new LinkedHashMap<>();
    private final Map<ItemResource, Long> produced = new LinkedHashMap<>();

    public MultiRecipeExecutorImpl(List<MultiblockDefinition.MultiRecipeEntry> entries) {
        this(entries, Map.of());
    }

    public MultiRecipeExecutorImpl(
            List<MultiblockDefinition.MultiRecipeEntry> entries,
            Map<Identifier, JsonElement> extraChannels) {
        Objects.requireNonNull(entries, "entries");
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("MultiRecipeExecutorImpl requires at least one MultiRecipeEntry");
        }
        this.entries = List.copyOf(entries);
        this.summaryRecipe = summarizeItemRecipe(this.entries);
        this.channelSlots = ResourceChannelRegistry.createExecutorSlotsFor(this.entries, extraChannels);
        this.compiledEntries = compileEntries(this.entries);
        this.progressTicks = new long[this.entries.size()];
        this.completedCycles = new long[this.entries.size()];
    }

    private static List<CompiledEntry> compileEntries(List<MultiblockDefinition.MultiRecipeEntry> entries) {
        List<CompiledEntry> list = new ArrayList<>(entries.size());
        for (MultiblockDefinition.MultiRecipeEntry entry : entries) {
            Map<ItemResource, Long> inItems = new LinkedHashMap<>();
            List<MultiblockDefinition.ChannelResourceSpec> nonItemIn = new ArrayList<>();
            for (MultiblockDefinition.ChannelResourceSpec spec : entry.inputs()) {
                if (spec.type().equals(ResourceChannelRegistry.ITEM_CHANNEL_ID) && spec.resource().isPresent()) {
                    inItems.merge(spec.resource().get(), spec.count(), Long::sum);
                } else {
                    nonItemIn.add(spec);
                }
            }
            Map<ItemResource, Long> outItems = new LinkedHashMap<>();
            List<MultiblockDefinition.ChannelResourceSpec> nonItemOut = new ArrayList<>();
            for (MultiblockDefinition.ChannelResourceSpec spec : entry.outputs()) {
                if (spec.type().equals(ResourceChannelRegistry.ITEM_CHANNEL_ID) && spec.resource().isPresent()) {
                    outItems.merge(spec.resource().get(), spec.count(), Long::sum);
                } else {
                    nonItemOut.add(spec);
                }
            }
            list.add(new CompiledEntry(
                    entry.ticks(),
                    Map.copyOf(inItems),
                    Map.copyOf(outItems),
                    List.copyOf(nonItemIn),
                    List.copyOf(nonItemOut)));
        }
        return List.copyOf(list);
    }

    /** Computes a legacy-compatible {@link Recipe} summary for {@link SealBox#activeRecipe()} and Jade UI. */
    public static Recipe summarizeItemRecipe(List<MultiblockDefinition.MultiRecipeEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("entries must not be empty");
        }
        if (entries.size() == 1) {
            return entries.getFirst().toItemRecipe();
        }
        BigInteger lcm = BigInteger.ONE;
        boolean lcmWithinLimit = true;
        for (MultiblockDefinition.MultiRecipeEntry entry : entries) {
            BigInteger t = BigInteger.valueOf(entry.ticks());
            lcm = lcm.divide(lcm.gcd(t)).multiply(t);
            if (lcm.compareTo(BigInteger.valueOf(MAX_LCM_SUMMARY_TICKS)) > 0) {
                lcmWithinLimit = false;
                break;
            }
        }
        if (lcmWithinLimit) {
            long lcmTicks = lcm.longValueExact();
            try {
                Map<ItemResource, Long> totalIn = new LinkedHashMap<>();
                Map<ItemResource, Long> totalOut = new LinkedHashMap<>();
                for (MultiblockDefinition.MultiRecipeEntry entry : entries) {
                    long scale = lcmTicks / entry.ticks();
                    Recipe r = entry.toItemRecipe();
                    for (Map.Entry<ItemResource, Long> e : r.inputs().entrySet()) {
                        long scaled = Math.multiplyExact(e.getValue(), scale);
                        totalIn.merge(e.getKey(), scaled, Math::addExact);
                    }
                    for (Map.Entry<ItemResource, Long> e : r.outputs().entrySet()) {
                        long scaled = Math.multiplyExact(e.getValue(), scale);
                        totalOut.merge(e.getKey(), scaled, Math::addExact);
                    }
                }
                return new Recipe(totalIn, totalOut, lcmTicks);
            } catch (ArithmeticException ignored) {
                // Fall back to first non-empty entry below.
            }
        }
        for (MultiblockDefinition.MultiRecipeEntry entry : entries) {
            Recipe candidate = entry.toItemRecipe();
            if (!candidate.inputs().isEmpty() || !candidate.outputs().isEmpty()) {
                return candidate;
            }
        }
        return entries.getFirst().toItemRecipe();
    }

    @Override
    public Recipe recipe() {
        return summaryRecipe;
    }

    @Override
    public List<MultiblockDefinition.MultiRecipeEntry> entries() {
        return entries;
    }

    @Override
    public Map<Identifier, ResourceChannelRegistry.ExecutorChannelSlot> channelSlots() {
        return channelSlots;
    }

    @Override
    public long completedCycles(int recipeIndex) {
        return completedCycles[recipeIndex];
    }

    @Override
    public long progressTicks(int recipeIndex) {
        return progressTicks[recipeIndex];
    }

    @Override
    public long totalProgressTicks() {
        long sum = 0L;
        for (long t : progressTicks) {
            sum = saturatingAdd(sum, t);
        }
        return sum;
    }

    public Map<ItemResource, Long> consumedTotals() {
        return Map.copyOf(consumed);
    }

    public Map<ItemResource, Long> producedTotals() {
        return Map.copyOf(produced);
    }

    @Override
    public boolean tickPoll(ServerLevel level, SealBox box, long gameTime) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(box, "box");

        int pollTicks = Math.max(1, FFConfig.pollTicks());
        int backlogPolls = Math.max(1, FFConfig.backlogPolls());

        long dt;
        if (lastGameTime < 0L) {
            dt = pollTicks;
        } else {
            long elapsed = gameTime - lastGameTime;
            if (elapsed < pollTicks) {
                if (elapsed < 0L) {
                    lastGameTime = gameTime;
                }
                return false;
            }
            long maxStep = (long) pollTicks * (long) backlogPolls;
            dt = Math.clamp(elapsed, 0L, maxStep);
        }
        long candidateLastGameTime = gameTime;

        if (!(level.getBlockEntity(box.inputPortPos()) instanceof PortLedgerAccess)
                || !(level.getBlockEntity(box.outputPortPos()) instanceof PortLedgerAccess)) {
            lastGameTime = candidateLastGameTime;
            return false;
        }

        long[] stagedProgress = progressTicks.clone();
        long[] stagedCycles = completedCycles.clone();
        Map<ItemResource, Long> stagedConsumed = new LinkedHashMap<>(consumed);
        Map<ItemResource, Long> stagedProduced = new LinkedHashMap<>(produced);
        boolean anyTransferCommitted = false;

        try (Transaction rootTx = Transaction.openRoot()) {
            for (int i = 0; i < compiledEntries.size(); i++) {
                CompiledEntry entry = compiledEntries.get(i);
                long candidate = saturatingAdd(stagedProgress[i], dt);
                long entryTicks = entry.ticks();
                if (candidate < entryTicks) {
                    stagedProgress[i] = candidate;
                    continue;
                }
                if (!entry.hasActiveTransfers()) {
                    stagedProgress[i] = candidate % entryTicks;
                    continue;
                }

                long maxCycles = candidate / entryTicks;
                long executed = 0L;
                while (executed < maxCycles) {
                    try (Transaction cycleTx = Transaction.open(rootTx)) {
                        if (!executeCycle(level, box, entry, cycleTx)) {
                            break;
                        }
                        cycleTx.commit();
                        for (Map.Entry<ItemResource, Long> in : entry.itemInputs().entrySet()) {
                            stagedConsumed.merge(in.getKey(), in.getValue(), Long::sum);
                        }
                        for (Map.Entry<ItemResource, Long> out : entry.itemOutputs().entrySet()) {
                            stagedProduced.merge(out.getKey(), out.getValue(), Long::sum);
                        }
                        executed++;
                        anyTransferCommitted = true;
                    }
                }

                stagedCycles[i] = saturatingAdd(stagedCycles[i], executed);
                if (executed == maxCycles) {
                    stagedProgress[i] = candidate % entryTicks;
                } else if (executed > 0L) {
                    stagedProgress[i] = 0L;
                }
            }
            rootTx.commit();
        }

        this.lastGameTime = candidateLastGameTime;
        System.arraycopy(stagedProgress, 0, this.progressTicks, 0, this.progressTicks.length);
        System.arraycopy(stagedCycles, 0, this.completedCycles, 0, this.completedCycles.length);
        this.consumed.clear();
        this.consumed.putAll(stagedConsumed);
        this.produced.clear();
        this.produced.putAll(stagedProduced);
        return anyTransferCommitted;
    }

    private static boolean executeCycle(
            ServerLevel level,
            SealBox box,
            CompiledEntry entry,
            TransactionContext cycleTx) {
        boolean anyExecuted = false;
        if (ResourceChannelRegistry.isActiveChannel(ResourceChannelRegistry.ITEM_CHANNEL_ID)) {
            for (Map.Entry<ItemResource, Long> in : entry.itemInputs().entrySet()) {
                if (!extractItemExact(level, box.inputPortPos(), in.getKey(), in.getValue(), cycleTx)) {
                    return false;
                }
                anyExecuted = true;
            }
            for (Map.Entry<ItemResource, Long> out : entry.itemOutputs().entrySet()) {
                if (!insertItemExact(level, box.outputPortPos(), out.getKey(), out.getValue(), cycleTx)) {
                    return false;
                }
                anyExecuted = true;
            }
        }
        for (MultiblockDefinition.ChannelResourceSpec spec : entry.nonItemInputs()) {
            if (!ResourceChannelRegistry.isActiveChannel(spec.type())) {
                continue;
            }
            if (!executeNonItemSpec(level, box.inputPortPos(), spec, true, cycleTx)) {
                return false;
            }
            anyExecuted = true;
        }
        for (MultiblockDefinition.ChannelResourceSpec spec : entry.nonItemOutputs()) {
            if (!ResourceChannelRegistry.isActiveChannel(spec.type())) {
                continue;
            }
            if (!executeNonItemSpec(level, box.outputPortPos(), spec, false, cycleTx)) {
                return false;
            }
            anyExecuted = true;
        }
        return anyExecuted;
    }

    private static boolean extractItemExact(
            ServerLevel level,
            BlockPos portPos,
            ItemResource resource,
            long amount,
            TransactionContext tx) {
        long remaining = amount;
        while (remaining > 0L) {
            int want = (int) Math.min(Integer.MAX_VALUE, remaining);
            long got = ResourceChannelRegistry.ITEM_CHANNEL.extract(level, portPos, null, resource, want, tx);
            if (got < want) {
                return false;
            }
            remaining -= got;
        }
        return true;
    }

    private static boolean insertItemExact(
            ServerLevel level,
            BlockPos portPos,
            ItemResource resource,
            long amount,
            TransactionContext tx) {
        long remaining = amount;
        while (remaining > 0L) {
            int want = (int) Math.min(Integer.MAX_VALUE, remaining);
            long put = ResourceChannelRegistry.ITEM_CHANNEL.insert(level, portPos, null, resource, want, tx);
            if (put < want) {
                return false;
            }
            remaining -= put;
        }
        return true;
    }

    private static boolean executeNonItemSpec(
            ServerLevel level,
            BlockPos portPos,
            MultiblockDefinition.ChannelResourceSpec spec,
            boolean extract,
            TransactionContext tx) {
        if (spec.fluid().isPresent()) {
            var handlerOpt = ResourceChannelRegistry.get(spec.type(), FluidResource.class);
            if (handlerOpt.isPresent()) {
                var handler = handlerOpt.get();
                long transferred = extract
                        ? handler.extract(level, portPos, null, spec.fluid().get(), spec.count(), tx)
                        : handler.insert(level, portPos, null, spec.fluid().get(), spec.count(), tx);
                return transferred == spec.count();
            }
        }
        var longHandlerOpt = ResourceChannelRegistry.get(spec.type(), Long.class);
        if (longHandlerOpt.isPresent()) {
            var handler = longHandlerOpt.get();
            long transferred = extract
                    ? handler.extract(level, portPos, null, spec.count(), spec.count(), tx)
                    : handler.insert(level, portPos, null, spec.count(), spec.count(), tx);
            return transferred == spec.count();
        }
        return false;
    }

    private static long saturatingAdd(long a, long b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }

    @Override
    public void saveState(ValueOutput output) {
        Objects.requireNonNull(output, "output");
        output.putLong(KEY_LAST_GAME_TIME, lastGameTime);
        List<SlotSnapshot> slots = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            slots.add(new SlotSnapshot(progressTicks[i], completedCycles[i]));
        }
        output.store(KEY_SLOTS, SlotSnapshot.CODEC.listOf(), slots);
        output.store(KEY_CONSUMED, ResourceCounts.CODEC, ResourceCounts.normalize(consumed));
        output.store(KEY_PRODUCED, ResourceCounts.CODEC, ResourceCounts.normalize(produced));
    }

    @Override
    public void loadState(ValueInput input) {
        Objects.requireNonNull(input, "input");
        this.lastGameTime = input.getLongOr(KEY_LAST_GAME_TIME, -1L);
        Arrays.fill(this.progressTicks, 0L);
        Arrays.fill(this.completedCycles, 0L);
        input.read(KEY_SLOTS, SlotSnapshot.CODEC.listOf()).ifPresent(slots -> {
            int count = Math.min(slots.size(), entries.size());
            for (int i = 0; i < count; i++) {
                this.progressTicks[i] = Math.max(0L, slots.get(i).progressTicks());
                this.completedCycles[i] = Math.max(0L, slots.get(i).completedCycles());
            }
        });
        this.consumed.clear();
        input.read(KEY_CONSUMED, ResourceCounts.CODEC).ifPresent(this.consumed::putAll);
        this.produced.clear();
        input.read(KEY_PRODUCED, ResourceCounts.CODEC).ifPresent(this.produced::putAll);
    }
}
