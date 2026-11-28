package dev.jackmeds.freezefactory.profiling;

import com.google.gson.JsonElement;
import dev.jackmeds.freezefactory.FreezeFactory;
import dev.jackmeds.freezefactory.api.FFServices;
import dev.jackmeds.freezefactory.api.MultiRecipeExecutor;
import dev.jackmeds.freezefactory.api.MultiblockDefinition;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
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
        FFServices.registerMultiExecutorFactory(new MultiRecipeExecutor.Factory() {
            @Override
            public MultiRecipeExecutor create(List<MultiblockDefinition.MultiRecipeEntry> entries) {
                return new MultiRecipeExecutorImpl(entries);
            }

            @Override
            public MultiRecipeExecutor create(
                    List<MultiblockDefinition.MultiRecipeEntry> entries,
                    Map<Identifier, JsonElement> extraChannels) {
                return new MultiRecipeExecutorImpl(entries, extraChannels);
            }
        });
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
