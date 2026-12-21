package dev.lycoriscreative.codextooltips.client;

import com.mojang.blaze3d.systems.RenderSystem;

import dev.lycoriscreative.codextooltips.CodexTooltips;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Íconos a color en el estilo de las gemas: un PNG por ícono en assets/codextooltips/icons, una tira vertical de
 * cuadros cuadrados (8 de 32×32). Minecraft los dibuja encima del panel y los anima, 150 ms por cuadro.
 */
final class ArtIcons {

    private ArtIcons() {}

    static final long FRAME_MS = 150;

    /** Dibuja el ícono en (x, y) con lado size, en píxeles de pantalla; el pose ya debe estar en píxeles de pantalla. */
    static void draw(GuiGraphics gfx, String name, int x, int y, int size, boolean dim) {
        String path = Art.IMAGE_PATH.get(name);
        if (path == null || size <= 0) return;
        ResourceLocation id = new ResourceLocation(CodexTooltips.MODID, path);
        int frames = Art.IMAGE_FRAMES.getOrDefault(name, 1);
        int sz = Art.IMAGE_FIRST.get(name).getWidth();
        int frame = (int) ((Util.getMillis() / FRAME_MS) % frames);
        AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(id);
        // achicado se ve mejor suavizado; agrandado, con píxeles nítidos
        tex.setFilter(size < sz, false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (dim) RenderSystem.setShaderColor(0.35F, 0.35F, 0.35F, 0.6F);
        gfx.blit(id, x, y, size, size, 0, frame * sz, sz, sz, sz, sz * frames);
        if (dim) RenderSystem.setShaderColor(1, 1, 1, 1);
        tex.setFilter(false, false);
    }
}
