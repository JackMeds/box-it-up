package dev.jackmeds.freezefactory.server;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SealDataAccess;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Track A wiring: registers {@link SealQueryImpl} / {@link SealControlImpl} with {@link FFServices} during common
 * setup, and runs the §2.4.6 self-heal ({@code reconcileChunk}) for every server chunk that loads with registered
 * boxes. Reconciliation is deferred to the end of the server tick so it never runs re-entrantly inside chunk
 * promotion (neighbour updates during load could otherwise request chunks that are still generating).
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class FFServerInit {
    private record PendingReconcile(ServerLevel level, ChunkPos pos) {
    }

    private static final Deque<PendingReconcile> PENDING = new ArrayDeque<>();

    static {
        registerServices();
    }

    private FFServerInit() {
    }

    /** Idempotent service registration (also run from the static initializer, i.e. at mod event-bus wiring). */
    public static void registerServices() {
        FFServices.registerQuery(SealQueryImpl.INSTANCE);
        FFServices.registerControl(SealControlImpl.INSTANCE);
        FFServices.registerMultiblocks(MultiblockReloadListener.SERVICE);
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        registerServices();
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LevelChunk chunk = event.getChunk();
            if (!SealDataAccess.get(chunk).isEmpty()) {
                synchronized (PENDING) {
                    PENDING.add(new PendingReconcile(level, chunk.getPos()));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        while (true) {
            PendingReconcile next;
            synchronized (PENDING) {
                next = PENDING.poll();
            }
            if (next == null) {
                return;
            }
            LevelChunk chunk = next.level().getChunkSource().getChunkNow(next.pos().x(), next.pos().z());
            if (chunk != null) {
                SealControlImpl.INSTANCE.reconcileChunk(next.level(), chunk);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        synchronized (PENDING) {
            PENDING.clear();
        }
    }
}
