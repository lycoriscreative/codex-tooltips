package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import dev.lycoriscreative.codextooltips.CodexConfig;


import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * Tooltip de un ítem que no es equipo: marco del color de su rareza, nombre, categoría con su rango
 * (si el pack los da) y debajo las líneas de siempre. Shift + rueda si no entra en la pantalla.
 */
public class ItemPanel implements ClientTooltipComponent {

    static final int PAD = CodexTooltip.PAD;
    static final int LINE = CodexTooltip.LINE;


    private final Font font;
    private final CodexData.Look look;
    private final int color;
    private final int tier;
    private final Component banner;
    private final Component name;
    private final Component subtitle;
    /** Cada fila es texto (FormattedCharSequence) o una imagen de otro mod (ClientTooltipComponent). */
    private final List<Object> rows = new ArrayList<>();
    private final int width;
    private final int fullHeight;
    private final int visibleHeight;
    private final ItemStack stack;

    public ItemPanel(CodexTooltip.ItemComponent comp) {
        this.font = Minecraft.getInstance().font;
        this.stack = comp.stack();
        CodexData.Look look = comp.rarity();
        CodexData.Info info = comp.info();
        this.look = look;
        this.color = look.color();
        this.tier = look.frame();
        // la banda con el nombre de la rareza solo desde la segunda: en lo común sería ruido
        this.banner = "common".equals(look.id()) ? null : Fonts.cinzel(look.name().getString().toUpperCase());
        List<FormattedText> lines = comp.lines();
        this.name = Fonts.cinzel((lines.isEmpty() ? this.stack.getHoverName() : lines.get(0)).getString());
        MutableComponent sub = Component.empty();
        boolean any = false;
        if (info != null && info.category() != null) {
            sub.append(Component.translatable(info.category()));
            any = true;
        }
        if (info != null && info.rank10() >= 0 && CodexConfig.RANK.get()) {
            if (any) sub.append(" · ");
            sub.append(Component.translatable("codextooltips.rank", CodexData.rankText(info)));
            any = true;
        }
        this.subtitle = any ? Fonts.silk(sub) : null;

        int maxLeft = CodexTooltip.maxLeftWidth();
        int widest = 0;
        List<CodexTooltip.Image> images = comp.images();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                for (FormattedCharSequence seq : this.font.split(Fonts.restyle(lines.get(i), Fonts.SILK), maxLeft)) {
                    this.rows.add(seq);
                    widest = Math.max(widest, this.font.width(seq));
                }
            }
            for (CodexTooltip.Image im : images) {
                if (im.afterLine() != i && !(i == 0 && im.afterLine() < 0)) continue;
                ClientTooltipComponent c = image(im.component());
                if (c == null) continue;
                this.rows.add(c);
                widest = Math.max(widest, c.getWidth(this.font));
            }
        }
        while (!this.rows.isEmpty() && this.rows.get(this.rows.size() - 1) instanceof FormattedCharSequence last && this.font.width(last) == 0)
            this.rows.remove(this.rows.size() - 1);

        int headW = Math.max(this.font.width(this.name) + 16, this.subtitle == null ? 0 : this.font.width(this.subtitle) + 16);
        if (this.banner != null) headW = Math.max(headW, (int) (this.font.width(this.banner) * GearPanel.BANNER_SCALE) + 30);
        this.width = PAD * 2 + Math.max(Math.max(headW, widest), 100);

        int h = PAD + (this.banner != null ? GearPanel.BANNER_H + 1 : 0) + GearPanel.NAME_LINE + (this.subtitle != null ? 9 : 0);
        if (!this.rows.isEmpty()) h += 6 + this.rowsHeight();
        this.fullHeight = h + PAD;
        this.visibleHeight = Math.min(this.fullHeight, Math.max(60, CodexTooltip.maxHeight()));

        if (!ItemStack.matches(this.stack, CodexTooltip.scrollStack)) {
            CodexTooltip.scrollStack = this.stack.copy();
            CodexTooltip.scroll = 0;
        }
        CodexTooltip.maxScroll = this.fullHeight - this.visibleHeight;
        CodexTooltip.scroll = Mth.clamp(CodexTooltip.scroll, 0, Math.max(0, CodexTooltip.maxScroll));
    }

    private int rowsHeight() {
        int h = 0;
        for (Object r : this.rows)
            h += r instanceof ClientTooltipComponent c ? c.getHeight() : LINE;
        return h;
    }

    /** Lo que dibuja la imagen de otro mod, como lo haría el tooltip de vanilla. null si no se puede. */
    private static ClientTooltipComponent image(TooltipComponent tc) {
        try {
            return ClientTooltipComponent.create(tc);
        }
        catch (Throwable t) {
            return null;
        }
    }

    @Override
    public int getHeight() {
        return this.visibleHeight;
    }

    @Override
    public int getWidth(Font font) {
        return this.width;
    }

    @Override
    public void renderText(Font font, int x, int y, Matrix4f matrix, BufferSource buffer) {}

    @Override
    public void renderImage(Font font, int x0, int y0, GuiGraphics gfx) {
        CodexTooltip.lastRender = Util.getMillis();
        int w = this.width, h = this.visibleHeight;
        int color = Frame.colorOf(this.look);
        Frame.draw(gfx, x0, y0, w, h, color, this.tier);
        int max = Math.max(0, CodexTooltip.maxScroll);
        int off = max > 0 ? CodexTooltip.scroll : 0;
        gfx.enableScissor(x0 + 2, y0 + 2, x0 + w - 2, y0 + h - 2);
        int cx = x0 + w / 2;
        int y = y0 + PAD - off;
        if (this.banner != null) {
            int tw = font.width(this.banner);
            int bw = (int) (tw * GearPanel.BANNER_SCALE) + 20;
            gfx.fill(cx - bw / 2, y, cx + bw / 2, y + 1, 0xFF000000 | color);
            gfx.fill(cx - bw / 2, y + GearPanel.BANNER_H - 1, cx + bw / 2, y + GearPanel.BANNER_H, 0xFF000000 | color);
            gfx.pose().pushPose();
            gfx.pose().translate(cx - tw * GearPanel.BANNER_SCALE / 2F, y + 2, 0);
            gfx.pose().scale(GearPanel.BANNER_SCALE, GearPanel.BANNER_SCALE, 1);
            gfx.drawString(font, this.banner, 0, 0, 0xFF000000 | Frame.lighten(color, 0.55F), false);
            gfx.pose().popPose();
            y += GearPanel.BANNER_H + 1;
        }
        int nameColor = this.tier <= 0 ? 0xFFFFFFFF : 0xFF000000 | Frame.lighten(color, 0.45F);
        gfx.drawString(font, this.name, cx - font.width(this.name) / 2, y + 1, nameColor, false);
        y += GearPanel.NAME_LINE;
        if (this.subtitle != null) {
            gfx.drawString(font, this.subtitle, cx - font.width(this.subtitle) / 2, y, 0xFF8F8F8F, false);
            y += 9;
        }
        if (!this.rows.isEmpty()) {
            for (int i = 0; i < w - 2 * PAD; i++) {
                float t = 1 - Math.abs(i / (float) (w - 2 * PAD) * 2 - 1);
                gfx.fill(x0 + PAD + i, y + 2, x0 + PAD + i + 1, y + 3, ((int) (t * 0x88) << 24) | 0xFFFFFF);
            }
            y += 6;
            for (Object r : this.rows) {
                if (r instanceof ClientTooltipComponent c) {
                    c.renderText(font, x0 + PAD, y, gfx.pose().last().pose(), gfx.bufferSource());
                    gfx.flush();
                    c.renderImage(font, x0 + PAD, y, gfx);
                    y += c.getHeight();
                }
                else {
                    gfx.drawString(font, (FormattedCharSequence) r, x0 + PAD, y, 0xFFD6D6D6, false);
                    y += LINE;
                }
            }
        }
        gfx.disableScissor();
        if (max > 0) {
            if (off > 0) small(gfx, Component.literal("▲"), cx, y0 + 4, 0xCCFFFFFF, true);
            if (off < max) {
                gfx.fillGradient(x0 + 2, y0 + h - 26, x0 + w - 2, y0 + h - 3, 0x00000000, 0xE0000000);
                int bounce = (int) Math.round(Math.sin(Util.getMillis() / 160.0) * 1.5 + 1.5);
                gfx.drawString(font, "▼", cx - font.width("▼") / 2, y0 + h - 20 + bounce, 0xEEFFFFFF, true);
                small(gfx, Component.translatable("codextooltips.scroll_hint", Keys.name(Keys.SCROLL)), cx, y0 + h - 10, 0xFFB0B0B0, true);
            }
        }
    }

    private void small(GuiGraphics gfx, Component c, int x, int y, int color, boolean centered) {
        gfx.pose().pushPose();
        float w = this.font.width(c) * 0.75F;
        gfx.pose().translate(centered ? x - w / 2F : x, y, 0);
        gfx.pose().scale(0.75F, 0.75F, 1);
        gfx.drawString(this.font, c, 0, 0, color, true);
        gfx.pose().popPose();
    }
}
