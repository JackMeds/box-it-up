package dev.jackmeds.freezefactory.core;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFServices;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * S2 wiring (§2.8): registers the {@link SealThroughputView} (Jade / diagnostics data source) and the
 * {@code /freezefactory} operator commands.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class FFCoreInit {
    static {
        registerServices();
    }

    private FFCoreInit() {
    }

    /** Idempotent: also run from the static initializer (mod event-bus wiring) and at common setup. */
    public static void registerServices() {
        FFServices.registerThroughputView(SealThroughputView.INSTANCE);
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        registerServices();
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        FFCommands.register(event.getDispatcher());
    }
}
