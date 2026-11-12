package dev.jackmeds.freezefactory;

import dev.jackmeds.freezefactory.api.FFConfig;
import dev.jackmeds.freezefactory.registry.FFRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(FreezeFactory.MODID)
public class FreezeFactory {
    public static final String MODID = "freezefactory";

    public FreezeFactory(IEventBus modBus, ModContainer container) {
        FFRegistry.register(modBus);
        container.registerConfig(ModConfig.Type.LOCAL, FFConfig.SPEC);
    }
}
