package dev.lycoriscreative.codextooltips.client;

import dev.lycoriscreative.codextooltips.CodexConfig;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Ranuras del inventario según la rareza del ítem, estilo escalonado: cada rareza suma algo a la anterior.
 * <ul>
 * <li>frame 1-2 (Inusual, Rara): fondo del color de la rareza, más fuerte abajo.</li>
 * <li>frame 3 (Épica): más un marco de 1 px.</li>
 * <li>frame 4 (Legendaria): más contorno del ítem con halo, brillo que barre y destellos.</li>
 * <li>frame 5 (Mítica, Exótica): más esquinas afuera de la ranura.</li>
 * <li>frame 6 (Suprema, Única): más una estrella arriba.</li>
 * </ul>
 * Lo que va detrás del ítem se dibuja en el evento del fondo; lo que va encima, en el de adelante.
 * Común (frame 0) y los ítems sin rareza quedan como en vanilla.
 */
public class SlotBorders {

    private static final int[][] SPARKS = { { 2, 3 }, { 13, 4 }, { 11, 12 }, { 4, 11 } };
    private static final int[] PRISM = { 0x00FFC8, 0xFF4FD8, 0xFFE66B, 0x6AA8FF };
    private static final String[] DIGITS = {
        "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001010010010", "111101111101111", "111101111001111" };

    private static boolean on() {
        return CodexConfig.SLOT_BORDERS.get();
    }

    /** Rareza que se dibuja en la ranura, o null para dejarla como en vanilla. La misma regla que el tooltip. */
    static CodexData.Look rarity(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key != null && CodexConfig.VANILLA_MODS.get().contains(key.getNamespace())) return null;
        if (Gear.isGear(stack)) return CodexConfig.GEAR.get() ? Gear.rarity(stack) : null;
        CodexData.Info info = CodexData.get(stack);
        if (info != null) return CodexConfig.OTHER_ITEMS.get() ? info.rarity() : null;
        return CodexConfig.ALL_ITEMS.get() ? CodexData.vanilla(stack) : null;
    }

    // ---------------------------------------------------------------------------------------------
    // Detrás del ítem: fondo, marco y contorno. Coordenadas de pantalla.

    @SubscribeEvent
    public static void background(ContainerScreenEvent.Render.Background e) {
        if (!on()) return;
        AbstractContainerScreen<?> screen = e.getContainerScreen();
        GuiGraphics gfx = e.getGuiGraphics();
        long now = Util.getMillis();
        prefetch(gfx, screen);
        gfx.drawManaged(() -> {
            for (Slot slot : screen.getMenu().slots) {
                if (!slot.isActive() || !slot.hasItem()) continue;
                ItemStack stack = slot.getItem();
                CodexData.Look look = rarity(stack);
                if (look == null || look.frame() <= 0) continue;
                behind(gfx, screen.getGuiLeft() + slot.x, screen.getGuiTop() + slot.y, stack, look, now);
            }
        });
    }

    /** Lee las siluetas que falten antes de dibujar, porque leerlas cambia dónde se dibuja. */
    private static void prefetch(GuiGraphics gfx, AbstractContainerScreen<?> screen) {
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive() || !slot.hasItem()) continue;
            CodexData.Look look = rarity(slot.getItem());
            if (look != null && look.frame() >= 4) ItemMask.get(gfx, slot.getItem());
        }
    }

    private static void behind(GuiGraphics gfx, int x, int y, ItemStack stack, CodexData.Look look, long now) {
        int f = look.frame();
        int col = color(look, now);
        int light = Frame.lighten(col, 0.45F);
        int dark = Frame.mix(col, 0x000000, 0.45F);
        boolean anim = CodexConfig.ANIMATIONS.get();
        float pulse = anim ? 0.3F + 0.7F * wave(now, 2400, 0) : 1F;

        // fondo: más fuerte abajo; en Inusual, más suave
        int a0 = f == 1 ? 15 : 20, a1 = f == 1 ? 128 : 184;
        gfx.fillGradient(x, y, x + 16, y + 16, a0 << 24 | col, a1 << 24 | col);
        fill(gfx, x, y + 15, 16, 1, 0xF2, light);
        if (f >= 4) {
            int hl = Frame.lighten(col, 0.5F);
            gfx.fillGradient(x, y + 8, x + 16, y + 16, 0, (int) (140 * pulse) << 24 | hl);
        }

        // marco de 1 px: luz arriba e izquierda, sombra abajo y derecha
        if (f >= 3) {
            int low = CodexData.prism(look) ? col : dark;
            fill(gfx, x, y, 16, 1, 255, light);
            fill(gfx, x, y + 1, 1, 15, 255, light);
            fill(gfx, x + 1, y + 15, 15, 1, 255, low);
            fill(gfx, x + 15, y + 1, 1, 14, 255, low);
            fill(gfx, x + 1, y + 1, 14, 1, 115, col);
            fill(gfx, x + 1, y + 2, 1, 13, 115, col);
            fill(gfx, x + 2, y + 14, 13, 1, 77, col);
            fill(gfx, x + 14, y + 2, 1, 12, 77, col);
        }

        // contorno del ítem con halo
        if (f >= 4) {
            ItemMask.Mask m = ItemMask.get(gfx, stack);
            int haloA = (int) (102 * pulse);
            for (int p : m.ring2()) fill(gfx, x + (p & 255), y + (p >> 8), 1, 1, haloA, col);
            int line = f >= 5 ? light : col;
            for (int p : m.ring1()) fill(gfx, x + (p & 255), y + (p >> 8), 1, 1, 255, line);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Encima del ítem: brillo, destellos, esquinas, estrella, gemas y rango. Coordenadas de la ventana del inventario.

    @SubscribeEvent
    public static void foreground(ContainerScreenEvent.Render.Foreground e) {
        if (!on()) return;
        AbstractContainerScreen<?> screen = e.getContainerScreen();
        GuiGraphics gfx = e.getGuiGraphics();
        long now = Util.getMillis();
        prefetch(gfx, screen);
        gfx.pose().pushPose();
        gfx.pose().translate(0, 0, 190);
        gfx.drawManaged(() -> {
            for (Slot slot : screen.getMenu().slots) {
                if (!slot.isActive() || !slot.hasItem()) continue;
                ItemStack stack = slot.getItem();
                CodexData.Look look = rarity(stack);
                if (look == null) continue;
                over(gfx, slot.x, slot.y, stack, look, now);
            }
        });
        gfx.pose().popPose();
    }

    private static void over(GuiGraphics gfx, int x, int y, ItemStack stack, CodexData.Look look, long now) {
        int f = look.frame();
        int col = color(look, now);
        int light = Frame.lighten(col, 0.45F);
        boolean anim = CodexConfig.ANIMATIONS.get();

        // brillo que barre en diagonal
        if (f >= 4 && anim) {
            float p = (now % 3400L) / 3400F;
            if (p < 0.6F) {
                float off = -7 + p / 0.6F * 30;
                for (int row = 0; row < 16; row++) {
                    int left = Math.round(off + 6 * (16 - row - 0.5F) / 16F);
                    int x0 = Mth.clamp(left, 0, 16), x1 = Mth.clamp(left + 3, 0, 16);
                    if (x1 > x0) fill(gfx, x + x0, y + row, x1 - x0, 1, 128, 0xFFFFFF);
                }
            }
        }

        // destellos donde no está el ítem
        if (f >= 4 && anim) {
            ItemMask.Mask m = ItemMask.get(gfx, stack);
            int n = CodexData.prism(look) ? 4 : (f >= 5 ? 3 : 2);
            for (int k = 0; k < n; k++) {
                int sx = SPARKS[k][0], sy = SPARKS[k][1];
                if (m.covers(sx, sy)) continue;
                int a = (int) (255 * wave(now, 2200, k * 550));
                if (a < 8) continue;
                fill(gfx, x + sx, y + sy, 1, 1, a, 0xFFFFFF);
                int ca = a * 204 / 255;
                fill(gfx, x + sx - 1, y + sy, 1, 1, ca, light);
                fill(gfx, x + sx + 1, y + sy, 1, 1, ca, light);
                fill(gfx, x + sx, y + sy - 1, 1, 1, ca, light);
                fill(gfx, x + sx, y + sy + 1, 1, 1, ca, light);
            }
        }

        // esquinas afuera de la ranura (la ranura va de x-1 a x+16)
        if (f >= 5) {
            corner(gfx, x - 2, y - 2, 1, 1, light);
            corner(gfx, x + 17, y - 2, -1, 1, light);
            corner(gfx, x - 2, y + 17, 1, -1, light);
            corner(gfx, x + 17, y + 17, -1, -1, light);
        }

        // estrella arriba al centro
        if (f >= 6) {
            int sx = x + 7, sy = y - 3;
            int ta = anim ? (int) (255 * wave(now, 2200, 300)) : 255;
            int[][] tips = { { -1, 0 }, { 2, 0 }, { 0, -1 }, { 1, -1 }, { 0, 2 }, { 1, 2 } };
            for (int[] t : tips) fill(gfx, sx + t[0], sy + t[1], 1, 1, ta, 0xFFF6C8);
            fill(gfx, sx, sy, 2, 2, 255, look.id().equals("supreme") ? 0xFFFFFF : col);
        }

        // gemas: un punto por ranura, arriba a la izquierda
        if (CodexConfig.SLOT_GEMS.get()) {
            int[] s = sockets(stack);
            if (s != null) {
                for (int i = 0; i < s[0]; i++) fill(gfx, x + 1 + i * 2, y + 1, 1, 1, 255, i < s[1] ? 0x7FD4FF : 0x3A3A3A);
            }
        }

        // rango con números de 3x5 píxeles
        CodexData.Info info = CodexData.get(stack);
        if (info != null && info.rank10() >= 0 && showRank(stack)) {
            String t = CodexData.rankText(info);
            int ty;
            if (stack.getCount() > 1) ty = y + 1;
            else ty = stack.isBarVisible() ? y + 7 : y + 10;
            gfx.pose().pushPose();
            gfx.pose().translate(0, 0, 70);
            digits(gfx, x + 1, ty, t, 0x2A2A2A, 1);
            digits(gfx, x + 1, ty, t, 0xFFFFFF, 0);
            gfx.pose().popPose();
        }
    }

    private static boolean showRank(ItemStack stack) {
        return switch (CodexConfig.SLOT_RANK.get()) {
            case ALL -> true;
            case GEAR -> Gear.isGear(stack);
            case NONE -> false;
        };
    }

    private static int[] sockets(ItemStack stack) {
        for (Integration i : Integration.ALL) {
            int[] s = i.socketCount(stack);
            if (s != null && s[0] > 0) return s;
        }
        return null;
    }

    private static void digits(GuiGraphics gfx, int x, int y, String text, int color, int shadow) {
        for (char ch : text.toCharArray()) {
            if (ch == '.') {
                fill(gfx, x + shadow, y + 4 + shadow, 1, 1, 255, color);
                x += 2;
                continue;
            }
            int d = ch - '0';
            if (d < 0 || d > 9) continue;
            String g = DIGITS[d];
            for (int i = 0; i < 15; i++) {
                if (g.charAt(i) == '1') fill(gfx, x + i % 3 + shadow, y + i / 3 + shadow, 1, 1, 255, color);
            }
            x += 4;
        }
    }

    private static void corner(GuiGraphics gfx, int x, int y, int dx, int dy, int c) {
        for (int i = 0; i < 3; i++) {
            fill(gfx, x + i * dx, y, 1, 1, 255, c);
            fill(gfx, x, y + i * dy, 1, 1, 255, c);
        }
    }

    // ---------------------------------------------------------------------------------------------

    /** Color de la rareza; las que cambian de color (Exótica) pasan por cuatro tonos. */
    private static int color(CodexData.Look look, long now) {
        if (!CodexData.prism(look) || !CodexConfig.ANIMATIONS.get()) return look.color();
        float p = (now % 3000L) / 3000F * PRISM.length;
        int i = (int) p;
        return Frame.mix(PRISM[i % PRISM.length], PRISM[(i + 1) % PRISM.length], p - i);
    }

    /** 0..1..0 con el período dado, desfasado delay milisegundos. */
    private static float wave(long now, int period, int delay) {
        float p = ((now + period - delay % period) % period) / (float) period;
        return 0.5F - 0.5F * Mth.cos(p * (float) (Math.PI * 2));
    }

    private static void fill(GuiGraphics gfx, int x, int y, int w, int h, int alpha, int rgb) {
        gfx.fill(x, y, x + w, y + h, Mth.clamp(alpha, 0, 255) << 24 | (rgb & 0xFFFFFF));
    }
}
