package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Tooltip de equipo: marco por rareza, nombre centrado, números grandes (daño y crítico, o armadura y dureza),
 * chips de elemento, líneas con ícono, encantamientos, gemas en la columna derecha con lo que suma cada una
 * junto a las stats, y la línea de durabilidad en el borde derecho.
 */
public class GearPanel implements ClientTooltipComponent {

    static final int PAD = CodexTooltip.PAD;
    static final int GEM_COL = CodexTooltip.GEM_COL;
    static final int LINE = CodexTooltip.LINE;


    private final ItemStack stack;
    private final Font font;
    private final int tier;
    private final int color;
    private final Component banner;
    private final FormattedText name;
    private final Component subtitle;
    private final List<Chip> chips = new ArrayList<>();
    private final List<String[]> bigNumbers = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<GemCell> gems = new ArrayList<>();
    private final int leftWidth;
    private final int width;
    private final int headerHeight;
    private final int bodyHeight;
    /** Ctrl: versión mínima con nombre, rareza, números grandes y gemas en fila. */
    private final boolean compact;
    private final int fullHeight;
    private final int visibleHeight;
    /** Fijado en una comparación: se desplaza con su propio valor y no toca el del tooltip suelto. */
    private final boolean pinned;
    int localScroll = 0;
    GearPanel compareTo;
    private final List<Double> bigValues = new ArrayList<>();
    private Component durText;
    /** Fracción de durabilidad restante; -1 si es irrompible. */
    private float durFrac;
    /** Ancho reservado a la derecha para la línea de durabilidad. */
    static final int DUR_W = 8;

    /** Una línea de stats; icon es el elemento y gem la gema que la aporta, si hay. */
    record Row(FormattedCharSequence text, CodexData.AttrStyle icon, ItemStack gem, boolean indent) {}

record Chip(Component name, CodexData.AttrStyle style) {}

    record GemCell(Integration.Socket socket, List<FormattedCharSequence> name, FormattedCharSequence quality, int height) {}

    public GearPanel(CodexTooltip.GearComponent comp) {
        this(comp, false, defaultMaxHeight());
    }

    static int defaultMaxHeight() {
        int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return sh - 2 * CodexTooltip.margin(sh);
    }

    public GearPanel(CodexTooltip.GearComponent comp, boolean pinned, int maxHeight) {
        this.pinned = pinned;
        this.stack = comp.stack();
        this.font = Minecraft.getInstance().font;
        List<FormattedText> lines = comp.lines();

        // Rareza: la de una integración (afijos de Apotheosis), la del archivo de datos o la de vanilla
        CodexData.Look look = Gear.rarity(this.stack);
        this.tier = look.frame();
        this.color = look.color();
        this.banner = "common".equals(look.id()) && CodexData.get(this.stack) == null ? null : Component.literal(look.name().getString().toUpperCase());

        this.name = lines.isEmpty() ? this.stack.getHoverName() : lines.get(0);
        Gear.Kind kind = Gear.kind(this.stack);
        EquipmentSlot[] slots = Gear.slots(this.stack);
        CodexData.Info info = CodexData.get(this.stack);
        Component cat = Gear.category(this.stack);
        this.subtitle = info == null || info.rank10() < 0 || !CodexConfig.RANK.get() ? cat
            : Component.empty().append(cat).append(" · ").append(Component.translatable("codextooltips.rank", CodexData.rankText(info)));

        // Números grandes
        if (kind == Gear.Kind.WEAPON || kind == Gear.Kind.TOOL) {
            double dmg = value(EquipmentSlot.MAINHAND, Attributes.ATTACK_DAMAGE, 1);
            Attribute critAttr = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation("attributeslib", "crit_damage"));
            double crit = dmg * (critAttr == null ? 1.5 : value(EquipmentSlot.MAINHAND, critAttr, 1.5));
            this.bigNumbers.add(new String[] { I18n.get("codextooltips.damage"), fmt(dmg), "FFFFFF" });
            this.bigNumbers.add(new String[] { I18n.get("codextooltips.crit"), fmt(crit), "FF9A6B" });
            this.bigValues.add(dmg);
            this.bigValues.add(crit);
        }
        else if (kind == Gear.Kind.ARMOR) {
            EquipmentSlot slot = slots[0];
            double armor = value(slot, Attributes.ARMOR, 0), tough = value(slot, Attributes.ARMOR_TOUGHNESS, 0);
            this.bigNumbers.add(new String[] { I18n.get("codextooltips.armor"), fmt(armor), "FFFFFF" });
            this.bigNumbers.add(new String[] { I18n.get("codextooltips.toughness"), fmt(tough), "FFCF9A" });
            this.bigValues.add(armor);
            this.bigValues.add(tough);
        }

        // Chips: atributos marcados como chip en codex/attributes.json (daño de un elemento) que el ítem da
        for (Map.Entry<Attribute, CodexData.AttrStyle> st : CodexData.styles().entrySet()) {
            if (!st.getValue().chip()) continue;
            for (EquipmentSlot slot : slots) {
                if (!this.stack.getAttributeModifiers(slot).get(st.getKey()).isEmpty()) {
                    this.chips.add(new Chip(Component.translatable(st.getKey().getDescriptionId()), st.getValue()));
                    break;
                }
            }
        }

        // Líneas: todo lo que no es nombre ni lo que ya está en los números grandes
        int maxLeft = CodexTooltip.maxLeftWidth();
        // durabilidad y encantamientos se muestran aparte, así que no se repiten como líneas sueltas
        Set<String> skipExact = new HashSet<>();
        Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(this.stack);
        for (Map.Entry<Enchantment, Integer> en : enchants.entrySet())
            skipExact.add(en.getKey().getFullname(en.getValue()).getString());
        if (this.stack.isDamageableItem())
            skipExact.add(Component.translatable("item.durability", this.stack.getMaxDamage() - this.stack.getDamageValue(), this.stack.getMaxDamage()).getString());
        skipExact.add(Component.translatable("item.unbreakable").getString());
        String[] skip = { I18n.get(Attributes.ATTACK_DAMAGE.getDescriptionId()), I18n.get(Attributes.ARMOR.getDescriptionId()),
            I18n.get(Attributes.ARMOR_TOUGHNESS.getDescriptionId()) };
        int widest = 0;
        for (int i = 1; i < lines.size(); i++) {
            FormattedText t = lines.get(i);
            String s = t.getString();
            boolean skipLine = skipExact.contains(s);
            if (!this.bigNumbers.isEmpty()) {
                for (String k : skip) {
                    if (!k.isEmpty() && s.contains(k) && !s.contains("%")) skipLine = true;
                }
            }
            if (skipLine) continue;
            boolean hidden = false;
            for (Integration in : Integration.ALL)
                hidden |= in.hideLine(s);
            if (hidden) continue;
            CodexData.AttrStyle icon = null;
            for (Map.Entry<Attribute, CodexData.AttrStyle> st : CodexData.styles().entrySet()) {
                if (s.contains(I18n.get(st.getKey().getDescriptionId()))) icon = st.getValue();
            }
            int indent = icon == null ? 0 : 11;
            boolean firstLine = true;
            for (FormattedCharSequence seq : this.font.split(t, maxLeft - indent)) {
                this.rows.add(new Row(seq, firstLine ? icon : null, null, indent > 0));
                widest = Math.max(widest, this.font.width(seq) + indent);
                firstLine = false;
            }
        }
        while (!this.rows.isEmpty() && this.font.width(this.rows.get(this.rows.size() - 1).text()) == 0) {
            this.rows.remove(this.rows.size() - 1);
        }

        // Encantamientos: siempre todos, con nivel, aunque el ítem los tenga ocultos
        if (!enchants.isEmpty() && CodexConfig.ENCHANTMENTS.get()) {
            this.rows.add(new Row(Component.translatable("codextooltips.enchantments").withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText(), null, null, false));
            for (Map.Entry<Enchantment, Integer> en : enchants.entrySet()) {
                Component c = Component.literal("· ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(en.getKey().getFullname(en.getValue()).copy().withStyle(en.getKey().isCurse() ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE));
                for (FormattedCharSequence seq : this.font.split(c, maxLeft)) {
                    this.rows.add(new Row(seq, null, null, false));
                    widest = Math.max(widest, this.font.width(seq));
                }
            }
        }

        // Durabilidad: siempre visible, o "Irrompible"
        boolean unbreakable = !this.stack.isDamageableItem();
        if (unbreakable) {
            this.durText = Component.translatable("codextooltips.unbreakable");
            this.durFrac = -1;
        }
        else {
            int max = this.stack.getMaxDamage(), cur = max - this.stack.getDamageValue();
            this.durText = Component.literal(String.format("%,d / %,d", cur, max));
            this.durFrac = max <= 0 ? 1 : cur / (float) max;
        }

        // Gemas engastadas (integraciones): en la columna derecha va la gema con su nombre y calidad;
        // lo que suma va en la lista de stats, con un mini ícono de la gema
        List<Integration.Socket> sockets = new ArrayList<>();
        for (Integration in : Integration.ALL)
            sockets.addAll(in.sockets(this.stack));
        for (Integration.Socket sk : sockets) {
            int w = (int) (GEM_COL / 0.75F);
            if (!sk.isEmpty()) {
                List<FormattedCharSequence> n = this.font.split(sk.name(), w);
                FormattedCharSequence q = sk.quality() == null ? null : sk.quality().copy().withStyle(Style.EMPTY.withColor(sk.qualityColor())).getVisualOrderText();
                int h = 18 + (n.size() + (q == null ? 0 : 1)) * 7 + 4;
                this.gems.add(new GemCell(sk, n, q, h));
                boolean first = true;
                for (Component bonus : sk.bonus()) {
                    for (FormattedCharSequence seq : this.font.split(bonus, maxLeft - 11)) {
                        this.rows.add(new Row(seq, null, first ? sk.gem() : null, true));
                        widest = Math.max(widest, this.font.width(seq) + 11);
                        first = false;
                    }
                }
                for (Component sub : sk.substats()) {
                    Component line = Component.literal("· ").withStyle(ChatFormatting.DARK_GRAY).append(sub);
                    for (FormattedCharSequence seq : this.font.split(line, maxLeft - 11)) {
                        this.rows.add(new Row(seq, null, null, true));
                        widest = Math.max(widest, this.font.width(seq) + 11);
                    }
                }
            }
            else {
                this.gems.add(new GemCell(sk, this.font.split(Component.translatable("codextooltips.empty_socket"), w), null, 18 + 7 + 4));
            }
        }

        int bigW = 0;
        for (String[] b : this.bigNumbers) {
            bigW += Math.max(this.font.width(b[0]) * 0.75F, this.font.width(b[1]) * 1.5F) + 12 + (pinned ? 22 : 0);
        }
        this.leftWidth = Math.max(Math.max(widest, bigW), 140);
        int bodyW = this.leftWidth + (this.gems.isEmpty() ? 0 : 10 + GEM_COL) + DUR_W;
        int headW = Math.max(this.font.width(this.name) + 16, this.banner == null ? 0 : (int) (this.font.width(this.banner) * 0.75F) + 30);
        this.width = PAD * 2 + Math.max(bodyW, headW);

        int hh = 0;
        if (this.banner != null) hh += 10;
        hh += 11 + 9;
        if (!this.chips.isEmpty()) hh += 12;
        this.headerHeight = hh + 6;

        int left = (this.bigNumbers.isEmpty() ? 0 : 24) + this.rows.size() * LINE;
        // columna derecha: gemas (si hay) y siempre la durabilidad
        int right = 0;
        if (!this.gems.isEmpty()) {
            right = 10;
            for (GemCell g : this.gems)
                right += g.height();
        }
        this.bodyHeight = Math.max(left, right);

        this.compact = !pinned && Keys.compactHeld() && !Keys.compareHeld();
        if (this.compact) {
            int nameW = this.font.width(this.name);
            int gemsW = this.gems.size() * 18;
            this.compactWidth = PAD * 2 + Math.max(Math.max(nameW, bigW), Math.max(gemsW, (int) (this.font.width(this.compactSubtitle()) * 0.75F)));
            this.fullHeight = PAD + 11 + 9 + (this.bigNumbers.isEmpty() ? 0 : 24) + (this.gems.isEmpty() ? 0 : 18) + PAD - 2;
            this.visibleHeight = this.fullHeight;
        }
        else {
            this.compactWidth = 0;
            this.fullHeight = PAD + this.headerHeight + this.bodyHeight + PAD + 6;
            // en la comparación el tooltip ocupa todo el alto disponible; suelto, solo lo que necesita
            this.visibleHeight = pinned ? Math.max(60, maxHeight) : Math.min(this.fullHeight, Math.max(60, maxHeight));
            if (pinned) {
                // nada: la comparación lleva su propio desplazamiento
            }
            else if (!ItemStack.matches(this.stack, CodexTooltip.scrollStack)) {
                CodexTooltip.scrollStack = this.stack.copy();
                CodexTooltip.scroll = 0;
            }
            if (!pinned) {
                CodexTooltip.maxScroll = this.fullHeight - this.visibleHeight;
                CodexTooltip.scroll = Mth.clamp(CodexTooltip.scroll, 0, Math.max(0, CodexTooltip.maxScroll));
            }
        }
    }

    int overflow() {
        return Math.max(0, this.fullHeight - this.visibleHeight);
    }

    int widthPx() {
        return this.compact ? this.compactWidth : this.width;
    }

    private final int compactWidth;

    private Component compactSubtitle() {
        return this.banner == null ? this.subtitle : Component.empty().append(this.banner).append(" · ").append(this.subtitle);
    }

    private double value(EquipmentSlot slot, Attribute attr, double base) {
        double add = 0, mulBase = 0, mulTotal = 1;
        for (AttributeModifier m : this.stack.getAttributeModifiers(slot).get(attr)) {
            if (m.getOperation() == Operation.ADDITION) add += m.getAmount();
            else if (m.getOperation() == Operation.MULTIPLY_BASE) mulBase += m.getAmount();
            else mulTotal *= 1 + m.getAmount();
        }
        double v = base + add;
        return (v + v * mulBase) * mulTotal;
    }

    private static String fmt(double d) {
        return Math.abs(d - Math.rint(d)) < 0.05 ? String.valueOf((long) Math.rint(d)) : String.format("%.1f", d);
    }

    @Override
    public int getHeight() {
        return this.visibleHeight;
    }

    @Override
    public int getWidth(Font font) {
        return this.compact ? this.compactWidth : this.width;
    }

    @Override
    public void renderText(Font font, int x, int y, Matrix4f matrix, BufferSource buffer) {}

    @Override
    public void renderImage(Font font, int x0, int y0, GuiGraphics gfx) {
        CodexTooltip.lastRender = Util.getMillis();
        if (this.compact) {
            this.renderCompact(font, x0, y0, gfx);
            return;
        }
        int w = this.width, h = this.visibleHeight;
        Frame.draw(gfx, x0, y0, w, h, this.color, this.tier);
        int max = this.pinned ? this.overflow() : CodexTooltip.maxScroll;
        int off = max > 0 ? (this.pinned ? Mth.clamp(this.localScroll, 0, max) : CodexTooltip.scroll) : 0;
        gfx.enableScissor(x0 + 2, y0 + 3, x0 + w - 2, y0 + h - 3);
        this.renderContent(font, x0, y0 - off, gfx);
        gfx.disableScissor();
        if (CodexConfig.DURABILITY.get()) this.renderDurabilityLine(x0, y0, w, h, gfx);
        if (max > 0) {
            // barra de desplazamiento y aviso
            int track = h - 12;
            int bar = Math.max(10, track * h / this.fullHeight);
            int by = y0 + 6 + (int) ((track - bar) * (off / (float) max));
            gfx.fill(x0 + w - 5, y0 + 6, x0 + w - 4, y0 + h - 6, 0x33FFFFFF);
            gfx.fill(x0 + w - 6, by, x0 + w - 3, by + bar, 0xCC000000 | Frame.lighten(this.color, 0.3F));
            // flechas: ▲ si ya bajaste, ▼ que rebota si queda más abajo
            if (off > 0) {
                small(gfx, Component.literal("▲"), x0 + w / 2, y0 + 4, 0xCCFFFFFF, 0.75F, true);
            }
            if (off < max) {
                gfx.fillGradient(x0 + 2, y0 + h - 26, x0 + w - 2, y0 + h - 3, 0x00000000, 0xE0000000);
                int bounce = (int) Math.round(Math.sin(Util.getMillis() / 160.0) * 1.5 + 1.5);
                small(gfx, Component.literal("▼"), x0 + w / 2, y0 + h - 20 + bounce, 0xEEFFFFFF, 1F, true);
                Component hint = this.pinned ? Component.translatable("codextooltips.scroll_hint_pinned")
                    : Component.translatable("codextooltips.scroll_hint", Keys.name(Keys.SCROLL));
                small(gfx, hint, x0 + w / 2, y0 + h - 10, 0xFFB0B0B0, 0.75F, true);
            }
        }
    }

    private void renderCompact(Font font, int x0, int y0, GuiGraphics gfx) {
        int w = this.compactWidth, h = this.visibleHeight;
        Frame.draw(gfx, x0, y0, w, h, this.color, Math.min(this.tier, 3));
        int cx = x0 + w / 2;
        int y = y0 + PAD;
        FormattedCharSequence nameSeq = net.minecraft.locale.Language.getInstance().getVisualOrder(this.name);
        gfx.drawString(font, nameSeq, cx - font.width(nameSeq) / 2, y, 0xFFFFFFFF, true);
        y += 11;
        small(gfx, this.compactSubtitle(), cx, y, 0xFF000000 | Frame.lighten(this.color, 0.35F), 0.75F, true);
        y += 9;
        if (!this.bigNumbers.isEmpty()) {
            int total = 0;
            for (String[] b : this.bigNumbers)
                total += (int) Math.max(font.width(b[0]) * 0.75F, font.width(b[1]) * 1.5F) + 12;
            int bx = cx - (total - 12) / 2;
            for (String[] b : this.bigNumbers) {
                small(gfx, Component.literal(b[0]), bx, y, 0xFF8A8A8A, 0.75F, false);
                gfx.pose().pushPose();
                gfx.pose().translate(bx, y + 8, 0);
                gfx.pose().scale(1.5F, 1.5F, 1);
                gfx.drawString(font, b[1], 0, 0, 0xFF000000 | Integer.parseInt(b[2], 16), true);
                gfx.pose().popPose();
                bx += (int) Math.max(font.width(b[0]) * 0.75F, font.width(b[1]) * 1.5F) + 12;
            }
            y += 24;
        }
        if (!this.gems.isEmpty()) {
            int gx = cx - this.gems.size() * 18 / 2 + 1;
            for (GemCell g : this.gems) {
                if (!g.socket().isEmpty()) gfx.renderFakeItem(g.socket().gem(), gx, y);
                else Frame.emptySocket(gfx, gx, y);
                gx += 18;
            }
        }
    }

    /** Todo el contenido del tooltip completo; se dibuja desplazado y recortado al marco. */
    private void renderContent(Font font, int x0, int y0, GuiGraphics gfx) {
        int w = this.width;

        int cx = x0 + w / 2;
        int y = y0 + PAD;
        if (this.banner != null) {
            small(gfx, this.banner, cx, y, 0xFF000000 | Frame.lighten(this.color, 0.35F), 0.75F, true);
            int bw = (int) (font.width(this.banner) * 0.75F) + 16;
            gfx.fill(cx - bw / 2, y - 2, cx + bw / 2, y - 1, 0xFF000000 | this.color);
            gfx.fill(cx - bw / 2, y + 7, cx + bw / 2, y + 8, 0xFF000000 | this.color);
            y += 10;
        }
        FormattedCharSequence nameSeq = net.minecraft.locale.Language.getInstance().getVisualOrder(this.name);
        gfx.drawString(font, nameSeq, cx - font.width(nameSeq) / 2, y, 0xFFFFFFFF, true);
        y += 11;
        small(gfx, this.subtitle, cx, y, 0xFF8F8F8F, 0.75F, true);
        y += 9;
        if (!this.chips.isEmpty()) {
            int total = 0;
            for (Chip ch : this.chips)
                total += (int) (font.width(ch.name()) * 0.75F) + 18;
            int cxx = cx - total / 2;
            for (Chip ch : this.chips) {
                int cw = (int) (font.width(ch.name()) * 0.75F) + 14;
                int c = 0xFF000000 | ch.style().color();
                gfx.renderOutline(cxx, y + 1, cw, 10, c);
                Icons.draw(gfx, ch.style().icon(), ch.style().color(), cxx + 2, y + 2);
                small(gfx, ch.name(), cxx + 11, y + 3, c, 0.75F, false);
                cxx += cw + 4;
            }
            y += 12;
        }
        // divisor
        for (int i = 0; i < w - 2 * PAD; i++) {
            float t = 1 - Math.abs(i / (float) (w - 2 * PAD) * 2 - 1);
            gfx.fill(x0 + PAD + i, y + 2, x0 + PAD + i + 1, y + 3, ((int) (t * 0x88) << 24) | 0xFFFFFF);
        }
        y += 6;

        // columna izquierda
        int lx = x0 + PAD;
        int ly = y;
        if (!this.bigNumbers.isEmpty()) {
            int bx = lx;
            for (int bi = 0; bi < this.bigNumbers.size(); bi++) {
                String[] b = this.bigNumbers.get(bi);
                small(gfx, Component.literal(b[0]), bx, ly, 0xFF8A8A8A, 0.75F, false);
                gfx.pose().pushPose();
                gfx.pose().translate(bx, ly + 8, 0);
                gfx.pose().scale(1.5F, 1.5F, 1);
                gfx.drawString(font, b[1], 0, 0, 0xFF000000 | Integer.parseInt(b[2], 16), true);
                gfx.pose().popPose();
                int vw = (int) (font.width(b[1]) * 1.5F);
                // comparación: diferencia contra el primer ítem, en verde si sube y en rojo si baja
                Double other = this.compareTo == null ? null : this.compareTo.bigValue(b[0]);
                int extra = 0;
                if (other != null) {
                    double d = this.bigValues.get(bi) - other;
                    if (Math.abs(d) >= 0.05) {
                        String ds = (d > 0 ? "+" : "") + fmt(d);
                        small(gfx, Component.literal(ds), bx + vw + 2, ly + 13, d > 0 ? 0xFF6BE36B : 0xFFFF6B6B, 0.75F, false);
                        extra = (int) (font.width(ds) * 0.75F) + 3;
                    }
                }
                bx += (int) Math.max(font.width(b[0]) * 0.75F, vw + extra) + 12;
            }
            ly += 24;
        }

        for (Row r : this.rows) {
            int tx = r.indent() ? lx + 11 : lx;
            if (r.icon() != null) {
                Icons.draw(gfx, r.icon().icon(), r.icon().color(), lx, ly);
            }
            else if (r.gem() != null) {
                // mini ícono de la gema que aporta esta línea
                gfx.pose().pushPose();
                gfx.pose().translate(lx, ly - 0.5F, 0);
                gfx.pose().scale(0.5F, 0.5F, 1);
                gfx.renderFakeItem(r.gem(), 0, 0);
                gfx.pose().popPose();
            }
            gfx.drawString(font, r.text(), tx, ly, 0xFFD6D6D6, true);
            ly += LINE;
        }

        // columna derecha: gemas y durabilidad
        int gx = x0 + PAD + this.leftWidth + 10;
        int gy = y;
        if (!this.gems.isEmpty()) {
            gfx.fill(gx - 5, y, gx - 4, y + this.bodyHeight, 0x1AFFFFFF);
            small(gfx, Component.translatable("codextooltips.gems"), gx + GEM_COL / 2, gy, 0xFF8A8A8A, 0.75F, true);
            gy += 10;
            for (GemCell g : this.gems) {
                int icx = gx + GEM_COL / 2 - 8;
                if (!g.socket().isEmpty()) {
                    gfx.fill(icx - 1, gy - 1, icx + 17, gy + 17, 0x40000000 | (g.socket().qualityColor() & 0xFFFFFF));
                    gfx.renderFakeItem(g.socket().gem(), icx, gy);
                }
                else {
                    Frame.emptySocket(gfx, icx, gy);
                }
                int ty = gy + 19;
                for (FormattedCharSequence s : g.name()) {
                    smallSeq(gfx, s, gx + GEM_COL / 2, ty, g.socket().isEmpty() ? 0xFF9A9A9A : 0xFFE0E0E0);
                    ty += 7;
                }
                if (g.quality() != null) {
                    smallSeq(gfx, g.quality(), gx + GEM_COL / 2, ty, 0xFFFFFFFF);
                    ty += 7;
                }
                gy += g.height();
            }
            gy += 4;
        }
    }

    /**
     * Línea de durabilidad: su propia columna pegada al borde derecho, de arriba a abajo del marco.
     * Se vacía desde arriba y pasa de verde a amarillo a rojo; si es irrompible queda llena en cian.
     */
    private void renderDurabilityLine(int x0, int y0, int w, int h, GuiGraphics gfx) {
        int x = x0 + w - 11, top = y0 + 6, bottom = y0 + h - 6, lw = 3;
        gfx.fill(x, top, x + lw, bottom, 0xFF151515);
        if (this.durFrac < 0) {
            gfx.fill(x, top, x + lw, bottom, 0xFF6FE7FF);
            return;
        }
        float f = Mth.clamp(this.durFrac, 0, 1);
        int col = f > 0.5F ? lerp(0xE0C040, 0x55DD55, (f - 0.5F) * 2) : lerp(0xE05050, 0xE0C040, f * 2);
        int fillTop = bottom - Math.round((bottom - top) * f);
        gfx.fill(x, fillTop, x + lw, bottom, 0xFF000000 | col);
    }

    private static int lerp(int a, int b, float t) {
        return Frame.mix(a, b, t);
    }

    Double bigValue(String label) {
        for (int i = 0; i < this.bigNumbers.size(); i++)
            if (this.bigNumbers.get(i)[0].equals(label)) return this.bigValues.get(i);
        return null;
    }

    private void small(GuiGraphics gfx, Component c, int x, int y, int color, float scale, boolean centered) {
        gfx.pose().pushPose();
        int w = (int) (this.font.width(c) * scale);
        gfx.pose().translate(centered ? x - w / 2F : x, y, 0);
        gfx.pose().scale(scale, scale, 1);
        gfx.drawString(this.font, c, 0, 0, color, true);
        gfx.pose().popPose();
    }

    private void smallSeq(GuiGraphics gfx, FormattedCharSequence s, int cx, int y, int color) {
        gfx.pose().pushPose();
        float w = this.font.width(s) * 0.75F;
        gfx.pose().translate(cx - w / 2F, y, 0);
        gfx.pose().scale(0.75F, 0.75F, 1);
        gfx.drawString(this.font, s, 0, 0, color, true);
        gfx.pose().popPose();
    }
}
