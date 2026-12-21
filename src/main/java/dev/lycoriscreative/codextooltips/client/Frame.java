package dev.lycoriscreative.codextooltips.client;

import dev.lycoriscreative.codextooltips.CodexConfig;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Marco del tooltip según la rareza (frame 0 = sin adorno ... 6 = el más alto).
 * Fondo oscuro teñido, borde del color de la rareza, brillo que barre desde Épica,
 * esquinas desde Legendaria y estrella arriba en la más alta.
 */
final class Frame {

    private Frame() {}

    static void draw(GuiGraphics gfx, int x, int y, int w, int h, int color, int tier) {
        int dark = mix(color, 0x000000, 0.82F);
        int deeper = 0x0A080C;
        // fondo
        gfx.fillGradient(x, y, x + w, y + h, 0xF4000000 | dark, 0xF4000000 | deeper);
        // brillo que barre de izquierda a derecha (Épica en adelante)
        if (tier >= 4 && CodexConfig.ANIMATIONS.get()) {
            long t = Util.getMillis() % 3400L;
            float p = t / 3400F;
            if (p < 0.55F) {
                int sx = x - w / 3 + (int) (p / 0.55F * (w + w / 3));
                for (int i = 0; i < w / 3; i++) {
                    int px = sx + i;
                    if (px < x || px >= x + w) continue;
                    float a = 1 - Math.abs(i / (float) (w / 3) * 2 - 1);
                    gfx.fill(px, y + 2, px + 1, y + h - 2, ((int) (a * 0x1F) << 24) | 0xFFFFFF);
                }
            }
        }
        // borde de 2 px: arriba más claro, abajo más oscuro
        int light = 0xFF000000 | lighten(color, 0.45F);
        int mid = 0xFF000000 | color;
        int low = 0xFF000000 | mix(color, 0x000000, 0.5F);
        gfx.fillGradient(x, y, x + 2, y + h, light, low);
        gfx.fillGradient(x + w - 2, y, x + w, y + h, light, low);
        gfx.fill(x, y, x + w, y + 2, light);
        gfx.fill(x, y + h - 2, x + w, y + h, low);
        gfx.fill(x + 2, y + 2, x + w - 2, y + 3, (0x55 << 24) | (mid & 0xFFFFFF));
        // esquinas (Legendaria en adelante)
        if (tier >= 5) {
            int c = 0xFF000000 | lighten(color, 0.6F);
            corner(gfx, x - 3, y - 3, 1, 1, c);
            corner(gfx, x + w + 2, y - 3, -1, 1, c);
            corner(gfx, x - 3, y + h + 2, 1, -1, c);
            corner(gfx, x + w + 2, y + h + 2, -1, -1, c);
        }
        // estrella arriba al centro (la más alta)
        if (tier >= 6) {
            int cx = x + w / 2, cy = y;
            int c1 = 0xFFFFF6C8, c2 = 0xFF000000 | color;
            for (int i = 0; i <= 5; i++) {
                gfx.fill(cx - i, cy - 5 + i, cx + i + 1, cy - 4 + i, c1);
                gfx.fill(cx - i, cy + 5 - i, cx + i + 1, cy + 6 - i, c1);
            }
            gfx.fill(cx - 8, cy, cx + 9, cy + 1, c1);
            gfx.fill(cx - 1, cy - 1, cx + 2, cy + 2, c2);
        }
    }

    private static void corner(GuiGraphics gfx, int x, int y, int dx, int dy, int c) {
        // ángulo en L de 7 px
        for (int i = 0; i < 7; i++) {
            px(gfx, x + i * dx, y, c);
            px(gfx, x, y + i * dy, c);
        }
        px(gfx, x + 2 * dx, y + 2 * dy, 0xFFFFFFFF);
        px(gfx, x + 3 * dx, y + 2 * dy, 0xFFFFFFFF);
        px(gfx, x + 2 * dx, y + 3 * dy, 0xFFFFFFFF);
    }

    private static void px(GuiGraphics gfx, int x, int y, int c) {
        gfx.fill(x, y, x + 1, y + 1, c);
    }

    /** Ranura vacía: rombo punteado. */
    static void emptySocket(GuiGraphics gfx, int x, int y) {
        int c = 0xFF777777;
        int cx = x + 8, cy = y + 8;
        for (int i = 0; i <= 7; i++) {
            if (i % 2 == 1) continue;
            px(gfx, cx - 7 + i, cy - i, c);
            px(gfx, cx + 7 - i, cy - i, c);
            px(gfx, cx - 7 + i, cy + i, c);
            px(gfx, cx + 7 - i, cy + i, c);
        }
    }

    static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int lighten(int c, float t) {
        return mix(c, 0xFFFFFF, t);
    }
}
