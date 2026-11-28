package dev.jackmeds.freezefactory.network;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Common network registration (CR-5 M4). S2C payloads use the 2-argument {@code playToClient} overload so
 * dedicated servers never reference client classes; client handlers are registered in {@code FFClientEvents}.
 */
public final class FFNetwork {
    private static final String PROTOCOL_VERSION = "1";

    private FFNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(FFNetwork::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(
                RotatePreviewPayload.TYPE,
                RotatePreviewPayload.STREAM_CODEC,
                RotatePreviewPayload::handleServer);
        registrar.playToClient(
                SyncMultiblocksPayload.TYPE,
                SyncMultiblocksPayload.STREAM_CODEC);
        registrar.playToClient(
                RejectionMarkersPayload.TYPE,
                RejectionMarkersPayload.STREAM_CODEC);
    }
}
