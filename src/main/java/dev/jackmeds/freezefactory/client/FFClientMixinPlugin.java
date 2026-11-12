package dev.jackmeds.freezefactory.client;

import java.util.Set;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

/**
 * Mixin config plugin of {@code freezefactory.client.mixins.json} (PLAN §2.6.4). When Sodium is installed the section
 * mesh culling mixin is not applied (Sodium replaces the vanilla section compiler); the BER / animateTick
 * suppression mixins and the curtain renderer stay active. Must not reference any Minecraft class (loaded very early).
 */
public final class FFClientMixinPlugin implements IMixinConfigPlugin {
    /** Simple names of the mixins that touch the vanilla section compiler (skipped when Sodium is present). */
    private static final Set<String> MESH_CULL_MIXINS = Set.of("SectionCompilerMixin");

    private static volatile Boolean sodiumPresent;

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String simple = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        return !(MESH_CULL_MIXINS.contains(simple) && isSodiumPresent());
    }

    private static boolean isSodiumPresent() {
        Boolean cached = sodiumPresent;
        if (cached == null) {
            FMLLoader loader = FMLLoader.getCurrentOrNull();
            LoadingModList list = loader == null ? null : loader.getLoadingModList();
            cached = list != null && list.getModFileById("sodium") != null;
            sodiumPresent = cached;
        }
        return cached;
    }
}
