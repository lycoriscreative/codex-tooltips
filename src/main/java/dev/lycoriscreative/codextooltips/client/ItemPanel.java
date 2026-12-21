package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.joml.Matrix4f;

import dev.lycoriscreative.codextooltips.CodexConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * Tooltip de un ítem que no es equipo, con el mismo dibujo que el de equipo (PanelArt): marco y colores de su
 * rareza, nombre en Cinzel, categoría con su rango y debajo las líneas de siempre. Las imágenes de otros mods
 * (mochilas, comida, mapas) las dibuja Minecraft en su hueco. Shift + rueda si no entra en la pantalla.
 */
public class ItemPanel implements ClientTooltipComponent {

    private final ItemStack stack;
    private final PanelArt.Spec spec = new PanelArt.Spec();
    private final String key;
    private final List<ClientTooltipComponent> images = new ArrayList<>();
    private final float S, k, cssFull, cssVisible;
    private final int width, visibleHeight, fullHeight;

    public ItemPanel(CodexTooltip.ItemComponent comp) {
        this.stack = comp.stack();
        CodexData.Look look = comp.rarity();
        CodexData.Info info = comp.info();
        PanelArt.Spec s = this.spec;
        PanelArt.palette(s, look.color());
        boolean common = "common".equals(look.id());
        // la franja con el nombre de la rareza solo desde la segunda: en lo común sería ruido
        s.banner = common ? null : look.name().getString().toUpperCase();
        s.nameGlow = !common;
        if (common) s.nameColor = 0xE8E8E8;
        List<FormattedText> lines = comp.lines();
        s.name = (lines.isEmpty() ? this.stack.getHoverName() : lines.get(0)).getString();
        s.namePx = 16;
        List<String> sub = new ArrayList<>();
        if (info != null && info.category() != null) sub.add(I18n.get(info.category()));
        if (info != null && info.rank10() >= 0 && CodexConfig.RANK.get()) sub.add(I18n.get("codextooltips.rank", CodexData.rankText(info)));
        s.sub = String.join(" · ", sub);

        this.S = GearPanel.screenScale();
        this.k = this.S / (float) Minecraft.getInstance().getWindow().getGuiScale();
        List<CodexTooltip.Image> imgs = comp.images();
        float widest = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                FormattedText t = lines.get(i);
                String str = ChatFormatting.stripFormatting(t.getString());
                if (str == null) str = "";
                boolean italic = italic(t);
                s.rows.add(new PanelArt.Row(null, 0, str, firstColor(t, italic ? 0xA88AC8 : 0xD6D6D6), null, false, false));
                if (Art.ready()) widest = Math.max(widest, Art.width(str, Art.silk(11)));
            }
            for (CodexTooltip.Image im : imgs) {
                if (im.afterLine() != i && !(i == 0 && im.afterLine() < 0)) continue;
                ClientTooltipComponent c = image(im.component());
                if (c == null) continue;
                this.images.add(c);
                s.rows.add(PanelArt.Row.space(c.getHeight() / this.k));
                widest = Math.max(widest, c.getWidth(Minecraft.getInstance().font) / this.k);
            }
        }
        while (!s.rows.isEmpty() && s.rows.get(s.rows.size() - 1).space() == 0 && s.rows.get(s.rows.size() - 1).text().isBlank())
            s.rows.remove(s.rows.size() - 1);

        float head = 0;
        if (Art.ready()) {
            head = Math.max(Art.width(s.name, Art.cinzel(s.namePx)), Art.width(s.sub, Art.silk(10)));
            if (s.banner != null) head = Math.max(head, Art.width(s.banner, Art.cinzel(11), 11 * s.bannerLs) + 24);
        }
        s.width = Math.max(220, Math.min(420, Math.max(head, widest) + 2 * (PanelArt.PAD_X + PanelArt.BORDER) + 2));
        this.key = s.key();
        this.cssFull = (Art.ready() ? PanelArt.measure(s) : 40) + 2 * PanelArt.BORDER;
        float maxCss = Math.max(60, CodexTooltip.maxHeight()) / this.k;
        this.cssVisible = Math.min(this.cssFull, maxCss);
        this.width = (int) Math.ceil(s.width * this.k);
        this.visibleHeight = (int) Math.ceil(this.cssVisible * this.k);
        this.fullHeight = (int) Math.ceil(this.cssFull * this.k);

        if (!ItemStack.matches(this.stack, CodexTooltip.scrollStack)) {
            CodexTooltip.scrollStack = this.stack.copy();
            CodexTooltip.scroll = 0;
        }
        CodexTooltip.maxScroll = Math.max(0, this.fullHeight - this.visibleHeight);
        CodexTooltip.scroll = Mth.clamp(CodexTooltip.scroll, 0, CodexTooltip.maxScroll);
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

    private static boolean italic(FormattedText t) {
        boolean[] any = { false }, all = { true };
        t.visit((style, str) -> {
            if (!str.isBlank()) {
                any[0] = true;
                if (!style.isItalic()) all[0] = false;
            }
            return Optional.empty();
        }, Style.EMPTY);
        return any[0] && all[0];
    }

    private static int firstColor(FormattedText t, int fallback) {
        int[] out = { -1 };
        t.visit((style, str) -> {
            TextColor c = style.getColor();
            if (c != null && !str.isBlank()) {
                out[0] = c.getValue();
                return Optional.of(Boolean.TRUE);
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (out[0] >= 0) return out[0];
        String raw = t.getString();
        int i = raw.indexOf('§');
        if (i >= 0 && i + 1 < raw.length()) {
            ChatFormatting f = ChatFormatting.getByCode(raw.charAt(i + 1));
            if (f != null && f.getColor() != null) return f.getColor();
        }
        return fallback;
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

    private static final Map<String, List<PanelArt.Spot>> SPOTS = new LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<PanelArt.Spot>> e) {
            return this.size() > 24;
        }
    };

    @Override
    public void renderImage(Font font, int x0, int y0, GuiGraphics gfx) {
        CodexTooltip.lastRender = Util.getMillis();
        if (!Art.ready()) return;
        float S = this.S, visible = this.cssVisible;
        PanelArt.Spec s = this.spec;
        int max = Math.max(0, CodexTooltip.maxScroll);
        float scrollCss = Math.min((max > 0 ? CodexTooltip.scroll : 0) / this.k, Math.max(0, this.cssFull - visible));

        ArtTex.Tex frame = ArtTex.get("iframe\u0002" + this.key + "\u0002" + S + "\u0002" + visible, () -> PanelArt.frameImage(s, S, visible));
        String bodyKey = this.key + "\u0002" + S;
        ArtTex.Tex body = ArtTex.get("ibody\u0002" + bodyKey, () -> {
            PanelArt.Content c = PanelArt.contentImage(s, S);
            SPOTS.put(bodyKey, c.spots());
            return c.image();
        });
        List<PanelArt.Spot> spots = SPOTS.computeIfAbsent(bodyKey, kk -> PanelArt.contentImage(s, S).spots());

        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        gfx.pose().pushPose();
        gfx.pose().translate(x0, y0, 0);
        gfx.pose().scale((float) (1 / gs), (float) (1 / gs), 1);
        int m = Math.round(PanelArt.MARGIN * S), b = Math.round(PanelArt.BORDER * S);
        ArtTex.blit(gfx, frame, -m, -m, 0, 0, frame.w(), frame.h());
        int innerW = Math.round((s.width - 2 * PanelArt.BORDER) * S), innerH = Math.round((visible - 2 * PanelArt.BORDER) * S);
        int sy = Math.min(Math.round(scrollCss * S), Math.max(0, body.h() - 1));
        ArtTex.blit(gfx, body, b, b, 0, sy, Math.min(innerW, body.w()), Math.min(innerH, body.h() - sy));
        float maxS = this.cssFull - visible;
        if (maxS > 0.5F && scrollCss < maxS - 0.5F)
            gfx.fillGradient(b, Math.round((visible - PanelArt.BORDER - 34) * S), Math.round((s.width - PanelArt.BORDER) * S), Math.round((visible - PanelArt.BORDER) * S), 0x00000000, 0xE0000000);
        gfx.flush();
        gfx.enableScissor(x0 + 1, y0 + 1, x0 + this.width - 1, y0 + this.visibleHeight - 1);
        for (PanelArt.Spot sp : spots) {
            if (sp.kind() != PanelArt.ICON) continue;
            float iy = sp.y() + PanelArt.BORDER - scrollCss;
            if (iy + sp.size() < 0 || iy > visible) continue;
            ArtIcons.draw(gfx, sp.icon(), Math.round((sp.x() + PanelArt.BORDER) * S), Math.round(iy * S), Math.round(sp.size() * S), sp.dim());
        }
        gfx.disableScissor();
        gfx.pose().popPose();

        // imágenes de otros mods, en su hueco y en la escala de siempre
        gfx.enableScissor(x0 + 1, y0 + 1, x0 + this.width - 1, y0 + this.visibleHeight - 1);
        int idx = 0;
        for (PanelArt.Spot sp : spots) {
            if (sp.kind() != PanelArt.IMAGE) continue;
            if (idx >= this.images.size()) break;
            ClientTooltipComponent c = this.images.get(idx++);
            int ix = x0 + Math.round((sp.x() + PanelArt.BORDER) * this.k);
            int iy = y0 + Math.round((sp.y() + PanelArt.BORDER - scrollCss) * this.k);
            c.renderText(font, ix, iy, gfx.pose().last().pose(), gfx.bufferSource());
            gfx.flush();
            c.renderImage(font, ix, iy, gfx);
        }
        gfx.disableScissor();
    }
}
