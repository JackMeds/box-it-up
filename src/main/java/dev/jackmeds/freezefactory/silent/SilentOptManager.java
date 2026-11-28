package dev.jackmeds.freezefactory.silent;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ChunkSilentData;
import dev.jackmeds.freezefactory.api.ConservationResult;
import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.Recipe;
import dev.jackmeds.freezefactory.api.ResourceCounts;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SilentMode;
import dev.jackmeds.freezefactory.api.SilentNodeInfo;
import dev.jackmeds.freezefactory.api.SilentQuery;
import dev.jackmeds.freezefactory.core.AssemblerBlockEntity;
import dev.jackmeds.freezefactory.core.ControllerBlockEntity;
import dev.jackmeds.freezefactory.core.SealWrenchItem;
import dev.jackmeds.freezefactory.profiling.PortBlockEntity;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import dev.jackmeds.freezefactory.server.FreezeEngine;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/**
 * Dual-tier zero-config silent auto-takeover manager (CR-3):
 * <ul>
 *   <li><b>L1</b>: idle/full containers &amp; machines sleep via cold-path {@link FreezeEngine#freezeSingleTicker}.</li>
 *   <li><b>L2-A</b>: steady single furnaces virtualize into exact stepped computation.</li>
 *   <li><b>L2-B</b>: small connected clusters without controller/ports sample behind the scenes via external chest
 *       deltas and execute atomically via {@code Transaction}.</li>
 *   <li><b>Wake-on-touch</b>: any player interaction, neighbor update, piston, explosion, or supply change wakes
 *       affected nodes immediately with zero item/progress loss and zero curtain obstruction.</li>
 * </ul>
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class SilentOptManager implements SilentQuery {
    public static final SilentOptManager INSTANCE = new SilentOptManager();

    private static final double EPS = 1e-9;

    record BoundaryEndpoint(BlockPos pos, Direction faceTowardCluster) {
    }

    private static final class ObserveTrack {
        long idleFingerprint;
        long idleStartTick;
        @Nullable Recipe activeRecipe;
        long activeStartTick;
    }

    private static final class L1Entry {
        final BlockPos pos;
        long fingerprint;
        long lastProbeTick;

        L1Entry(BlockPos pos, long fingerprint, long now) {
            this.pos = pos;
            this.fingerprint = fingerprint;
            this.lastProbeTick = now;
        }
    }

    private static final class L2FurnaceEntry {
        final BlockPos pos;
        Recipe recipe;
        long lastTick;

        L2FurnaceEntry(BlockPos pos, Recipe recipe, long now) {
            this.pos = pos;
            this.recipe = recipe;
            this.lastTick = now;
        }
    }

    private static final class ClusterSampler {
        final BlockPos anchor;
        final Set<BlockPos> members;
        final List<BoundaryEndpoint> inputs;
        final List<BoundaryEndpoint> outputs;
        long windowStartTick;
        Map<ItemResource, Long> sCluster0 = Map.of();
        Map<ItemResource, Long> sIn0 = Map.of();
        Map<ItemResource, Long> sOut0 = Map.of();
        @Nullable ConservationResult prevWindow;
        long prevWindowTicks;

        ClusterSampler(BlockPos anchor, Set<BlockPos> members, List<BoundaryEndpoint> inputs,
                List<BoundaryEndpoint> outputs, long now) {
            this.anchor = anchor;
            this.members = Set.copyOf(members);
            this.inputs = List.copyOf(inputs);
            this.outputs = List.copyOf(outputs);
            this.windowStartTick = now;
        }
    }

    static final class L2ClusterEntry {
        final BlockPos anchor;
        final Set<BlockPos> members;
        final List<BoundaryEndpoint> inputContainers;
        final List<BoundaryEndpoint> outputContainers;
        final Recipe recipe;
        long lastExecTick = -1L;
        long accTicks;
        final Map<ItemResource, Long> consumed = new LinkedHashMap<>();
        final Map<ItemResource, Long> produced = new LinkedHashMap<>();

        L2ClusterEntry(BlockPos anchor, Set<BlockPos> members, List<BoundaryEndpoint> inputContainers,
                List<BoundaryEndpoint> outputContainers, Recipe recipe) {
            this.anchor = anchor;
            this.members = Set.copyOf(members);
            this.inputContainers = List.copyOf(inputContainers);
            this.outputContainers = List.copyOf(outputContainers);
            this.recipe = recipe;
        }
    }

    private static final class LevelState {
        long lastScanTick = Long.MIN_VALUE;
        final Map<BlockPos, Long> cooldownUntil = new HashMap<>();
        final Map<BlockPos, ObserveTrack> observers = new HashMap<>();
        final Map<BlockPos, L1Entry> l1 = new HashMap<>();
        final Map<BlockPos, L2FurnaceEntry> l2Furnaces = new HashMap<>();
        final Map<BlockPos, ClusterSampler> samplers = new HashMap<>();
        final Map<BlockPos, L2ClusterEntry> l2Clusters = new HashMap<>();
        final Map<BlockPos, BlockPos> memberToAnchor = new HashMap<>();
        final Map<BlockPos, Set<BlockPos>> extContainerToAnchors = new HashMap<>();
        final Set<Long> dirtySyncChunks = new HashSet<>();
    }

    private static final Map<ResourceKey<Level>, LevelState> LEVELS = new ConcurrentHashMap<>();

    static {
        registerServices();
    }

    private SilentOptManager() {
    }

    public static void registerServices() {
        FFServices.registerSilentQuery(INSTANCE);
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        registerServices();
    }

    private static LevelState stateOf(ServerLevel level) {
        return LEVELS.computeIfAbsent(level.dimension(), k -> new LevelState());
    }

    // ------------------------------------------------------------------ SilentQuery API

    @Override
    public Optional<SilentNodeInfo> inspect(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            return dev.jackmeds.freezefactory.api.ClientSilentView.nodeAt(level.dimension(), pos);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return Optional.empty();
        }
        LevelState st = LEVELS.get(serverLevel.dimension());
        if (st != null) {
            L1Entry l1 = st.l1.get(pos);
            if (l1 != null) {
                return Optional.of(new SilentNodeInfo(pos, SilentMode.L1_IDLE_SLEEP, pos, 1, Optional.empty()));
            }
            L2FurnaceEntry f = st.l2Furnaces.get(pos);
            if (f != null) {
                return Optional.of(new SilentNodeInfo(pos, SilentMode.L2_ACTIVE_VIRTUAL, pos, 1, Optional.of(f.recipe)));
            }
            BlockPos anchor = st.memberToAnchor.get(pos);
            if (anchor != null) {
                L2ClusterEntry c = st.l2Clusters.get(anchor);
                if (c != null) {
                    return Optional.of(new SilentNodeInfo(pos, SilentMode.L2_ACTIVE_VIRTUAL, anchor, c.members.size(),
                            Optional.of(c.recipe)));
                }
            }
        }
        if (isExempt(level, pos)) {
            return Optional.of(new SilentNodeInfo(pos, SilentMode.EXEMPT, pos, 1, Optional.empty()));
        }
        return Optional.empty();
    }

    @Override
    public boolean isExempt(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            return dev.jackmeds.freezefactory.api.ClientSilentView.isExempt(level.dimension(), pos);
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getData(FFRegistry.SILENT_CHUNK_DATA).isExempt(pos);
    }

    @Override
    public boolean toggleExempt(ServerLevel level, BlockPos pos) {
        BlockPos immutable = pos.immutable();
        LevelChunk chunk = level.getChunkAt(immutable);
        ChunkSilentData next = chunk.getData(FFRegistry.SILENT_CHUNK_DATA).toggleExempt(immutable);
        boolean exemptNow = next.isExempt(immutable);
        if (exemptNow) {
            wakeAt(level, immutable, false);
        }
        chunk.setData(FFRegistry.SILENT_CHUNK_DATA, next);
        chunk.markUnsaved();
        chunk.syncData(FFRegistry.SILENT_CHUNK_DATA);
        return exemptNow;
    }

    @Override
    public boolean isSilentFrozen(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            return dev.jackmeds.freezefactory.api.ClientSilentView.nodeAt(level.dimension(), pos)
                    .map(n -> n.mode().isFrozenMode()).orElse(false);
        }
        LevelState st = LEVELS.get(level.dimension());
        if (st == null) {
            return false;
        }
        return st.l1.containsKey(pos) || st.l2Furnaces.containsKey(pos) || st.memberToAnchor.containsKey(pos);
    }

    @Override
    public void wakeAt(ServerLevel level, BlockPos pos, boolean withCooldown) {
        LevelState st = LEVELS.get(level.dimension());
        if (st == null) {
            return;
        }
        long now = level.getGameTime();
        long cd = withCooldown ? now + Math.max(0, FFConfig.silentWakeCooldownTicks()) : 0L;

        if (withCooldown) {
            st.cooldownUntil.put(pos.immutable(), cd);
            st.observers.remove(pos);
        }

        if (st.l1.remove(pos) != null) {
            thawPos(level, st, pos);
        }
        L2FurnaceEntry f = st.l2Furnaces.remove(pos);
        if (f != null) {
            catchUpAndThawFurnace(level, st, f, now);
        }

        BlockPos clusterAnchor = st.memberToAnchor.get(pos);
        if (clusterAnchor != null) {
            wakeCluster(level, st, clusterAnchor, withCooldown, now);
        }

        Set<BlockPos> linkedAnchors = st.extContainerToAnchors.get(pos);
        if (linkedAnchors != null && !linkedAnchors.isEmpty()) {
            for (BlockPos anchor : List.copyOf(linkedAnchors)) {
                wakeCluster(level, st, anchor, withCooldown, now);
            }
        }

        // Also drop any active sampler containing this pos or its external container
        if (!st.samplers.isEmpty()) {
            List<BlockPos> drop = new ArrayList<>();
            for (Map.Entry<BlockPos, ClusterSampler> e : st.samplers.entrySet()) {
                ClusterSampler s = e.getValue();
                if (s.members.contains(pos) || hasEndpoint(s.inputs, pos) || hasEndpoint(s.outputs, pos)) {
                    drop.add(e.getKey());
                }
            }
            drop.forEach(st.samplers::remove);
        }

        flushDirtySync(level, st);
    }

    @Override
    public void wakeBox(ServerLevel level, SealBox box) {
        LevelState st = LEVELS.get(level.dimension());
        if (st == null) {
            return;
        }
        for (BlockPos p : box.allPositions()) {
            wakeAt(level, p.immutable(), false);
        }
    }

    @Override
    public int wakeAll(ServerLevel level) {
        LevelState st = LEVELS.get(level.dimension());
        if (st == null) {
            return 0;
        }
        long now = level.getGameTime();
        int count = 0;
        for (BlockPos p : List.copyOf(st.l1.keySet())) {
            st.l1.remove(p);
            thawPos(level, st, p);
            count++;
        }
        for (BlockPos p : List.copyOf(st.l2Furnaces.keySet())) {
            L2FurnaceEntry f = st.l2Furnaces.remove(p);
            if (f != null) {
                catchUpAndThawFurnace(level, st, f, now);
                count++;
            }
        }
        for (BlockPos anchor : List.copyOf(st.l2Clusters.keySet())) {
            L2ClusterEntry c = st.l2Clusters.get(anchor);
            if (c != null) {
                count += c.members.size();
                wakeCluster(level, st, anchor, false, now);
            }
        }
        st.samplers.clear();
        st.observers.clear();
        flushDirtySync(level, st);
        return count;
    }

    @Override
    public SilentStats stats(ServerLevel level) {
        LevelState st = LEVELS.get(level.dimension());
        int l1Count = st != null ? st.l1.size() : 0;
        int l2Clusters = st != null ? st.l2Clusters.size() : 0;
        int l2Blocks = st != null ? (st.l2Furnaces.size() + st.memberToAnchor.size()) : 0;
        if (st != null && !st.l2Furnaces.isEmpty()) {
            l2Clusters += st.l2Furnaces.size();
        }
        int[] exempt = {0};
        level.getChunkSource().chunkMap.forEachReadyToSendChunk(chunk ->
                exempt[0] += chunk.getData(FFRegistry.SILENT_CHUNK_DATA).exemptPositions().size());
        return new SilentStats(l1Count, l2Clusters, l2Blocks, exempt[0]);
    }

    // ------------------------------------------------------------------ main tick loop

    @SubscribeEvent
    public static void onLevelTickPost(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        LevelState st = stateOf(level);
        if (!FFConfig.silentEnabled()) {
            if (!st.l1.isEmpty() || !st.l2Furnaces.isEmpty() || !st.l2Clusters.isEmpty() || !st.samplers.isEmpty()) {
                INSTANCE.wakeAll(level);
            }
            return;
        }

        long now = level.getGameTime();
        // 1. Step L2-A virtualized single furnaces every pollTicks
        tickL2Furnaces(level, st, now);
        // 2. Step L2-B background cluster samplers & virtualized clusters
        tickSamplers(level, st, now);
        tickL2Clusters(level, st, now);
        // 3. Lightweight probe of L1 sleeping nodes
        probeL1(level, st, now);
        // 4. Periodic scan for new L1 / L2 candidates
        int scanInterval = Math.max(1, FFConfig.silentScanIntervalTicks());
        if (st.lastScanTick == Long.MIN_VALUE || now - st.lastScanTick >= scanInterval || now < st.lastScanTick) {
            st.lastScanTick = now;
            scanChunks(level, st, now);
        }
        flushDirtySync(level, st);
    }

    private static void tickL2Furnaces(ServerLevel level, LevelState st, long now) {
        if (st.l2Furnaces.isEmpty()) {
            return;
        }
        int pollTicks = Math.max(1, FFConfig.pollTicks());
        for (BlockPos pos : List.copyOf(st.l2Furnaces.keySet())) {
            L2FurnaceEntry entry = st.l2Furnaces.get(pos);
            if (entry == null) {
                continue;
            }
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace) || furnace.isRemoved()) {
                st.l2Furnaces.remove(pos);
                thawPos(level, st, pos);
                continue;
            }
            long dt = now - entry.lastTick;
            if (dt < pollTicks) {
                if (dt < 0L) {
                    entry.lastTick = now;
                }
                continue;
            }
            entry.lastTick = now;
            if (!SilentVirtualKernels.stepVirtualFurnace(level, pos, furnace, dt)) {
                st.l2Furnaces.remove(pos);
                st.cooldownUntil.put(pos, now + Math.max(0, FFConfig.silentWakeCooldownTicks()));
                thawPos(level, st, pos);
            } else {
                Recipe refreshed = SilentVirtualKernels.inspectActiveFurnaceRecipe(level, furnace);
                if (refreshed != null && !refreshed.equals(entry.recipe)) {
                    entry.recipe = refreshed;
                    st.dirtySyncChunks.add(ChunkPos.pack(pos));
                }
            }
        }
    }

    private static void tickL2Clusters(ServerLevel level, LevelState st, long now) {
        if (st.l2Clusters.isEmpty()) {
            return;
        }
        for (BlockPos anchor : List.copyOf(st.l2Clusters.keySet())) {
            L2ClusterEntry cluster = st.l2Clusters.get(anchor);
            if (cluster == null) {
                continue;
            }
            boolean allLoaded = true;
            for (BlockPos m : cluster.members) {
                if (!level.isLoaded(m) || level.getBlockEntity(m) == null) {
                    allLoaded = false;
                    break;
                }
            }
            if (!allLoaded) {
                wakeCluster(level, st, anchor, true, now);
                continue;
            }
            int res = SilentVirtualKernels.executeClusterPoll(level, cluster, now);
            if (res < 0) {
                // Input starved or output full -> wake cluster seamlessly so machines settle naturally
                wakeCluster(level, st, anchor, true, now);
            }
        }
    }

    private static void probeL1(ServerLevel level, LevelState st, long now) {
        if (st.l1.isEmpty()) {
            return;
        }
        int probeTicks = Math.max(1, FFConfig.silentL1ProbeTicks());
        for (BlockPos pos : List.copyOf(st.l1.keySet())) {
            L1Entry entry = st.l1.get(pos);
            if (entry == null || now - entry.lastProbeTick < probeTicks) {
                continue;
            }
            entry.lastProbeTick = now;
            if (!level.isLoaded(pos)) {
                st.l1.remove(pos);
                st.dirtySyncChunks.add(ChunkPos.pack(pos));
                continue;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null || be.isRemoved() || FFServices.query().boxAt(level, pos).isPresent()) {
                st.l1.remove(pos);
                thawPos(level, st, pos);
                continue;
            }
            long fp = SilentVirtualKernels.computeNodeFingerprint(level, pos, be);
            if (fp != entry.fingerprint) {
                st.l1.remove(pos);
                thawPos(level, st, pos);
            }
        }
    }

    private static void scanChunks(ServerLevel level, LevelState st, long now) {
        st.cooldownUntil.entrySet().removeIf(e -> now >= e.getValue());
        int idleThreshold = Math.max(5, FFConfig.silentIdleThresholdTicks());
        int activeThreshold = Math.max(5, FFConfig.silentActiveObserveTicks());

        List<LevelChunk> chunks = new ArrayList<>();
        level.getChunkSource().chunkMap.forEachReadyToSendChunk(chunks::add);

        Set<BlockPos> seen = new HashSet<>();
        for (LevelChunk chunk : chunks) {
            ChunkSilentData silentData = chunk.getData(FFRegistry.SILENT_CHUNK_DATA);
            for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
                BlockPos pos = be.getBlockPos();
                if (be.isRemoved()
                        || be instanceof ControllerBlockEntity
                        || be instanceof PortBlockEntity
                        || be instanceof AssemblerBlockEntity
                        || silentData.isExempt(pos)) {
                    continue;
                }
                if (st.l1.containsKey(pos) || st.l2Furnaces.containsKey(pos) || st.memberToAnchor.containsKey(pos)) {
                    seen.add(pos);
                    continue;
                }
                Long cd = st.cooldownUntil.get(pos);
                if (cd != null && now < cd) {
                    continue;
                }
                if (!SilentVirtualKernels.matchesSilentFilter(level, pos, be)) {
                    continue;
                }
                seen.add(pos);
                observeCandidate(level, st, chunk, pos, be, now, idleThreshold, activeThreshold);
            }
        }
        st.observers.keySet().removeIf(p -> !seen.contains(p));
    }

    private static void observeCandidate(ServerLevel level, LevelState st, LevelChunk chunk, BlockPos pos, BlockEntity be,
            long now, int idleThreshold, int activeThreshold) {
        ObserveTrack track = st.observers.computeIfAbsent(pos.immutable(), k -> {
            ObserveTrack t = new ObserveTrack();
            t.idleFingerprint = SilentVirtualKernels.computeNodeFingerprint(level, pos, be);
            t.idleStartTick = now;
            t.activeStartTick = now;
            return t;
        });

        // Priority 1: Check active L2-A / L2-B candidates if this is a furnace
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            Recipe activeRecipe = SilentVirtualKernels.inspectActiveFurnaceRecipe(level, furnace);
            if (activeRecipe != null) {
                track.idleStartTick = now;
                if (track.activeRecipe == null || !sameRecipeKind(track.activeRecipe, activeRecipe)) {
                    track.activeRecipe = activeRecipe;
                    track.activeStartTick = now;
                }
                // Try discovering a small multi-block cluster first (e.g. hopper -> furnace -> hopper)
                if (tryStartClusterSampler(level, st, pos, now)) {
                    return;
                }
                if (now - track.activeStartTick >= activeThreshold && !isInAnySampler(st, pos)) {
                    if (FreezeEngine.freezeSingleTicker(chunk, pos)) {
                        st.l2Furnaces.put(pos.immutable(), new L2FurnaceEntry(pos.immutable(), activeRecipe, now));
                        st.observers.remove(pos);
                        st.dirtySyncChunks.add(chunk.getPos().pack());
                    }
                }
                return;
            }
            track.activeRecipe = null;
            track.activeStartTick = now;
            if (!SilentVirtualKernels.isIdleFurnace(furnace, level)) {
                return;
            }
        }

        // Priority 2: L1 idle / full sleep check
        long fp = SilentVirtualKernels.computeNodeFingerprint(level, pos, be);
        if (fp != track.idleFingerprint) {
            track.idleFingerprint = fp;
            track.idleStartTick = now;
            return;
        }
        if (now - track.idleStartTick >= idleThreshold) {
            if (FreezeEngine.freezeSingleTicker(chunk, pos)) {
                st.l1.put(pos.immutable(), new L1Entry(pos.immutable(), fp, now));
                st.observers.remove(pos);
                st.dirtySyncChunks.add(chunk.getPos().pack());
            }
        }
    }

    private static boolean sameRecipeKind(Recipe a, Recipe b) {
        return a.inputs().keySet().equals(b.inputs().keySet())
                && a.outputs().keySet().equals(b.outputs().keySet());
    }

    private static boolean isInAnySampler(LevelState st, BlockPos pos) {
        for (ClusterSampler s : st.samplers.values()) {
            if (s.members.contains(pos)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ L2-B cluster discovery & sampling

    private static boolean tryStartClusterSampler(ServerLevel level, LevelState st, BlockPos seed, long now) {
        if (isInAnySampler(st, seed) || st.memberToAnchor.containsKey(seed)) {
            return true;
        }
        ChunkPos chunkPos = ChunkPos.containing(seed);
        int maxCluster = Math.max(2, FFConfig.silentMaxClusterSize());

        Set<BlockPos> members = new LinkedHashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        members.add(seed.immutable());
        queue.add(seed.immutable());

        boolean hasLogistics = false;
        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos adj = cur.relative(d);
                if (members.contains(adj)) {
                    continue;
                }
                if ((adj.getX() >> 4) != chunkPos.x() || (adj.getZ() >> 4) != chunkPos.z()) {
                    continue;
                }
                BlockEntity adjBe = level.getBlockEntity(adj);
                if (adjBe == null || adjBe.isRemoved()) {
                    continue;
                }
                if (adjBe instanceof AbstractFurnaceBlockEntity || adjBe instanceof Hopper || adjBe instanceof HopperBlockEntity) {
                    if (!SilentVirtualKernels.matchesSilentFilter(level, adj, adjBe)
                            || st.memberToAnchor.containsKey(adj)
                            || isInAnySampler(st, adj)
                            || st.cooldownUntil.containsKey(adj)) {
                        return false;
                    }
                    if (adjBe instanceof Hopper || adjBe instanceof HopperBlockEntity) {
                        hasLogistics = true;
                    }
                    members.add(adj.immutable());
                    queue.add(adj.immutable());
                    if (members.size() > maxCluster) {
                        return false;
                    }
                }
            }
        }

        if (!hasLogistics || members.size() < 2) {
            return false;
        }

        // Discover virtual external containers (chests/barrels adjacent to members, not part of members)
        Map<BlockPos, BoundaryEndpoint> extCandidates = new LinkedHashMap<>();
        for (BlockPos m : members) {
            for (Direction d : Direction.values()) {
                BlockPos ext = m.relative(d);
                if (members.contains(ext)) {
                    continue;
                }
                BlockState extState = level.getBlockState(ext);
                if (extState.getBlock() instanceof ComparatorBlock) {
                    return false;
                }
                BlockEntity extBe = level.getBlockEntity(ext);
                if (extBe instanceof ControllerBlockEntity
                        || extBe instanceof PortBlockEntity
                        || extBe instanceof AssemblerBlockEntity) {
                    return false;
                }
                if (extBe instanceof Container && !(extBe instanceof Hopper) && !(extBe instanceof AbstractFurnaceBlockEntity)) {
                    if (FFServices.query().boxAt(level, ext).isPresent()) {
                        return false;
                    }
                    extCandidates.putIfAbsent(ext.immutable(), new BoundaryEndpoint(ext.immutable(), d.getOpposite()));
                }
            }
        }

        if (extCandidates.size() < 2) {
            return false;
        }

        // Classify inputs vs outputs based on hopper/machine connectivity direction
        List<BoundaryEndpoint> inputs = new ArrayList<>();
        List<BoundaryEndpoint> outputs = new ArrayList<>();
        for (BoundaryEndpoint ep : extCandidates.values()) {
            BlockPos adjMember = ep.pos().relative(ep.faceTowardCluster());
            BlockState memberState = level.getBlockState(adjMember);
            BlockEntity memberBe = level.getBlockEntity(adjMember);
            if (memberBe instanceof Hopper && memberState.hasProperty(BlockStateProperties.FACING_HOPPER)) {
                Direction hopperFacing = memberState.getValue(BlockStateProperties.FACING_HOPPER);
                if (adjMember.relative(hopperFacing).equals(ep.pos())) {
                    outputs.add(ep);
                } else {
                    inputs.add(ep);
                }
            } else if (ep.faceTowardCluster() == Direction.DOWN) {
                inputs.add(ep);
            } else if (ep.faceTowardCluster() == Direction.UP) {
                outputs.add(ep);
            } else {
                // Horizontal chest adjacent to a non-hopper machine: inspect whether any hopper pushes/pulls
                inputs.add(ep);
            }
        }
        if (inputs.isEmpty() || outputs.isEmpty()) {
            return false;
        }

        // If any member was temporarily sleeping in L1 or running in L2-A, wake it for unified cluster sampling
        for (BlockPos m : members) {
            if (st.l1.remove(m) != null) {
                thawPos(level, st, m);
            }
            L2FurnaceEntry f = st.l2Furnaces.remove(m);
            if (f != null) {
                catchUpAndThawFurnace(level, st, f, now);
            }
        }

        BlockPos anchor = seed.immutable();
        ClusterSampler sampler = new ClusterSampler(anchor, members, inputs, outputs, now);
        sampler.sCluster0 = SilentVirtualKernels.snapshotPositions(level, members);
        sampler.sIn0 = snapshotEndpoints(level, inputs);
        sampler.sOut0 = snapshotEndpoints(level, outputs);
        st.samplers.put(anchor, sampler);
        return true;
    }

    private static void tickSamplers(ServerLevel level, LevelState st, long now) {
        if (st.samplers.isEmpty()) {
            return;
        }
        int windowTicks = Math.max(20, FFConfig.silentWindowTicks());
        int minCount = Math.max(1, FFConfig.silentMinCount());
        double tolerance = FFConfig.tolerance();

        for (BlockPos anchor : List.copyOf(st.samplers.keySet())) {
            ClusterSampler sampler = st.samplers.get(anchor);
            if (sampler == null) {
                continue;
            }
            for (BlockPos m : sampler.members) {
                if (!level.isLoaded(m) || level.getBlockEntity(m) == null || FFServices.query().boxAt(level, m).isPresent()) {
                    st.samplers.remove(anchor);
                    return;
                }
            }
            long targetTicks = sampler.prevWindowTicks > 0 ? sampler.prevWindowTicks : windowTicks;
            long grace = Math.max(240L, windowTicks * 4L);
            long elapsed = now - sampler.windowStartTick;
            if (elapsed < targetTicks) {
                continue;
            }

            Map<ItemResource, Long> sCluster1 = SilentVirtualKernels.snapshotPositions(level, sampler.members);
            Map<ItemResource, Long> sIn1 = snapshotEndpoints(level, sampler.inputs);
            Map<ItemResource, Long> sOut1 = snapshotEndpoints(level, sampler.outputs);

            // In = net decrease of input chests (before - after); Out = net increase of output chests (after - before)
            Map<ItemResource, Long> inLedger = positiveDrops(sampler.sIn0, sIn1);
            Map<ItemResource, Long> outLedger = positiveDrops(sOut1, sampler.sOut0);
            if (inLedger.isEmpty() || outLedger.isEmpty()) {
                if (elapsed >= grace) {
                    st.samplers.remove(anchor);
                }
                continue;
            }

            ConservationResult current = FFServices.sampling()
                    .map(s -> s.computeConservation(inLedger, outLedger, sampler.sCluster0, sCluster1, elapsed))
                    .orElse(null);
            if (current == null || !current.isOk()) {
                if (elapsed >= grace) {
                    st.samplers.remove(anchor);
                }
                continue;
            }

            boolean slow = hasSlowCount(current, minCount);
            if (slow && elapsed < grace) {
                continue;
            }

            if (sampler.prevWindow != null && windowsConverged(sampler.prevWindow, current, minCount, tolerance)) {
                Map<ItemResource, Long> mergedIn = ResourceCounts.add(sampler.prevWindow.inputs(), current.inputs());
                Map<ItemResource, Long> mergedOut = ResourceCounts.add(sampler.prevWindow.outputs(), current.outputs());
                if (!allInputsAvailableExternally(mergedIn, inLedger, sIn1)) {
                    st.samplers.remove(anchor);
                    continue;
                }
                Recipe recipe = new Recipe(mergedIn, mergedOut, sampler.prevWindowTicks + elapsed);
                promoteClusterToL2(level, st, sampler, recipe, now);
                st.samplers.remove(anchor);
                continue;
            }

            sampler.prevWindow = current;
            sampler.prevWindowTicks = elapsed;
            sampler.sCluster0 = sCluster1;
            sampler.sIn0 = sIn1;
            sampler.sOut0 = sOut1;
            sampler.windowStartTick = now;
        }
    }

    private static void promoteClusterToL2(ServerLevel level, LevelState st, ClusterSampler sampler, Recipe recipe, long now) {
        List<BlockPos> frozenList = new ArrayList<>();
        for (BlockPos m : sampler.members) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(m.getX() >> 4, m.getZ() >> 4);
            if (chunk == null || !FreezeEngine.freezeSingleTicker(chunk, m)) {
                for (BlockPos rollback : frozenList) {
                    thawPos(level, st, rollback);
                }
                return;
            }
            frozenList.add(m);
        }
        L2ClusterEntry entry = new L2ClusterEntry(sampler.anchor, sampler.members, sampler.inputs, sampler.outputs, recipe);
        entry.lastExecTick = now;
        st.l2Clusters.put(sampler.anchor, entry);
        for (BlockPos m : sampler.members) {
            st.memberToAnchor.put(m, sampler.anchor);
            st.observers.remove(m);
            st.dirtySyncChunks.add(ChunkPos.pack(m));
        }
        for (BoundaryEndpoint ep : sampler.inputs) {
            st.extContainerToAnchors.computeIfAbsent(ep.pos(), k -> new HashSet<>()).add(sampler.anchor);
        }
        for (BoundaryEndpoint ep : sampler.outputs) {
            st.extContainerToAnchors.computeIfAbsent(ep.pos(), k -> new HashSet<>()).add(sampler.anchor);
        }
    }

    private static boolean allInputsAvailableExternally(Map<ItemResource, Long> recipeInputs,
            Map<ItemResource, Long> inLedger, Map<ItemResource, Long> sIn1) {
        for (ItemResource r : recipeInputs.keySet()) {
            if (ResourceCounts.get(sIn1, r) <= 0L && ResourceCounts.get(inLedger, r) <= 0L) {
                return false;
            }
        }
        return true;
    }

    private static Map<ItemResource, Long> snapshotEndpoints(ServerLevel level, List<BoundaryEndpoint> endpoints) {
        Set<BlockPos> set = new LinkedHashSet<>();
        for (BoundaryEndpoint ep : endpoints) {
            set.add(ep.pos());
        }
        return SilentVirtualKernels.snapshotPositions(level, set);
    }

    private static Map<ItemResource, Long> positiveDrops(Map<ItemResource, Long> before, Map<ItemResource, Long> after) {
        Map<ItemResource, Long> delta = new LinkedHashMap<>();
        for (Map.Entry<ItemResource, Long> e : before.entrySet()) {
            long diff = e.getValue() - ResourceCounts.get(after, e.getKey());
            if (diff > 0L) {
                delta.put(e.getKey(), diff);
            }
        }
        return ResourceCounts.normalize(delta);
    }

    private static boolean hasSlowCount(ConservationResult res, int minCount) {
        for (long v : res.outputs().values()) {
            if (v > 0 && v < minCount) {
                return true;
            }
        }
        return false;
    }

    private static boolean windowsConverged(ConservationResult w1, ConservationResult w2, int minCount, double tolerance) {
        Set<ItemResource> keys = new LinkedHashSet<>();
        keys.addAll(w1.net().keySet());
        keys.addAll(w2.net().keySet());
        if (keys.isEmpty()) {
            return false;
        }
        for (ItemResource r : keys) {
            long v1 = ResourceCounts.get(w1.net(), r);
            long v2 = ResourceCounts.get(w2.net(), r);
            if ((v1 > 0L && v2 < 0L) || (v1 < 0L && v2 > 0L)) {
                return false;
            }
            long c1 = Math.abs(v1);
            long c2 = Math.abs(v2);
            if ((c1 > 0L && c1 < minCount) || (c2 > 0L && c2 < minCount)) {
                return false;
            }
            double allowed = 1.0 + tolerance * Math.max(c1, c2) + EPS;
            if (Math.abs(c1 - c2) > allowed) {
                return false;
            }
        }
        return true;
    }

    private static void wakeCluster(ServerLevel level, LevelState st, BlockPos anchor, boolean withCooldown, long now) {
        L2ClusterEntry c = st.l2Clusters.remove(anchor);
        if (c == null) {
            return;
        }
        long cd = withCooldown ? now + Math.max(0, FFConfig.silentWakeCooldownTicks()) : 0L;
        for (BlockPos m : c.members) {
            st.memberToAnchor.remove(m);
            if (withCooldown) {
                st.cooldownUntil.put(m, cd);
            }
            thawPos(level, st, m);
        }
        for (BoundaryEndpoint ep : c.inputContainers) {
            Set<BlockPos> anchors = st.extContainerToAnchors.get(ep.pos());
            if (anchors != null) {
                anchors.remove(anchor);
                if (anchors.isEmpty()) {
                    st.extContainerToAnchors.remove(ep.pos());
                }
            }
        }
        for (BoundaryEndpoint ep : c.outputContainers) {
            Set<BlockPos> anchors = st.extContainerToAnchors.get(ep.pos());
            if (anchors != null) {
                anchors.remove(anchor);
                if (anchors.isEmpty()) {
                    st.extContainerToAnchors.remove(ep.pos());
                }
            }
        }
    }

    private static void catchUpAndThawFurnace(ServerLevel level, LevelState st, L2FurnaceEntry entry, long now) {
        if (level.isLoaded(entry.pos) && level.getBlockEntity(entry.pos) instanceof AbstractFurnaceBlockEntity furnace
                && !furnace.isRemoved()) {
            long dt = Math.max(0L, now - entry.lastTick);
            if (dt > 0L) {
                SilentVirtualKernels.stepVirtualFurnace(level, entry.pos, furnace, dt);
            }
        }
        thawPos(level, st, entry.pos);
    }

    private static void thawPos(ServerLevel level, LevelState st, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk != null) {
            FreezeEngine.thawSingleTicker(chunk, pos);
            st.dirtySyncChunks.add(chunk.getPos().pack());
        }
    }

    private static boolean hasEndpoint(List<BoundaryEndpoint> list, BlockPos pos) {
        for (BoundaryEndpoint ep : list) {
            if (ep.pos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private static void flushDirtySync(ServerLevel level, LevelState st) {
        if (st.dirtySyncChunks.isEmpty()) {
            return;
        }
        for (long packed : List.copyOf(st.dirtySyncChunks)) {
            st.dirtySyncChunks.remove(packed);
            ChunkPos cp = ChunkPos.unpack(packed);
            LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x(), cp.z());
            if (chunk == null) {
                continue;
            }
            List<SilentNodeInfo> nodes = new ArrayList<>();
            for (BlockPos pos : chunk.getBlockEntities().keySet()) {
                if (st.l1.containsKey(pos)) {
                    nodes.add(new SilentNodeInfo(pos, SilentMode.L1_IDLE_SLEEP, pos, 1, Optional.empty()));
                } else {
                    L2FurnaceEntry f = st.l2Furnaces.get(pos);
                    if (f != null) {
                        nodes.add(new SilentNodeInfo(pos, SilentMode.L2_ACTIVE_VIRTUAL, pos, 1, Optional.of(f.recipe)));
                    } else {
                        BlockPos anchor = st.memberToAnchor.get(pos);
                        if (anchor != null) {
                            L2ClusterEntry c = st.l2Clusters.get(anchor);
                            if (c != null) {
                                nodes.add(new SilentNodeInfo(pos, SilentMode.L2_ACTIVE_VIRTUAL, anchor,
                                        c.members.size(), Optional.of(c.recipe)));
                            }
                        }
                    }
                }
            }
            SilentVirtualKernels.syncChunkSilentNodes(level, chunk, nodes);
        }
    }

    // ------------------------------------------------------------------ Wake-on-touch listeners

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getItemStack().is(FFRegistry.SEAL_WRENCH.get()) && !event.getEntity().isShiftKeyDown()) {
            return;
        }
        INSTANCE.wakeAt(level, event.getPos(), true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity().level() instanceof ServerLevel level) {
            BlockPos playerPos = event.getEntity().blockPosition();
            for (BlockPos cursor : BlockPos.betweenClosed(
                    playerPos.getX() - 6, playerPos.getY() - 6, playerPos.getZ() - 6,
                    playerPos.getX() + 6, playerPos.getY() + 6, playerPos.getZ() + 6)) {
                if (INSTANCE.isSilentFrozen(level, cursor)) {
                    BlockEntity be = level.getBlockEntity(cursor);
                    if (be instanceof Container) {
                        INSTANCE.wakeAt(level, cursor.immutable(), true);
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreakBlock(BreakBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            wakeWithNeighbors(level, event.getPos());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlaceBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            wakeWithNeighbors(level, event.getPos());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            BlockPos origin = event.getPos();
            LevelState st = LEVELS.get(level.dimension());
            if (st == null || (st.l1.isEmpty() && st.l2Furnaces.isEmpty() && st.l2Clusters.isEmpty())) {
                return;
            }
            for (Direction d : event.getNotifiedSides()) {
                BlockPos target = origin.relative(d);
                if (INSTANCE.isSilentFrozen(level, target) || st.extContainerToAnchors.containsKey(target)) {
                    // Do not wake a virtualized L2 furnace from its own LIT state change
                    if (origin.equals(target)) {
                        continue;
                    }
                    INSTANCE.wakeAt(level, target, true);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPistonPre(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        INSTANCE.wakeAt(level, event.getFaceOffsetPos(), true);
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver != null) {
            resolver.resolve();
            for (BlockPos p : resolver.getToPush()) {
                INSTANCE.wakeAt(level, p, true);
            }
            for (BlockPos p : resolver.getToDestroy()) {
                INSTANCE.wakeAt(level, p, true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            for (BlockPos p : event.getAffectedBlocks()) {
                INSTANCE.wakeAt(level, p, true);
            }
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        LevelState st = LEVELS.get(level.dimension());
        if (st == null) {
            return;
        }
        ChunkPos cp = event.getChunk().getPos();
        st.l1.keySet().removeIf(p -> ChunkPos.containing(p).equals(cp));
        st.l2Furnaces.keySet().removeIf(p -> ChunkPos.containing(p).equals(cp));
        for (BlockPos anchor : List.copyOf(st.l2Clusters.keySet())) {
            L2ClusterEntry c = st.l2Clusters.get(anchor);
            if (c != null && ChunkPos.containing(anchor).equals(cp)) {
                wakeCluster(level, st, anchor, false, level.getGameTime());
            }
        }
        st.samplers.keySet().removeIf(p -> ChunkPos.containing(p).equals(cp));
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            INSTANCE.wakeAll(level);
        }
        LEVELS.clear();
    }

    private static void wakeWithNeighbors(ServerLevel level, BlockPos pos) {
        INSTANCE.wakeAt(level, pos, true);
        for (Direction d : Direction.values()) {
            INSTANCE.wakeAt(level, pos.relative(d), true);
        }
    }
}
