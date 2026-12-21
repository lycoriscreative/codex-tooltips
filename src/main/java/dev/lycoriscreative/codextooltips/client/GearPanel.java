package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.joml.Matrix4f;

import com.google.common.collect.Multimap;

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
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Tooltip de equipo, como en la lámina:
 * <ol>
 * <li>Arriba: la rareza entre dos líneas, el nombre en el color de la rareza, el tipo y los cuadros de rango y elementos.</li>
 * <li>En el medio: números grandes (daño y crítico, armadura y dureza, o bloqueo), las stats con su ícono y
 * el resto de las líneas; a la derecha, la columna de gemas.</li>
 * <li>Abajo: la historia del ítem en cursiva y el mod de donde viene.</li>
 * </ol>
 * La durabilidad va en una línea pegada al borde derecho. Texto en Silkscreen y nombre en Cinzel.
 */
public class GearPanel implements ClientTooltipComponent {

    static final int PAD = 8;
    static final int LINE = 10;
    static final int GEM_COL = 38;
    /** Ancho reservado a la derecha para la línea de durabilidad. */
    static final int DUR_W = 7;

    /** Medidas del encabezado, iguales a la vista previa aprobada. */
    static final float BANNER_SCALE = 0.62F;
    static final int BANNER_H = 12;
    static final int NAME_LINE = 18;

    private static final UUID BASE_DAMAGE = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    private static final UUID BASE_SPEED = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern INFINITE = Pattern.compile("(?i)infinit|∞");
    private boolean infiniteDamage, infiniteArmor;
    /** Estrellas de mejora (0 a 5), del NBT CodexStars; la columna derecha las muestra en todo equipo que no es común. */
    private int stars;
    private boolean rightCol;
    static final int MAX_STARS = 5;

    private final ItemStack stack;
    private final Font font;
    private final CodexData.Look look;
    private final int tier;
    private final Component banner;
    private final Component name;
    private final float nameScale;
    private final Component subtitle;
    private final List<Chip> chips = new ArrayList<>();
    private final List<Big> big = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<FormattedCharSequence> lore = new ArrayList<>();
    private final List<FormattedCharSequence> modLine = new ArrayList<>();
    private final List<GemCell> gems = new ArrayList<>();
    private final int leftWidth;
    private final int width;
    private final int headerHeight;
    private final int bodyHeight;
    private final int footerHeight;
    /** Ctrl: versión mínima con nombre, rareza, números grandes y gemas en fila. */
    private final boolean compact;
    private final int compactWidth;
    private final int fullHeight;
    private final int visibleHeight;
    /** Fijado en una comparación: se desplaza con su propio valor y no toca el del tooltip suelto. */
    private final boolean pinned;
    int localScroll = 0;
    GearPanel compareTo;
    /** Fracción de durabilidad restante; -1 si es irrompible. */
    private final float durFrac;

    /** Una línea del cuerpo; icon es el ícono de la stat y gem la gema que la aporta, si hay. */
    record Row(FormattedCharSequence text, String icon, int iconColor, ItemStack gem, boolean indent) {}

    record Chip(Component text, int color, String icon) {}

    record Big(String label, String value, int color, double raw) {}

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
        int maxLeft = CodexTooltip.maxLeftWidth();

        // ---- Identidad: rareza, nombre, tipo y cuadros
        this.look = Gear.rarity(this.stack);
        this.tier = this.look.frame();
        CodexData.Info info = CodexData.get(this.stack);
        boolean common = "common".equals(this.look.id()) && info == null;
        this.banner = common ? null : Fonts.cinzel(this.look.name().getString().toUpperCase());
        String plainName = (lines.isEmpty() ? this.stack.getHoverName() : lines.get(0)).getString();
        this.name = Fonts.cinzel(plainName);
        int nameW = this.font.width(this.name);
        this.nameScale = nameW > maxLeft + GEM_COL ? Math.max(0.75F, (maxLeft + GEM_COL) / (float) nameW) : 1F;

        Gear.Kind kind = Gear.kind(this.stack);
        EquipmentSlot[] slots = Gear.slots(this.stack);
        this.subtitle = Fonts.silk(Gear.category(this.stack));

        int light = Frame.lighten(this.look.color(), 0.45F);
        if (info != null && info.rank10() >= 0 && CodexConfig.RANK.get()) {
            this.chips.add(new Chip(Fonts.silk(Component.translatable("codextooltips.rank", CodexData.rankText(info))), light, null));
        }
        Multimap<Attribute, AttributeModifier> mods = this.modifiers(slots);
        for (Map.Entry<Attribute, CodexData.AttrStyle> st : CodexData.styles().entrySet()) {
            if (st.getValue().chip() && mods.containsKey(st.getKey())) {
                this.chips.add(new Chip(Fonts.silk(Component.translatable(st.getKey().getDescriptionId())), st.getValue().color(), st.getValue().icon()));
            }
        }

        // historia y set que da el pack (codex/lore.json)
        CodexData.Lore packLore = CodexData.lore(this.stack);
        if (packLore != null && packLore.set() != null) {
            this.chips.add(new Chip(Fonts.silk(Component.translatable(packLore.set())), Frame.lighten(this.look.color(), 0.6F), null));
        }

        // ---- Números grandes
        Set<Attribute> inBig = new HashSet<>();
        Attribute critAttr = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation("attributeslib", "crit_damage"));
        if (kind == Gear.Kind.WEAPON || kind == Gear.Kind.TOOL) {
            double dmg = value(mods, Attributes.ATTACK_DAMAGE, 1);
            double crit = dmg * (critAttr == null ? 1.5 : value(mods, critAttr, 1.5));
            this.big.add(new Big(I18n.get("codextooltips.damage"), fmt(dmg), 0xFFFFFF, dmg));
            this.big.add(new Big(I18n.get("codextooltips.crit"), fmt(crit), 0xFF9A6B, crit));
            inBig.add(Attributes.ATTACK_DAMAGE);
            if (critAttr != null) inBig.add(critAttr);
        }
        else if (kind == Gear.Kind.ARMOR || (kind == Gear.Kind.SHIELD && mods.containsKey(Attributes.ARMOR))) {
            double armor = value(mods, Attributes.ARMOR, 0), tough = value(mods, Attributes.ARMOR_TOUGHNESS, 0);
            if (kind == Gear.Kind.SHIELD) this.big.add(new Big(I18n.get("codextooltips.block"), "100%", 0xFFFFFF, 100));
            this.big.add(new Big(I18n.get("codextooltips.armor"), fmt(armor), 0xFFFFFF, armor));
            this.big.add(new Big(I18n.get("codextooltips.toughness"), fmt(tough), 0xFFCF9A, tough));
            inBig.add(Attributes.ARMOR);
            inBig.add(Attributes.ARMOR_TOUGHNESS);
        }
        else if (kind == Gear.Kind.SHIELD) {
            this.big.add(new Big(I18n.get("codextooltips.block"), "100%", 0xFFFFFF, 100));
        }

        // ---- Stats: salen de los atributos del ítem, cada una con su ícono y su color
        int widest = 0;
        for (Map.Entry<Attribute, Collection<AttributeModifier>> en : mods.asMap().entrySet()) {
            Attribute attr = en.getKey();
            if (inBig.contains(attr)) continue;
            String line = statLine(attr, en.getValue());
            if (line == null) continue;
            CodexData.AttrStyle st = CodexData.style(attr);
            int col = line.startsWith("-") ? 0xFF6B6B : st != null ? st.color() : 0xD9D9D9;
            String icon = st != null ? st.icon() : "dot";
            for (FormattedCharSequence seq : this.font.split(Fonts.silk(line).withStyle(s -> s.withColor(col)), maxLeft - 11)) {
                this.rows.add(new Row(seq, icon, col, null, true));
                widest = Math.max(widest, this.font.width(seq) + 11);
                icon = null;
            }
        }

        // ---- El resto de las líneas: se quitan las que ya se muestran (atributos, encantamientos, durabilidad)
        Set<String> skipExact = new HashSet<>();
        Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(this.stack);
        for (Map.Entry<Enchantment, Integer> en : enchants.entrySet())
            skipExact.add(en.getKey().getFullname(en.getValue()).getString());
        if (this.stack.isDamageableItem())
            skipExact.add(Component.translatable("item.durability", this.stack.getMaxDamage() - this.stack.getDamageValue(), this.stack.getMaxDamage()).getString());
        skipExact.add(Component.translatable("item.unbreakable").getString());
        for (EquipmentSlot s : EquipmentSlot.values())
            skipExact.add(I18n.get("item.modifiers." + s.getName()));
        skipExact.add(I18n.get("item.modifiers.both_hands"));
        Set<String> attrNames = new HashSet<>();
        for (EquipmentSlot s : EquipmentSlot.values())
            for (Attribute a : this.stack.getAttributeModifiers(s).keySet())
                attrNames.add(I18n.get(a.getDescriptionId()));
        Set<String> modNames = new HashSet<>();
        ModList.get().getMods().forEach(m -> modNames.add(m.getDisplayName()));
        int loreColor = Frame.mix(Frame.lighten(this.look.color(), 0.35F), 0x9A9A9A, 0.45F);
        if (packLore != null && packLore.text() != null) {
            Component l = Fonts.silk("“" + I18n.get(packLore.text()) + "”").withStyle(st -> st.withColor(loreColor).withItalic(true));
            this.lore.addAll(this.font.split(l, maxLeft + GEM_COL));
        }

        String dmgName = I18n.get(Attributes.ATTACK_DAMAGE.getDescriptionId()), armorName = I18n.get(Attributes.ARMOR.getDescriptionId());
        for (int i = 1; i < lines.size(); i++) {
            FormattedText t = lines.get(i);
            // sin los códigos de formato (§) que algunos mods meten en el texto
            String s = ChatFormatting.stripFormatting(t.getString());
            if (s == null) s = "";
            String trimmed = s.trim();
            if (trimmed.isEmpty() || skipExact.contains(s) || skipExact.contains(trimmed)) continue;
            // daño o armadura infinitos que el mod escribe aparte (Re-Avaritia): van a los números grandes
            if (INFINITE.matcher(trimmed).find()) {
                if (trimmed.contains(dmgName) || trimmed.contains("Attack Damage")) {
                    this.infiniteDamage = true;
                    continue;
                }
                if (trimmed.contains(armorName) || trimmed.endsWith("Armor")) {
                    this.infiniteArmor = true;
                    continue;
                }
            }
            // líneas de atributos que ya están en las stats: "+4 Velocidad de ataque" o "Velocidad de ataque: 4"
            if (DIGIT.matcher(s).find() && attrNames.stream().anyMatch(s::contains)) continue;
            boolean hidden = false;
            for (Integration in : Integration.ALL)
                hidden |= in.hideLine(s);
            if (hidden) continue;
            if (modNames.contains(trimmed)) {
                this.modLine.addAll(this.font.split(Fonts.silk(trimmed).withStyle(ChatFormatting.ITALIC), maxLeft));
                continue;
            }
            if (italic(t) || t.getString().startsWith("§o") || t.getString().matches("^(§.)*§o.*")) {
                this.lore.addAll(this.font.split(Fonts.silk(trimmed).withStyle(st -> st.withColor(loreColor).withItalic(true)), maxLeft + GEM_COL));
                continue;
            }
            for (FormattedCharSequence seq : this.font.split(Fonts.restyle(t, Fonts.SILK), maxLeft)) {
                this.rows.add(new Row(seq, null, 0, null, false));
                widest = Math.max(widest, this.font.width(seq));
            }
        }

        if (this.infiniteDamage || this.infiniteArmor) {
            for (int bi = 0; bi < this.big.size(); bi++) {
                Big b = this.big.get(bi);
                boolean dmg = b.label().equals(I18n.get("codextooltips.damage")) || b.label().equals(I18n.get("codextooltips.crit"));
                boolean arm = b.label().equals(I18n.get("codextooltips.armor")) || b.label().equals(I18n.get("codextooltips.toughness"));
                if ((dmg && this.infiniteDamage) || (arm && this.infiniteArmor)) this.big.set(bi, new Big(b.label(), "∞", b.color(), Double.POSITIVE_INFINITY));
            }
        }

        // ---- Encantamientos: siempre todos, con nivel, aunque el ítem los tenga ocultos
        if (!enchants.isEmpty() && CodexConfig.ENCHANTMENTS.get()) {
            this.rows.add(new Row(Fonts.silk(Component.translatable("codextooltips.enchantments")).withStyle(s -> s.withColor(0x8A8A8A)).getVisualOrderText(), null, 0, null, false));
            for (Map.Entry<Enchantment, Integer> en : enchants.entrySet()) {
                boolean curse = en.getKey().isCurse();
                Component c = Fonts.silk(en.getKey().getFullname(en.getValue()).getString()).withStyle(curse ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE);
                String icon = "rune";
                for (FormattedCharSequence seq : this.font.split(c, maxLeft - 11)) {
                    this.rows.add(new Row(seq, icon, curse ? 0xFF5555 : 0xFF77FF, null, true));
                    widest = Math.max(widest, this.font.width(seq) + 11);
                    icon = null;
                }
            }
        }

        // ---- Durabilidad
        if (!this.stack.isDamageableItem()) {
            this.durFrac = -1;
        }
        else {
            int max = this.stack.getMaxDamage(), cur = max - this.stack.getDamageValue();
            this.durFrac = max <= 0 ? 1 : cur / (float) max;
        }

        // ---- Gemas engastadas: en la columna derecha la gema con su nombre y calidad;
        // lo que suma va en la lista de stats, con un mini ícono de la gema
        List<Integration.Socket> sockets = new ArrayList<>();
        for (Integration in : Integration.ALL)
            sockets.addAll(in.sockets(this.stack));
        for (Integration.Socket sk : sockets) {
            if (!sk.isEmpty()) {
                List<FormattedCharSequence> n = this.font.split(Fonts.silk(sk.name()), GEM_COL);
                FormattedCharSequence q = sk.quality() == null ? null : Fonts.silk(sk.quality()).withStyle(Style.EMPTY.withColor(sk.qualityColor())).getVisualOrderText();
                this.gems.add(new GemCell(sk, n, q, 18 + (n.size() + (q == null ? 0 : 1)) * 8 + 4));
                boolean first = true;
                for (Component bonus : sk.bonus()) {
                    for (FormattedCharSequence seq : this.font.split(Fonts.silk(bonus), maxLeft - 11)) {
                        this.rows.add(new Row(seq, null, 0, first ? sk.gem() : null, true));
                        widest = Math.max(widest, this.font.width(seq) + 11);
                        first = false;
                    }
                }
                for (Component sub : sk.substats()) {
                    Component line = Fonts.silk("· ").withStyle(ChatFormatting.DARK_GRAY).append(Fonts.silk(sub));
                    for (FormattedCharSequence seq : this.font.split(line, maxLeft - 11)) {
                        this.rows.add(new Row(seq, null, 0, null, true));
                        widest = Math.max(widest, this.font.width(seq) + 11);
                    }
                }
            }
            else {
                this.gems.add(new GemCell(sk, this.font.split(Fonts.silk(Component.translatable("codextooltips.empty_socket")), GEM_COL), null, 18 + 8 + 4));
            }
        }

        this.stars = this.stack.hasTag() ? Mth.clamp(this.stack.getTag().getInt("CodexStars"), 0, MAX_STARS) : 0;
        this.rightCol = !this.gems.isEmpty() || this.tier >= 1;

        // ---- Medidas (las mismas cuentas que el dibujo)
        int bigW = 0;
        for (Big b : this.big)
            bigW += Math.max(this.font.width(Fonts.silk(b.label())), this.font.width(Fonts.silk(b.value())) * 2) + 14 + (pinned ? 22 : 0);
        int chipsW = 0;
        for (Chip c : this.chips)
            chipsW += this.chipWidth(c) + 3;
        int loreW = 0;
        for (FormattedCharSequence l : this.lore)
            loreW = Math.max(loreW, this.font.width(l));
        this.leftWidth = Math.max(Math.max(widest, bigW), 120);
        int bodyW = Math.max(this.leftWidth + (this.rightCol ? 10 + GEM_COL : 0), loreW) + DUR_W;
        int headW = Math.max(Math.max((int) (nameW * this.nameScale) + 16, chipsW + 8), this.font.width(this.subtitle) + 8);
        if (this.banner != null) headW = Math.max(headW, (int) (this.font.width(this.banner) * BANNER_SCALE) + 30);
        this.width = PAD * 2 + Math.max(bodyW, headW);

        int hh = PAD;
        if (this.banner != null) hh += BANNER_H + 1;
        hh += NAME_LINE + 9;
        if (!this.chips.isEmpty()) hh += 14;
        this.headerHeight = hh + 6;

        int left = (this.big.isEmpty() ? 0 : 26) + this.rows.size() * LINE;
        int right = 0;
        if (!this.gems.isEmpty()) {
            right = 11;
            for (GemCell g : this.gems)
                right += g.height();
        }
        if (this.rightCol) right += 11 + MAX_STARS * 9;
        this.bodyHeight = Math.max(left, right);
        int foot = 0;
        if (!this.lore.isEmpty()) foot += 8 + this.lore.size() * LINE;
        if (!this.modLine.isEmpty()) foot += 3 + this.modLine.size() * LINE;
        this.footerHeight = foot;

        this.compact = !pinned && Keys.compactHeld() && !Keys.compareHeld();
        if (this.compact) {
            int gemsW = this.gems.size() * 18;
            this.compactWidth = PAD * 2 + Math.max(Math.max((int) (nameW * this.nameScale), bigW), Math.max(gemsW, this.font.width(this.subtitle)));
            this.fullHeight = PAD + (this.banner != null ? BANNER_H + 1 : 0) + NAME_LINE + 9 + (this.big.isEmpty() ? 0 : 26) + (this.gems.isEmpty() ? 0 : 18) + PAD - 2;
            this.visibleHeight = this.fullHeight;
        }
        else {
            this.compactWidth = 0;
            this.fullHeight = this.headerHeight + this.bodyHeight + this.footerHeight + PAD;
            // en la comparación el tooltip ocupa todo el alto disponible; suelto, solo lo que necesita
            this.visibleHeight = pinned ? Math.max(60, maxHeight) : Math.min(this.fullHeight, Math.max(60, maxHeight));
            if (!pinned) {
                if (!ItemStack.matches(this.stack, CodexTooltip.scrollStack)) {
                    CodexTooltip.scrollStack = this.stack.copy();
                    CodexTooltip.scroll = 0;
                }
                CodexTooltip.maxScroll = this.fullHeight - this.visibleHeight;
                CodexTooltip.scroll = Mth.clamp(CodexTooltip.scroll, 0, Math.max(0, CodexTooltip.maxScroll));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Datos

    /** Los atributos de la primera ranura donde el ítem da alguno (el escudo los repite en las dos manos). */
    private Multimap<Attribute, AttributeModifier> modifiers(EquipmentSlot[] slots) {
        Multimap<Attribute, AttributeModifier> first = null;
        for (EquipmentSlot s : slots) {
            Multimap<Attribute, AttributeModifier> m = this.stack.getAttributeModifiers(s);
            if (first == null) first = m;
            if (!m.isEmpty()) return m;
        }
        return first != null ? first : this.stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
    }

    private static double value(Multimap<Attribute, AttributeModifier> mods, Attribute attr, double base) {
        double add = 0, mulBase = 0, mulTotal = 1;
        for (AttributeModifier m : mods.get(attr)) {
            if (m.getOperation() == Operation.ADDITION) add += m.getAmount();
            else if (m.getOperation() == Operation.MULTIPLY_BASE) mulBase += m.getAmount();
            else mulTotal *= 1 + m.getAmount();
        }
        double v = base + add;
        return (v + v * mulBase) * mulTotal;
    }

    /** "+30% Velocidad de ataque", "Velocidad de ataque 1.6" (valor base del arma) o null si no suma nada. */
    private static String statLine(Attribute attr, Collection<AttributeModifier> list) {
        double add = 0, pct = 0, absolute = Double.NaN;
        for (AttributeModifier m : list) {
            if (m.getId().equals(BASE_DAMAGE) || m.getId().equals(BASE_SPEED)) {
                var player = Minecraft.getInstance().player;
                double base = player != null ? player.getAttributeBaseValue(attr) : attr.getDefaultValue();
                absolute = (Double.isNaN(absolute) ? base : absolute) + m.getAmount();
            }
            else if (m.getOperation() == Operation.ADDITION) add += m.getAmount();
            else pct += m.getAmount();
        }
        String name = I18n.get(attr.getDescriptionId());
        if (!Double.isNaN(absolute)) return name + " " + fmt(absolute + add);
        List<String> parts = new ArrayList<>();
        if (Math.abs(add) >= 0.005) parts.add((add > 0 ? "+" : "") + fmt(add));
        if (Math.abs(pct) >= 0.0005) parts.add((pct > 0 ? "+" : "") + fmt(pct * 100) + "%");
        if (parts.isEmpty()) return null;
        return String.join(" ", parts) + " " + name;
    }

    /** La línea entera está en cursiva (historia o descripción del ítem). */
    private static boolean italic(FormattedText t) {
        boolean[] any = { false }, all = { true };
        t.visit((style, s) -> {
            if (!s.isBlank()) {
                any[0] = true;
                if (!style.isItalic()) all[0] = false;
            }
            return Optional.empty();
        }, Style.EMPTY);
        return any[0] && all[0];
    }

    private static String fmt(double d) {
        if (Double.isInfinite(d) || Math.abs(d) > 1e12) return "∞";
        return Math.abs(d - Math.rint(d)) < 0.05 ? String.valueOf((long) Math.rint(d)) : String.format("%.1f", d);
    }

    private int chipWidth(Chip c) {
        return this.font.width(c.text()) + 6 + (c.icon() != null ? 10 : 0);
    }

    int overflow() {
        return Math.max(0, this.fullHeight - this.visibleHeight);
    }

    int widthPx() {
        return this.compact ? this.compactWidth : this.width;
    }

    Double bigValue(String label) {
        for (Big b : this.big)
            if (b.label().equals(label)) return b.raw();
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // Dibujo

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
        int color = Frame.colorOf(this.look);
        if (this.compact) {
            this.renderCompact(x0, y0, gfx, color);
            return;
        }
        int w = this.width, h = this.visibleHeight;
        Frame.draw(gfx, x0, y0, w, h, color, this.tier);
        int max = this.pinned ? this.overflow() : CodexTooltip.maxScroll;
        int off = max > 0 ? (this.pinned ? Mth.clamp(this.localScroll, 0, max) : CodexTooltip.scroll) : 0;
        gfx.enableScissor(x0 + 2, y0 + 2, x0 + w - 2, y0 + h - 2);
        this.renderContent(x0, y0 - off, gfx, color);
        gfx.disableScissor();
        if (CodexConfig.DURABILITY.get()) this.renderDurabilityLine(x0, y0, w, h, gfx);
        if (max > 0) {
            int track = h - 12;
            int bar = Math.max(10, track * h / this.fullHeight);
            int by = y0 + 6 + (int) ((track - bar) * (off / (float) max));
            gfx.fill(x0 + w - 5, y0 + 6, x0 + w - 4, y0 + h - 6, 0x33FFFFFF);
            gfx.fill(x0 + w - 6, by, x0 + w - 3, by + bar, 0xCC000000 | Frame.lighten(color, 0.3F));
            if (off > 0) this.center(gfx, Component.literal("▲"), x0 + w / 2, y0 + 3, 0xCCFFFFFF);
            if (off < max) {
                gfx.fillGradient(x0 + 2, y0 + h - 26, x0 + w - 2, y0 + h - 2, 0x00000000, 0xE0000000);
                int bounce = (int) Math.round(Math.sin(Util.getMillis() / 160.0) * 1.5 + 1.5);
                this.center(gfx, Component.literal("▼"), x0 + w / 2, y0 + h - 21 + bounce, 0xEEFFFFFF);
                Component hint = this.pinned ? Component.translatable("codextooltips.scroll_hint_pinned")
                    : Component.translatable("codextooltips.scroll_hint", Keys.name(Keys.SCROLL));
                this.center(gfx, Fonts.silk(hint), x0 + w / 2, y0 + h - 11, 0xFFB0B0B0);
            }
        }
    }

    private void drawBanner(GuiGraphics gfx, int cx, int y, int color) {
        float s = BANNER_SCALE;
        int tw = this.font.width(this.banner);
        int bw = (int) (tw * s) + 20;
        gfx.fill(cx - bw / 2, y, cx + bw / 2, y + 1, 0xFF000000 | color);
        gfx.fill(cx - bw / 2, y + BANNER_H - 1, cx + bw / 2, y + BANNER_H, 0xFF000000 | color);
        gfx.pose().pushPose();
        gfx.pose().translate(cx - tw * s / 2F, y + 2, 0);
        gfx.pose().scale(s, s, 1);
        gfx.drawString(this.font, this.banner, 0, 0, 0xFF000000 | Frame.lighten(color, 0.55F), false);
        gfx.pose().popPose();
    }

    private void drawName(GuiGraphics gfx, int cx, int y, int color, boolean glow) {
        gfx.pose().pushPose();
        float nw = this.font.width(this.name) * this.nameScale;
        gfx.pose().translate(cx - nw / 2F, y + 1, 0);
        gfx.pose().scale(this.nameScale, this.nameScale, 1);
        if (glow) {
            int g = 0x50000000 | color;
            gfx.drawString(this.font, this.name, -1, 0, g, false);
            gfx.drawString(this.font, this.name, 1, 0, g, false);
            gfx.drawString(this.font, this.name, 0, -1, g, false);
            gfx.drawString(this.font, this.name, 0, 1, g, false);
        }
        gfx.drawString(this.font, this.name, 0, 0, 0xFF000000 | Frame.lighten(color, 0.45F), false);
        gfx.pose().popPose();
    }

    /** Rareza entre dos líneas, nombre con resplandor, tipo y cuadros. Devuelve dónde sigue. */
    private int renderHeader(int x0, int y, int w, GuiGraphics gfx, int color) {
        int cx = x0 + w / 2;
        if (this.banner != null) {
            this.drawBanner(gfx, cx, y, color);
            y += BANNER_H + 1;
        }
        this.drawName(gfx, cx, y, color, true);
        y += NAME_LINE;
        this.center(gfx, this.subtitle, cx, y, 0xFF8F8F8F);
        y += 9;
        if (!this.chips.isEmpty()) {
            int total = -3;
            for (Chip c : this.chips)
                total += this.chipWidth(c) + 3;
            int x = cx - total / 2;
            y += 2;
            for (Chip c : this.chips) {
                int cw = this.chipWidth(c);
                gfx.fill(x, y, x + cw, y + 11, 0x10FFFFFF);
                gfx.renderOutline(x, y, cw, 11, 0xFF000000 | c.color());
                int tx = x + 3;
                if (c.icon() != null) {
                    Icons.draw(gfx, c.icon(), c.color(), tx, y + 2);
                    tx += 10;
                }
                gfx.drawString(this.font, c.text(), tx, y + 1, 0xFF000000 | c.color(), false);
                x += cw + 3;
            }
            y += 12;
        }
        // divisor
        for (int i = 0; i < w - 2 * PAD; i++) {
            float t = 1 - Math.abs(i / (float) (w - 2 * PAD) * 2 - 1);
            gfx.fill(x0 + PAD + i, y + 2, x0 + PAD + i + 1, y + 3, ((int) (t * 0x88) << 24) | 0xFFFFFF);
        }
        return y + 6;
    }

    private int drawBig(GuiGraphics gfx, int bx, int y, Big b, boolean diff) {
        Component label = Fonts.silk(b.label());
        Component val = Fonts.silk(b.value());
        gfx.drawString(this.font, label, bx, y, 0xFF8A8A8A, false);
        gfx.pose().pushPose();
        gfx.pose().translate(bx, y + 6, 0);
        gfx.pose().scale(2F, 2F, 1);
        gfx.drawString(this.font, val, 0, 0, 0xFF000000 | b.color(), false);
        gfx.pose().popPose();
        int vw = this.font.width(val) * 2;
        int extra = 0;
        // comparación: diferencia contra el primer ítem, en verde si sube y en rojo si baja
        Double other = diff && this.compareTo != null ? this.compareTo.bigValue(b.label()) : null;
        if (other != null) {
            double d = b.raw() - other;
            if (Math.abs(d) >= 0.05) {
                Component ds = Fonts.silk((d > 0 ? "+" : "") + fmt(d));
                gfx.drawString(this.font, ds, bx + vw + 3, y + 14, d > 0 ? 0xFF6BE36B : 0xFFFF6B6B, false);
                extra = this.font.width(ds) + 4;
            }
        }
        return bx + Math.max(this.font.width(label), vw + extra) + 14;
    }

    private void renderContent(int x0, int y0, GuiGraphics gfx, int color) {
        int w = this.width;
        int y = this.renderHeader(x0, y0 + PAD, w, gfx, color);

        // columna izquierda: números grandes, stats y líneas
        int lx = x0 + PAD;
        int ly = y;
        if (!this.big.isEmpty()) {
            int bx = lx;
            for (Big b : this.big)
                bx = this.drawBig(gfx, bx, ly, b, true);
            ly += 26;
        }
        for (Row r : this.rows) {
            int tx = r.indent() ? lx + 11 : lx;
            if (r.icon() != null) {
                Icons.draw(gfx, r.icon(), r.iconColor(), lx, ly + 1);
            }
            else if (r.gem() != null) {
                gfx.pose().pushPose();
                gfx.pose().translate(lx, ly, 0);
                gfx.pose().scale(0.5F, 0.5F, 1);
                gfx.renderFakeItem(r.gem(), 0, 0);
                gfx.pose().popPose();
            }
            gfx.drawString(this.font, r.text(), tx, ly, 0xFFD6D6D6, false);
            ly += LINE;
        }

        // columna derecha: gemas y estrellas de mejora
        if (this.rightCol) {
            int gx = x0 + PAD + this.leftWidth + 10;
            int gy = y;
            int gc = gx + GEM_COL / 2;
            gfx.fill(gx - 5, y, gx - 4, y + this.bodyHeight, 0x1AFFFFFF);
            if (!this.gems.isEmpty()) {
                this.center(gfx, Fonts.silk(Component.translatable("codextooltips.gems")), gc, gy, 0xFF8A8A8A);
                gy += 11;
            }
            for (GemCell g : this.gems) {
                int icx = gc - 8;
                if (!g.socket().isEmpty()) {
                    gfx.fill(icx - 1, gy - 1, icx + 17, gy + 17, 0x40000000 | (g.socket().qualityColor() & 0xFFFFFF));
                    gfx.renderFakeItem(g.socket().gem(), icx, gy);
                }
                else {
                    Frame.emptySocket(gfx, icx, gy);
                }
                int ty = gy + 18;
                for (FormattedCharSequence s : g.name()) {
                    gfx.drawString(this.font, s, gc - this.font.width(s) / 2, ty, g.socket().isEmpty() ? 0xFF9A9A9A : 0xFFE0E0E0, false);
                    ty += 8;
                }
                if (g.quality() != null) {
                    gfx.drawString(this.font, g.quality(), gc - this.font.width(g.quality()) / 2, ty, 0xFFFFFFFF, false);
                }
                gy += g.height();
            }
            this.center(gfx, Fonts.silk(Component.translatable("codextooltips.upgrade")), gc, gy, 0xFF8A8A8A);
            gy += 11;
            for (int i = 0; i < MAX_STARS; i++) {
                Icons.draw(gfx, "star", i < this.stars ? 0xFFD75E : 0x3A3A3A, gc - 4, gy);
                gy += 9;
            }
        }

        // abajo: historia y mod
        int fy = y + this.bodyHeight;
        if (!this.lore.isEmpty()) {
            fy += 3;
            gfx.fill(lx, fy, x0 + w - PAD - DUR_W, fy + 1, 0x44000000 | color);
            fy += 5;
            for (FormattedCharSequence l : this.lore) {
                gfx.drawString(this.font, l, lx, fy, 0xFFC0C0C0, false);
                fy += LINE;
            }
        }
        if (!this.modLine.isEmpty()) {
            fy += 3;
            for (FormattedCharSequence l : this.modLine) {
                gfx.drawString(this.font, l, lx, fy, 0xFF5566FF, false);
                fy += LINE;
            }
        }
    }

    private void renderCompact(int x0, int y0, GuiGraphics gfx, int color) {
        int w = this.compactWidth, h = this.visibleHeight;
        Frame.draw(gfx, x0, y0, w, h, color, Math.min(this.tier, 3));
        int cx = x0 + w / 2;
        int y = y0 + PAD;
        if (this.banner != null) {
            this.drawBanner(gfx, cx, y, color);
            y += BANNER_H + 1;
        }
        this.drawName(gfx, cx, y, color, false);
        y += NAME_LINE;
        this.center(gfx, this.subtitle, cx, y, 0xFF8F8F8F);
        y += 9;
        if (!this.big.isEmpty()) {
            int total = -14;
            for (Big b : this.big)
                total += Math.max(this.font.width(Fonts.silk(b.label())), this.font.width(Fonts.silk(b.value())) * 2) + 14;
            int bx = cx - total / 2;
            for (Big b : this.big)
                bx = this.drawBig(gfx, bx, y, b, false);
            y += 26;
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

    /**
     * Línea de durabilidad: su propia columna pegada al borde derecho, de arriba a abajo del marco.
     * Se vacía desde arriba y pasa de verde a amarillo a rojo; si es irrompible queda llena en cian.
     */
    private void renderDurabilityLine(int x0, int y0, int w, int h, GuiGraphics gfx) {
        int x = x0 + w - 7, top = y0 + 6, bottom = y0 + h - 6, lw = 2;
        gfx.fill(x, top, x + lw, bottom, 0xFF151515);
        if (this.durFrac < 0) {
            gfx.fill(x, top, x + lw, bottom, 0xFF6FE7FF);
            return;
        }
        float f = Mth.clamp(this.durFrac, 0, 1);
        int col = f > 0.5F ? Frame.mix(0xE0C040, 0x55DD55, (f - 0.5F) * 2) : Frame.mix(0xE05050, 0xE0C040, f * 2);
        int fillTop = bottom - Math.round((bottom - top) * f);
        gfx.fill(x, fillTop, x + lw, bottom, 0xFF000000 | col);
    }

    private void center(GuiGraphics gfx, Component c, int cx, int y, int color) {
        gfx.drawString(this.font, c, cx - this.font.width(c) / 2, y, color, false);
    }
}
