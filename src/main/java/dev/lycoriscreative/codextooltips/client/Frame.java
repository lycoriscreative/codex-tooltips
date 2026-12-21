package dev.lycoriscreative.codextooltips.client;

import dev.lycoriscreative.codextooltips.CodexConfig;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Marco del tooltip según la rareza (frame 0 = sin adorno ... 6 = el más alto), como en la lámina:
 * fondo oscuro teñido del color de la rareza y más claro arriba, borde de 2 px con luz arriba y sombra abajo,
 * resplandor afuera desde Épica, brillo que barre y esquinas desde Legendaria,
 * luz que recorre el borde desde Mítica y estrella arriba en la más alta.
 */
final class Frame {

    private Frame() {}

    private static final int[] PRISM = { 0x00FFC8, 0xFF4FD8, 0xFFE66B, 0x6AA8FF };

    /** Color de la rareza; las que cambian de color ("prism") pasan por cuatro tonos. */
    static int colorOf(CodexData.Look look) {
        if (!CodexData.prism(look) || !CodexConfig.ANIMATIONS.get()) return look.color();
        float p = (Util.getMillis() % 3000L) / 3000F * PRISM.length;
        int i = (int) p;
        return mix(PRISM[i % PRISM.length], PRISM[(i + 1) % PRISM.length], p - i);
    }

    static void draw(GuiGraphics gfx, int x, int y, int w, int h, int color, int tier) {
        gfx.drawManaged(() -> drawNow(gfx, x, y, w, h, color, tier));
    }

    private static void drawNow(GuiGraphics gfx, int x, int y, int w, int h, int color, int tier) {
        boolean anim = CodexConfig.ANIMATIONS.get();
        // resplandor afuera
        int glow = tier >= 6 ? 5 : tier >= 5 ? 4 : tier >= 4 ? 3 : tier >= 3 ? 2 : 0;
        for (int i = glow; i >= 1; i--) {
            int a = (int) (0x46 * (1 - (i - 1) / (float) glow));
            outline(gfx, x - i, y - i, w + 2 * i, h + 2 * i, a << 24 | color);
        }
        // fondo: el tono de la rareza arriba, casi negro abajo
        int top = mix(color, 0x000000, 0.76F), mid = mix(color, 0x000000, 0.9F), deep = mix(color, 0x000000, 0.95F);
        int split = y + Math.max(12, h * 2 / 5);
        gfx.fillGradient(x + 2, y + 2, x + w - 2, split, 0xF6000000 | top, 0xF6000000 | mid);
        gfx.fillGradient(x + 2, split, x + w - 2, y + h - 2, 0xF6000000 | mid, 0xF6000000 | deep);
        // brillo que barre de izquierda a derecha
        if (tier >= 4 && anim) {
            long t = Util.getMillis() % 3400L;
            float p = t / 3400F;
            if (p < 0.55F) {
                int bw = Math.max(20, w * 2 / 5);
                int sx = x - bw + (int) (p / 0.55F * (w + bw));
                for (int i = 0; i < bw; i++) {
                    int px = sx + i;
                    if (px < x + 2 || px >= x + w - 2) continue;
                    float a = 1 - Math.abs(i / (float) bw * 2 - 1);
                    gfx.fill(px, y + 2, px + 1, y + h - 2, ((int) (a * 0x1F) << 24) | 0xFFFFFF);
                }
            }
        }
        // borde de 2 px: luz arriba a la izquierda, el color al medio y sombra abajo a la derecha
        int light = 0xFF000000 | lighten(color, 0.6F);
        int mid2 = 0xFF000000 | color;
        int low = 0xFF000000 | mix(color, 0x000000, 0.55F);
        gfx.fill(x, y, x + w, y + 2, light);
        gfx.fillGradient(x, y + 2, x + 2, y + h - 2, light, low);
        gfx.fillGradient(x + w - 2, y + 2, x + w, y + h - 2, mid2, low);
        gfx.fill(x, y + h - 2, x + w, y + h, low);
        // luz que recorre el borde (Mítica en adelante)
        if (tier >= 5 && anim) runner(gfx, x, y, w, h, tier >= 6 ? 4200 : 3000, lighten(color, 0.75F));
        // esquinas en L con un punto blanco (Legendaria en adelante)
        if (tier >= 4) {
            int c = 0xFF000000 | lighten(color, 0.5F);
            corner(gfx, x - 3, y - 3, 1, 1, c);
            corner(gfx, x + w + 2, y - 3, -1, 1, c);
            corner(gfx, x - 3, y + h + 2, 1, -1, c);
            corner(gfx, x + w + 2, y + h + 2, -1, -1, c);
        }
        // estrella arriba al centro (la más alta)
        if (tier >= 6) {
            int cx = x + w / 2, cy = y;
            int c1 = 0xFFFFF6C8, c2 = 0xFF000000 | color;
            for (int i = 0; i <= 4; i++) {
                gfx.fill(cx - i, cy - 4 + i, cx + i + 1, cy - 3 + i, c1);
                gfx.fill(cx - i, cy + 4 - i, cx + i + 1, cy + 5 - i, c1);
            }
            gfx.fill(cx - 7, cy, cx + 8, cy + 1, c1);
            gfx.fill(cx - 1, cy - 1, cx + 2, cy + 2, c2);
        }
    }

    /** Un tramo brillante que da la vuelta al borde. */
    private static void runner(GuiGraphics gfx, int x, int y, int w, int h, int period, int rgb) {
        int per = 2 * (w + h);
        int head = (int) ((Util.getMillis() % period) / (float) period * per);
        int len = per / 5;
        for (int k = 0; k < len; k++) {
            int p = Math.floorMod(head - k, per);
            int a = (int) (255 * (1 - k / (float) len));
            int c = a << 24 | rgb;
            if (p < w) {
                gfx.fill(x + p, y, x + p + 1, y + 2, c);
            }
            else if (p < w + h) {
                int py = y + (p - w);
                gfx.fill(x + w - 2, py, x + w, py + 1, c);
            }
            else if (p < 2 * w + h) {
                int px = x + w - 1 - (p - w - h);
                gfx.fill(px, y + h - 2, px + 1, y + h, c);
            }
            else {
                int py = y + h - 1 - (p - 2 * w - h);
                gfx.fill(x, py, x + 2, py + 1, c);
            }
        }
    }

    private static void outline(GuiGraphics gfx, int x, int y, int w, int h, int c) {
        gfx.fill(x, y, x + w, y + 1, c);
        gfx.fill(x, y + h - 1, x + w, y + h, c);
        gfx.fill(x, y + 1, x + 1, y + h - 1, c);
        gfx.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    private static void corner(GuiGraphics gfx, int x, int y, int dx, int dy, int c) {
        // ángulo en L de 6 px y 2 de grosor, con un punto blanco adentro
        for (int i = 0; i < 6; i++) {
            for (int t = 0; t < 2; t++) {
                px(gfx, x + i * dx, y + t * dy, c);
                px(gfx, x + t * dx, y + i * dy, c);
            }
        }
        px(gfx, x + 3 * dx, y + 3 * dy, 0xFFFFFFFF);
        px(gfx, x + 4 * dx, y + 3 * dy, 0xFFFFFFFF);
        px(gfx, x + 3 * dx, y + 4 * dy, 0xFFFFFFFF);
        px(gfx, x + 4 * dx, y + 4 * dy, 0xFFFFFFFF);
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
