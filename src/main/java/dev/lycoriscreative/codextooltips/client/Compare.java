package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Comparar dos ítems: Alt sobre uno lo guarda, Alt sobre otro muestra los dos tooltips completos
 * lado a lado y fijos. Cada uno se desplaza con la rueda poniendo el mouse encima.
 * Esc cierra la comparación (el primer Esc no cierra el inventario); cerrar el inventario también.
 */
public class Compare {

    private static ItemStack first = ItemStack.EMPTY;
    private static ItemStack second = ItemStack.EMPTY;
    private static int scrollA = 0, scrollB = 0;
    /** Rectángulos de los dos tooltips en pantalla: x, y, ancho, alto, desborde. */
    private static int[] rectA, rectB;

    public static boolean locked() {
        return !first.isEmpty() && !second.isEmpty();
    }

    public static void clear() {
        first = ItemStack.EMPTY;
        second = ItemStack.EMPTY;
        scrollA = scrollB = 0;
        rectA = rectB = null;
    }

    @SubscribeEvent
    public static void key(ScreenEvent.KeyPressed.Pre e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        int key = e.getKeyCode(), scan = e.getScanCode();
        if (Keys.pressed(Keys.EXIT, key, scan) && !first.isEmpty()) {
            clear();
            e.setCanceled(true);
            return;
        }
        if (Keys.pressed(Keys.COMPARE, key, scan) && !Keys.compactHeld()) {
            Slot slot = screen.getSlotUnderMouse();
            if (slot == null || !slot.hasItem()) return;
            ItemStack stack = slot.getItem();
            if (!Gear.isGear(stack)) return;
            if (first.isEmpty() || locked()) {
                first = stack.copy();
                second = ItemStack.EMPTY;
                scrollA = scrollB = 0;
            }
            else if (!ItemStack.matches(first, stack)) {
                second = stack.copy();
                scrollB = 0;
            }
        }
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing e) {
        clear();
    }

    /** Con la comparación abierta no se muestran tooltips sueltos encima. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hideOthers(RenderTooltipEvent.Pre e) {
        if (locked()) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void wheel(ScreenEvent.MouseScrolled.Pre e) {
        if (!locked()) return;
        int step = -(int) Math.signum(e.getScrollDelta()) * 14;
        if (inside(rectA, e.getMouseX(), e.getMouseY())) {
            scrollA = Mth.clamp(scrollA + step, 0, rectA[4]);
            e.setCanceled(true);
        }
        else if (inside(rectB, e.getMouseX(), e.getMouseY())) {
            scrollB = Mth.clamp(scrollB + step, 0, rectB[4]);
            e.setCanceled(true);
        }
    }

    private static boolean inside(int[] r, double x, double y) {
        return r != null && x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post e) {
        if (first.isEmpty() || !(e.getScreen() instanceof AbstractContainerScreen<?>)) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        GuiGraphics gfx = e.getGuiGraphics();
        int sw = e.getScreen().width, sh = e.getScreen().height;
        gfx.pose().pushPose();
        gfx.pose().translate(0, 0, 400);
        if (!locked()) {
            // aviso: hay un ítem guardado esperando al segundo
            Component msg = Component.translatable("codextooltips.compare_waiting", first.getHoverName(), Keys.name(Keys.COMPARE));
            int w = font.width(msg) + 12;
            gfx.fill(sw / 2 - w / 2, 4, sw / 2 + w / 2, 18, 0xC0000000);
            gfx.drawCenteredString(font, msg, sw / 2, 7, 0xFFE0E0E0);
        }
        else {
            int m = CodexTooltip.margin(sh);
            int maxH = sh - 2 * m;
            GearPanel a = new GearPanel(new CodexTooltip.GearComponent(first, lines(first)), true, maxH);
            GearPanel b = new GearPanel(new CodexTooltip.GearComponent(second, lines(second)), true, maxH);
            b.compareTo = a;
            scrollA = Mth.clamp(scrollA, 0, a.overflow());
            scrollB = Mth.clamp(scrollB, 0, b.overflow());
            a.localScroll = scrollA;
            b.localScroll = scrollB;
            int wa = a.widthPx(), wb = b.widthPx();
            int gap = 24;
            int xa = Math.max(6, (sw - (wa + wb + gap)) / 2), xb = xa + wa + gap;
            int y = m;
            a.renderImage(font, xa, y, gfx);
            b.renderImage(font, xb, y, gfx);
            rectA = new int[] { xa, y, wa, a.getHeight(), a.overflow() };
            rectB = new int[] { xb, y, wb, b.getHeight(), b.overflow() };
            gfx.drawCenteredString(font, Component.translatable("codextooltips.compare_exit", Keys.name(Keys.EXIT)), sw / 2, sh - 10, 0xFF9A9A9A);
        }
        gfx.pose().popPose();
    }

    private static List<FormattedText> lines(ItemStack stack) {
        List<FormattedText> out = new ArrayList<>();
        for (Component c : Screen.getTooltipFromItem(Minecraft.getInstance(), stack)) {
            boolean hidden = false;
            for (Integration in : Integration.ALL)
                hidden |= in.hideLine(c.getString());
            if (hidden) continue;
            out.add(c);
        }
        return out;
    }
}
