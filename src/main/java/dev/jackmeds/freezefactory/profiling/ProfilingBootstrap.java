package dev.jackmeds.freezefactory.profiling;

import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFServices;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Registers Track B {@code SamplingService} and {@code BlackBoxExecutor.Factory} into {@link FFServices} at startup.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID)
public final class ProfilingBootstrap {
    static {
        registerServices();
    }

    private ProfilingBootstrap() {
    }

    public static void registerServices() {
        FFServices.registerSampling(SamplingServiceImpl.INSTANCE);
        FFServices.registerExecutorFactory(BlackBoxExecutorImpl::new);
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        registerServices();
    }

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        registerServices();
    }
}
