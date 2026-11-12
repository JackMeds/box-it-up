package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.ClientSealView;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.SealBox;
import dev.jackmeds.freezefactory.api.SealControl;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * §2.8.6 / §2.4.4 client side of the sync: every {@link ClientSealView} change (fed by the chunk attachment sync)
 * is queued and applied on the client main thread at the end of the client tick — a box entering SEALED gets its
 * client block entity tickers rebound to the frozen ticker ({@code SealControl#freeze} on the client level), a box
 * leaving SEALED (or being removed) gets them restored ({@code SealControl#unfreeze}). Also keeps
 * {@link ClientSealView} in step with client chunk / level unloads.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID, value = Dist.CLIENT)
public final class ClientFreezeSync implements ClientSealView.Listener {
    public static final ClientFreezeSync INSTANCE = new ClientFreezeSync();

    private record Change(ResourceKey<Level> dimension, List<SealBox> before, List<SealBox> after) {
    }

    private final Queue<Change> pending = new ConcurrentLinkedQueue<>();

    private ClientFreezeSync() {
    }

    @Override
    public void onChunkChanged(ResourceKey<Level> dimension, ChunkPos chunk, List<SealBox> before, List<SealBox> after) {
        pending.add(new Change(dimension, List.copyOf(before), List.copyOf(after)));
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ClientSealView.addListener(INSTANCE));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        INSTANCE.drain(Minecraft.getInstance().level);
    }

    void drain(Level level) {
        if (level == null) {
            pending.clear();
            return;
        }
        Optional<SealControl> control = FFServices.control();
        Change change;
        while ((change = pending.poll()) != null) {
            if (control.isEmpty() || !change.dimension().equals(level.dimension())) {
                continue;
            }
            for (SealBox old : change.before()) {
                if (old.state().isFrozen() && !isFrozenIn(change.after(), old.controllerPos())) {
                    control.get().unfreeze(level, old.controllerPos());
                }
            }
            for (SealBox now : change.after()) {
                if (now.state().isFrozen() && !isFrozenIn(change.before(), now.controllerPos())) {
                    control.get().freeze(level, now);
                }
            }
        }
    }

    private static boolean isFrozenIn(List<SealBox> boxes, BlockPos controllerPos) {
        for (SealBox box : boxes) {
            if (box.controllerPos().equals(controllerPos) && box.state().isFrozen()) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof Level level && level.isClientSide()) {
            ClientSealView.removeClientChunk(level.dimension(), event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof Level level && level.isClientSide()) {
            ClientSealView.setCurrentDimension(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level && level.isClientSide()) {
            ClientSealView.clearDimension(level.dimension());
            INSTANCE.pending.clear();
        }
    }
}
