package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.datafixers.util.Either;

import dev.lycoriscreative.codextooltips.CodexConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Eventos del tooltip: reemplaza el contenido por un panel (equipo u otro ítem), lo ubica dentro de los
 * márgenes de la pantalla y maneja Shift + rueda. Ctrl+Alt muestra el tooltip original.
 */
public class CodexTooltip {

    public static record GearComponent(ItemStack stack, List<FormattedText> lines) implements TooltipComponent {}

    public static record ItemComponent(ItemStack stack, List<FormattedText> lines, CodexData.Look rarity, CodexData.Info info) implements TooltipComponent {}

    static final int PAD = 8;
    static final int GEM_COL = 64;
    static final int LINE = 10;

    // Desplazamiento con Shift + rueda: un solo tooltip visible a la vez
    static int scroll = 0;
    static int maxScroll = 0;
    static ItemStack scrollStack = ItemStack.EMPTY;
    static long lastRender = 0;

    static boolean vanillaRequested() {
        return (Keys.compareHeld() && Keys.compactHeld()) || Compare.locked();
    }

    static boolean vanillaMod(ItemStack stack) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && CodexConfig.VANILLA_MODS.get().contains(key.getNamespace());
    }

    public static boolean gear(ItemStack stack) {
        return CodexConfig.GEAR.get() && !stack.isEmpty() && Gear.isGear(stack) && !vanillaMod(stack) && !vanillaRequested();
    }

    /** Rareza para un ítem que no es equipo, o null si queda con el tooltip normal. */
    static CodexData.Look otherRarity(ItemStack stack) {
        if (stack.isEmpty() || Gear.isGear(stack) || vanillaMod(stack) || vanillaRequested()) return null;
        CodexData.Info info = CodexData.get(stack);
        if (info != null) return CodexConfig.OTHER_ITEMS.get() ? info.rarity() : null;
        return CodexConfig.ALL_ITEMS.get() ? CodexData.vanilla(stack) : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void gather(RenderTooltipEvent.GatherComponents e) {
        ItemStack stack = e.getItemStack();
        boolean isGear = gear(stack);
        CodexData.Look other = isGear ? null : otherRarity(stack);
        if (!isGear && other == null) return;
        List<FormattedText> lines = new ArrayList<>();
        for (Either<FormattedText, TooltipComponent> el : e.getTooltipElements()) {
            // en ítems que no son equipo, si otro mod dibuja una imagen (mochila, mapa) se deja el tooltip como está;
            // en el equipo, las imágenes (como las ranuras de Apotheosis) se reemplazan por la columna de gemas
            if (!isGear && el.right().isPresent()) return;
            el.ifLeft(lines::add);
        }
        e.getTooltipElements().clear();
        e.getTooltipElements().add(Either.right(isGear ? new GearComponent(stack, lines) : new ItemComponent(stack, lines, other, CodexData.get(stack))));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void wheel(ScreenEvent.MouseScrolled.Pre e) {
        if (Compare.locked() || !Keys.scrollHeld() || maxScroll <= 0 || Util.getMillis() - lastRender > 150) return;
        scroll = Mth.clamp(scroll - (int) Math.signum(e.getScrollDelta()) * 14, 0, maxScroll);
        e.setCanceled(true);
    }

    /** Margen arriba y abajo, en proporción al alto de la pantalla (al menos 8 px). */
    static int margin(int screenH) {
        return Math.max(8, Math.round(screenH * CodexConfig.MARGIN_PERCENT.get() / 100F));
    }

    /** Ancho máximo de la columna de texto, en proporción al ancho de la pantalla. */
    static int maxLeftWidth() {
        int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Mth.clamp(Math.round(sw * CodexConfig.WIDTH_PERCENT.get() / 100F), 150, 320);
    }

    static int maxHeight() {
        int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return sh - 2 * margin(sh);
    }

    /** Dibuja el panel nosotros mismos para ubicarlo dentro de los márgenes de la pantalla. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void place(RenderTooltipEvent.Pre e) {
        if (e.getComponents().size() != 1) return;
        ClientTooltipComponent pr = e.getComponents().get(0);
        if (!(pr instanceof GearPanel) && !(pr instanceof ItemPanel)) return;
        int sw = e.getScreenWidth(), sh = e.getScreenHeight();
        int w = pr.getWidth(e.getFont()), h = pr.getHeight();
        int m = margin(sh);
        int x = e.getX() + 12;
        if (x + w > sw - 4) x = Math.max(4, e.getX() - 16 - w);
        int y = Mth.clamp(e.getY() - 12, m, Math.max(m, sh - m - h));
        GuiGraphics gfx = e.getGraphics();
        gfx.pose().pushPose();
        gfx.pose().translate(0, 0, 400);
        pr.renderImage(e.getFont(), x, y, gfx);
        gfx.pose().popPose();
        e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void color(RenderTooltipEvent.Color e) {
        ItemStack stack = e.getItemStack();
        if (!gear(stack) && otherRarity(stack) == null) return;
        // el marco lo dibuja el panel; el fondo de vanilla queda invisible
        e.setBackgroundStart(0);
        e.setBackgroundEnd(0);
        e.setBorderStart(0);
        e.setBorderEnd(0);
    }
}
