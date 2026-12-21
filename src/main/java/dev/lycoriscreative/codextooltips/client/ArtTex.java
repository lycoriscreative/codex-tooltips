package dev.lycoriscreative.codextooltips.client;

import java.awt.image.BufferedImage;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import dev.lycoriscreative.codextooltips.CodexTooltips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Sube a la GPU las imágenes que dibuja PanelArt y las guarda por clave (las últimas pocas), para no
 * redibujar nada mientras el tooltip no cambia. Se dibujan píxel a píxel de pantalla.
 */
final class ArtTex {

    private ArtTex() {}

    record Tex(ResourceLocation id, DynamicTexture tex, int w, int h) {}

    private static final int KEEP = 24;
    private static int counter = 0;
    private static final Map<Object, Tex> CACHE = new LinkedHashMap<>(32, 0.75F, true);

    static Tex get(Object key, java.util.function.Supplier<BufferedImage> make) {
        Tex t = CACHE.get(key);
        if (t != null) return t;
        BufferedImage img = make.get();
        t = upload(img);
        CACHE.put(key, t);
        if (CACHE.size() > KEEP) {
            Iterator<Map.Entry<Object, Tex>> it = CACHE.entrySet().iterator();
            Tex old = it.next().getValue();
            it.remove();
            Minecraft.getInstance().getTextureManager().release(old.id());
        }
        return t;
    }

    private static Tex upload(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        NativeImage ni = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = px[y * w + x];
                // ARGB a ABGR, el orden que espera NativeImage
                ni.setPixelRGBA(x, y, (p & 0xFF00FF00) | ((p >> 16) & 0xFF) | ((p & 0xFF) << 16));
            }
        }
        DynamicTexture tex = new DynamicTexture(ni);
        ResourceLocation id = new ResourceLocation(CodexTooltips.MODID, "art/" + (counter++));
        Minecraft.getInstance().getTextureManager().register(id, tex);
        return new Tex(id, tex, w, h);
    }

    /** Dibuja una parte de la textura en (x, y) píxeles de pantalla; el pose ya debe estar en píxeles de pantalla. */
    static void blit(GuiGraphics gfx, Tex t, int x, int y, int u, int v, int w, int h) {
        if (w <= 0 || h <= 0) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gfx.blit(t.id(), x, y, u, v, w, h, t.w(), t.h());
    }

    static void clear() {
        for (Tex t : CACHE.values())
            Minecraft.getInstance().getTextureManager().release(t.id());
        CACHE.clear();
    }
}
