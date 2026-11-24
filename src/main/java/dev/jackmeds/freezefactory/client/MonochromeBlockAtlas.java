package dev.jackmeds.freezefactory.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.jackmeds.freezefactory.FreezeFactory;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Generates and caches a frosted time-freeze desaturated copy of Minecraft's stitched block atlas (CR-4).
 * Used by {@link CurtainRenderer} when rendering boxes in {@code MONOCHROME} display mode so every block inside the
 * factory appears frozen in crisp silver-gray time stasis regardless of GPU backend.
 */
public final class MonochromeBlockAtlas {
    private static final Logger LOGGER = LoggerFactory.getLogger("FreezeFactory/MonoAtlas");

    public static final Identifier MONO_ATLAS_ID =
            Identifier.fromNamespaceAndPath(FreezeFactory.MODID, "textures/atlas/blocks_monochrome.png");

    private static final AtomicInteger GENERATION = new AtomicInteger(0);
    private static volatile boolean ready;
    private static volatile float oakU0 = 0.0f;
    private static volatile float oakV0 = 0.0f;
    private static volatile float oakU1 = 0.0625f;
    private static volatile float oakV1 = 0.0625f;

    private MonochromeBlockAtlas() {
    }

    public static int generation() {
        return GENERATION.get();
    }

    public static boolean isReady() {
        return ready;
    }

    public static float oakU0() { return oakU0; }
    public static float oakV0() { return oakV0; }
    public static float oakU1() { return oakU1; }
    public static float oakV1() { return oakV1; }

    public static void onAtlasStitched(TextureAtlasStitchedEvent event) {
        TextureAtlas atlas = event.getAtlas();
        if (!TextureAtlas.LOCATION_BLOCKS.equals(atlas.location())) {
            return;
        }
        Map<Identifier, TextureAtlasSprite> sprites = atlas.getTextures();
        if (sprites.isEmpty()) {
            return;
        }

        int atlasW = 0;
        int atlasH = 0;
        for (TextureAtlasSprite sprite : sprites.values()) {
            float du = sprite.getU1() - sprite.getU0();
            float dv = sprite.getV1() - sprite.getV0();
            int sw = sprite.contents().width();
            int sh = sprite.contents().height();
            if (sw > 0 && sh > 0 && du > 1e-6f && dv > 1e-6f) {
                atlasW = Math.max(1, Math.round(sw / du));
                atlasH = Math.max(1, Math.round(sh / dv));
                break;
            }
        }
        if (atlasW <= 0 || atlasH <= 0) {
            return;
        }

        NativeImage mono = new NativeImage(atlasW, atlasH, true);
        int count = 0;
        for (Map.Entry<Identifier, TextureAtlasSprite> entry : sprites.entrySet()) {
            TextureAtlasSprite sprite = entry.getValue();
            int sw = sprite.contents().width();
            int sh = sprite.contents().height();
            if (sw <= 0 || sh <= 0) {
                continue;
            }
            int destX = Math.clamp(Math.round(sprite.getU0() * atlasW), 0, atlasW - 1);
            int destY = Math.clamp(Math.round(sprite.getV0() * atlasH), 0, atlasH - 1);
            int padX = Math.max(0, destX - sprite.getX());
            int padY = Math.max(0, destY - sprite.getY());

            for (int py = -padY; py < sh + padY; py++) {
                int outY = destY + py;
                if (outY < 0 || outY >= atlasH) {
                    continue;
                }
                int srcY = Math.clamp(py, 0, sh - 1);
                for (int px = -padX; px < sw + padX; px++) {
                    int outX = destX + px;
                    if (outX < 0 || outX >= atlasW) {
                        continue;
                    }
                    int srcX = Math.clamp(px, 0, sw - 1);
                    int argb = sprite.getPixelARGB(0, srcX, srcY);
                    mono.setPixel(outX, outY, toFrostedGrayscaleARGB(argb));
                }
            }
            count++;
        }

        TextureAtlasSprite oak = atlas.getSprite(Identifier.withDefaultNamespace("block/oak_planks"));
        if (oak != null) {
            oakU0 = oak.getU0();
            oakV0 = oak.getV0();
            oakU1 = oak.getU1();
            oakV1 = oak.getV1();
        }

        Minecraft.getInstance().getTextureManager().register(
                MONO_ATLAS_ID,
                new DynamicTexture(() -> "BIU Monochrome Block Atlas", mono));
        ready = true;
        int gen = GENERATION.incrementAndGet();
        LOGGER.debug("Built monochrome block atlas ({}x{}, {} sprites, gen={})", atlasW, atlasH, count, gen);
    }

    private static int toFrostedGrayscaleARGB(int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) {
            return 0;
        }
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float luma = 0.299f * r + 0.587f * g + 0.114f * b;
        float lifted = Math.clamp((luma - 128.0f) * 1.12f + 132.0f, 0.0f, 255.0f);
        int mr = Math.clamp(Math.round(lifted * 0.94f), 0, 255);
        int mg = Math.clamp(Math.round(lifted * 0.98f), 0, 255);
        int mb = Math.clamp(Math.round(lifted * 1.06f), 0, 255);
        return ARGB.color(a, mr, mg, mb);
    }
}
