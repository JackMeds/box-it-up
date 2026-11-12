package dev.jackmeds.freezefactory.client;

import dev.jackmeds.freezefactory.FreezeFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Client startup smoke hook (PLAN §4.5). Active only when {@code -Dfreezefactory.smoke=true} or {@code FF_SMOKE=1}:
 * once the startup reload overlay is gone and any main screen is shown ({@code TitleScreen}, or
 * {@code AccessibilityOnboardingScreen} on a fresh run dir) it waits {@link #SETTLE_TICKS} client ticks, runs
 * {@code MixinEnvironment.audit()} (forces every pending mixin to apply), logs {@code FF_SMOKE_OK} and stops the
 * client gracefully.
 */
@EventBusSubscriber(modid = FreezeFactory.MODID, value = Dist.CLIENT)
public final class ClientSmokeHook {
    private static final Logger LOGGER = LoggerFactory.getLogger("FreezeFactory/Smoke");
    private static final int SETTLE_TICKS = 5;
    private static final boolean ENABLED =
            Boolean.getBoolean("freezefactory.smoke") || "1".equals(System.getenv("FF_SMOKE"));

    private static boolean titleSeen;
    private static boolean done;
    private static int ticksSinceTitle;

    private ClientSmokeHook() {
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (ENABLED && !titleSeen && event.getScreen() instanceof TitleScreen) {
            titleSeen = true;
            LOGGER.info("FF_SMOKE title screen reached, settling {} ticks", SETTLE_TICKS);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED || done) {
            return;
        }
        if (!titleSeen) {
            // 26.3: screen/overlay live on Minecraft#gui. A fresh run dir opens AccessibilityOnboardingScreen instead
            // of TitleScreen, so any screen without the reload overlay counts as "main menu reached".
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.overlay() != null || mc.gui.screen() == null) {
                return;
            }
            titleSeen = true;
            LOGGER.info("FF_SMOKE main screen reached ({}), settling {} ticks",
                    mc.gui.screen().getClass().getSimpleName(), SETTLE_TICKS);
        }
        if (++ticksSinceTitle < SETTLE_TICKS) {
            return;
        }
        done = true;
        MixinEnvironment.getCurrentEnvironment().audit();
        LOGGER.info("FF_SMOKE_OK");
        Minecraft.getInstance().stop();
    }
}
