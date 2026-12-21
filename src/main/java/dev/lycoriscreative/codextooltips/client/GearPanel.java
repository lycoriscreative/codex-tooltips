package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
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
 * Tooltip de equipo, dibujado como la lámina (Tooltip.dc.html) con sus medidas exactas:
 * <ol>
 * <li>Arriba: la rareza entre dos líneas, el nombre en Cinzel con resplandor, el tipo y los cuadros de rango y elementos.</li>
 * <li>En el medio: números grandes, las stats con su ícono, el resto de las líneas y los encantamientos;
 * a la derecha la columna de gemas y las estrellas de mejora.</li>
 * <li>Abajo: la historia en cursiva y el mod de donde viene.</li>
 * </ol>
 * PanelArt lo dibuja con Java2D en píxeles de pantalla (no en la escala de la interfaz de Minecraft) y aquí se
 * sube como textura; las gemas las dibuja Minecraft encima. El tamaño sigue a la resolución de la ventana.
 */
public class GearPanel implements ClientTooltipComponent {

    private static final UUID BASE_DAMAGE = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    private static final UUID BASE_SPEED = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern INFINITE = Pattern.compile("(?i)infinit|∞");
    static final int MAX_STARS = 5;

    private final ItemStack stack;
    private final CodexData.Look look;
    private final int tier;
    private final PanelArt.Spec spec = new PanelArt.Spec();
    private String key;
    /** Cada número grande: etiqueta, valor y color, para la comparación. */
    private final List<String> bigLabel = new ArrayList<>();
    private final List<Double> bigRaw = new ArrayList<>();
    private final List<Integer> bigColor = new ArrayList<>();
    private boolean compared;
    private final List<ItemStack> gemItems = new ArrayList<>();
    private final List<ItemStack> rowGems = new ArrayList<>();

    /** Píxeles de pantalla por píxel de CSS, y píxeles de interfaz por píxel de CSS. */
    private final float S, k;
    private final float cssFull, cssVisible;
    private final int width, visibleHeight, fullHeight;
    private final boolean compact;

    /** Fijado en una comparación: se desplaza con su propio valor y no toca el del tooltip suelto. */
    private final boolean pinned;
    int localScroll = 0;
    GearPanel compareTo;

    public GearPanel(CodexTooltip.GearComponent comp) {
        this(comp, false, defaultMaxHeight());
    }

    static int defaultMaxHeight() {
        int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return sh - 2 * CodexTooltip.margin(sh);
    }

    /** Píxeles de pantalla por píxel de CSS: la lámina en una ventana de 1080 de alto es 1:1. */
    static float screenScale() {
        double conf = CodexConfig.PANEL_SCALE.get();
        if (conf > 0) return (float) conf;
        int wh = Minecraft.getInstance().getWindow().getHeight();
        return Math.max(0.75F, wh / 1080F);
    }

    public GearPanel(CodexTooltip.GearComponent comp, boolean pinned, int maxHeight) {
        this.pinned = pinned;
        this.stack = comp.stack();
        List<FormattedText> lines = comp.lines();
        PanelArt.Spec s = this.spec;

        // ---- Identidad: rareza, nombre, tipo y cuadros
        this.look = Gear.rarity(this.stack);
        this.tier = this.look.frame();
        CodexData.Info info = CodexData.get(this.stack);
        boolean common = "common".equals(this.look.id()) && info == null;
        PanelArt.palette(s, this.look.color());
        s.banner = common ? null : this.look.name().getString().toUpperCase();
        s.name = (lines.isEmpty() ? this.stack.getHoverName() : lines.get(0)).getString();
        s.namePx = this.tier >= 7 ? 22 : 18;
        s.sub = Gear.category(this.stack).getString();
        s.gemsLabel = I18n.get("codextooltips.gems");
        s.upgradeLabel = I18n.get("codextooltips.upgrade");

        Gear.Kind kind = Gear.kind(this.stack);
        EquipmentSlot[] slots = Gear.slots(this.stack);
        int light = Art.lighten(this.look.color(), 0.45F);
        if (info != null && info.rank10() >= 0 && CodexConfig.RANK.get()) {
            s.chips.add(new PanelArt.Chip(I18n.get("codextooltips.rank", CodexData.rankText(info)), light));
        }
        Multimap<Attribute, AttributeModifier> mods = this.modifiers(slots);
        for (Map.Entry<Attribute, CodexData.AttrStyle> st : CodexData.styles().entrySet()) {
            if (st.getValue().chip() && mods.containsKey(st.getKey())) {
                s.chips.add(new PanelArt.Chip(I18n.get(st.getKey().getDescriptionId()), st.getValue().color()));
            }
        }
        Integer pr = playerRank10();
        if (info != null && info.rank10() >= 0 && pr != null && pr < info.rank10()) {
            s.lockTitle = I18n.get("codextooltips.locked", CodexData.rankText(info), (pr / 10) + "." + (pr % 10));
            s.lockDetail = I18n.get("codextooltips.locked_detail");
        }
        CodexData.Lore packLore = CodexData.lore(this.stack);
        if (packLore != null && packLore.set() != null) {
            s.chips.add(new PanelArt.Chip(I18n.get(packLore.set()), Art.lighten(this.look.color(), 0.6F)));
        }

        // ---- Números grandes
        Set<Attribute> inBig = new HashSet<>();
        Attribute critAttr = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation("attributeslib", "crit_damage"));
        if (kind == Gear.Kind.WEAPON || kind == Gear.Kind.TOOL) {
            double dmg = value(mods, Attributes.ATTACK_DAMAGE, 1);
            double crit = dmg * (critAttr == null ? 1.5 : value(mods, critAttr, 1.5));
            this.addBig(I18n.get("codextooltips.damage"), dmg, 0xFFFFFF);
            this.addBig(I18n.get("codextooltips.crit"), crit, 0xFF9A6B);
            inBig.add(Attributes.ATTACK_DAMAGE);
            if (critAttr != null) inBig.add(critAttr);
        }
        else if (kind == Gear.Kind.ARMOR || (kind == Gear.Kind.SHIELD && mods.containsKey(Attributes.ARMOR))) {
            if (kind == Gear.Kind.SHIELD) this.addBig(I18n.get("codextooltips.block"), 100, 0xFFFFFF);
            this.addBig(I18n.get("codextooltips.armor"), value(mods, Attributes.ARMOR, 0), 0xFFFFFF);
            this.addBig(I18n.get("codextooltips.toughness"), value(mods, Attributes.ARMOR_TOUGHNESS, 0), 0xFFCF9A);
            inBig.add(Attributes.ARMOR);
            inBig.add(Attributes.ARMOR_TOUGHNESS);
        }
        else if (kind == Gear.Kind.SHIELD) {
            this.addBig(I18n.get("codextooltips.block"), 100, 0xFFFFFF);
        }

        // ---- Stats: salen de los atributos del ítem, cada una con su ícono y su color
        for (Map.Entry<Attribute, Collection<AttributeModifier>> en : mods.asMap().entrySet()) {
            Attribute attr = en.getKey();
            if (inBig.contains(attr)) continue;
            String line = statLine(attr, en.getValue());
            if (line == null) continue;
            CodexData.AttrStyle st = CodexData.style(attr);
            int col = line.startsWith("-") ? 0xFF6B6B : st != null ? st.color() : 0xD9D9D9;
            String icon = st != null ? st.icon() : "dot";
            ResourceLocation aid = ForgeRegistries.ATTRIBUTES.getKey(attr);
            this.row(core(aid == null ? attr.getDescriptionId() : aid.getPath()) ? G_CORE : G_OTHER_STATS, new PanelArt.Row(icon, col, line, col, null, false, true), ItemStack.EMPTY);
        }

        // ---- El resto de las líneas: se quitan las que ya se muestran (atributos, encantamientos, durabilidad)
        Set<String> skipExact = new HashSet<>();
        Map<Enchantment, Integer> enchants = EnchantmentHelper.getEnchantments(this.stack);
        for (Map.Entry<Enchantment, Integer> en : enchants.entrySet())
            skipExact.add(en.getKey().getFullname(en.getValue()).getString());
        if (this.stack.isDamageableItem())
            skipExact.add(Component.translatable("item.durability", this.stack.getMaxDamage() - this.stack.getDamageValue(), this.stack.getMaxDamage()).getString());
        skipExact.add(Component.translatable("item.unbreakable").getString());
        for (EquipmentSlot sl : EquipmentSlot.values())
            skipExact.add(I18n.get("item.modifiers." + sl.getName()));
        skipExact.add(I18n.get("item.modifiers.both_hands"));
        Set<String> attrNames = new HashSet<>();
        for (EquipmentSlot sl : EquipmentSlot.values())
            for (Attribute a : this.stack.getAttributeModifiers(sl).keySet())
                attrNames.add(I18n.get(a.getDescriptionId()));
        Set<String> modNames = new HashSet<>();
        ModList.get().getMods().forEach(m -> modNames.add(m.getDisplayName()));
        List<String> lore = new ArrayList<>();
        if (packLore != null && packLore.text() != null) lore.add("“" + I18n.get(packLore.text()) + "”");

        List<String> otherText = new ArrayList<>();
        List<Integer> otherColor = new ArrayList<>();
        List<String> otherKey = new ArrayList<>();
        boolean infiniteDamage = false, infiniteArmor = false;
        String dmgName = I18n.get(Attributes.ATTACK_DAMAGE.getDescriptionId()), armorName = I18n.get(Attributes.ARMOR.getDescriptionId());
        for (int i = 1; i < lines.size(); i++) {
            FormattedText t = lines.get(i);
            // sin los códigos de formato (§) que algunos mods meten en el texto
            String str = ChatFormatting.stripFormatting(t.getString());
            if (str == null) str = "";
            String trimmed = str.trim();
            if (trimmed.isEmpty() || skipExact.contains(str) || skipExact.contains(trimmed)) continue;
            // daño o armadura infinitos que el mod escribe aparte (Re-Avaritia): van a los números grandes
            if (INFINITE.matcher(trimmed).find()) {
                if (trimmed.contains(dmgName) || trimmed.contains("Attack Damage")) {
                    infiniteDamage = true;
                    continue;
                }
                if (trimmed.contains(armorName) || trimmed.endsWith("Armor")) {
                    infiniteArmor = true;
                    continue;
                }
            }
            // líneas de atributos que ya están en las stats: "+4 Velocidad de ataque" o "Velocidad de ataque: 4"
            if (DIGIT.matcher(str).find() && attrNames.stream().anyMatch(str::contains)) continue;
            boolean hidden = false;
            for (Integration in : Integration.ALL)
                hidden |= in.hideLine(str);
            if (hidden) continue;
            if (modNames.contains(trimmed)) {
                s.modLine = trimmed;
                continue;
            }
            if (italic(t) || t.getString().startsWith("§o") || t.getString().matches("^(§.)*§o.*")) {
                lore.add(trimmed);
                continue;
            }
            otherText.add(trimmed);
            otherColor.add(firstColor(t, 0xD6D6D6));
            otherKey.add(langKey(t));
        }
        lore.addAll(this.otherLines(otherText, otherColor, otherKey));
        if (!lore.isEmpty()) s.lore = String.join(" ", lore);
        if (infiniteDamage || infiniteArmor) {
            for (int i = 0; i < this.bigLabel.size(); i++) {
                String l = this.bigLabel.get(i);
                boolean dmg = l.equals(I18n.get("codextooltips.damage")) || l.equals(I18n.get("codextooltips.crit"));
                boolean arm = l.equals(I18n.get("codextooltips.armor")) || l.equals(I18n.get("codextooltips.toughness"));
                if ((dmg && infiniteDamage) || (arm && infiniteArmor)) this.bigRaw.set(i, Double.POSITIVE_INFINITY);
            }
        }
        this.fillBig();

        // ---- Encantamientos: siempre todos, con nivel, aunque el ítem los tenga ocultos
        if (!enchants.isEmpty() && CodexConfig.ENCHANTMENTS.get()) {
            for (Map.Entry<Enchantment, Integer> en : enchants.entrySet()) {
                boolean curse = en.getKey().isCurse();
                int col = curse ? 0xFF5555 : 0xFF77FF;
                this.row(G_ENCHANT, new PanelArt.Row("rune", col, en.getKey().getFullname(en.getValue()).getString(), col, null, false, true), ItemStack.EMPTY);
            }
        }

        // ---- Durabilidad: línea en el borde derecho; cian si es irrompible
        if (!CodexConfig.DURABILITY.get()) s.durability = Float.NaN;
        else if (!this.stack.isDamageableItem()) s.durability = -1;
        else {
            int max = this.stack.getMaxDamage(), cur = max - this.stack.getDamageValue();
            s.durability = max <= 0 ? 1 : cur / (float) max;
        }

        // ---- Gemas engastadas: en la columna derecha la gema con su nombre y calidad;
        // lo que suma va en la lista de stats, con la gema en chico al lado
        List<Integration.Socket> sockets = new ArrayList<>();
        for (Integration in : Integration.ALL)
            sockets.addAll(in.sockets(this.stack));
        for (Integration.Socket sk : sockets) {
            if (!sk.isEmpty()) {
                s.gems.add(new PanelArt.Gem(sk.name().getString(), sk.quality() == null ? null : sk.quality().getString(), sk.qualityColor(), sk.qualityColor(), false));
                this.gemItems.add(sk.gem());
                boolean first = true;
                for (Component bonus : sk.bonus()) {
                    this.row(G_GEMS, new PanelArt.Row(null, 0, bonus.getString(), firstColor(bonus, 0xD6D6D6), null, first, true), first ? sk.gem() : ItemStack.EMPTY);
                    first = false;
                }
                for (Component sub : sk.substats())
                    this.row(G_GEMS, new PanelArt.Row(null, 0, "· " + sub.getString(), firstColor(sub, 0xB0B0B0), null, false, true), ItemStack.EMPTY);
            }
            else {
                s.gems.add(new PanelArt.Gem(I18n.get("codextooltips.empty_socket"), null, 0, 0, true));
                this.gemItems.add(ItemStack.EMPTY);
            }
        }
        this.flushRows();
        s.stars = this.stack.hasTag() ? Mth.clamp(this.stack.getTag().getInt("CodexStars"), 0, MAX_STARS) : 0;
        s.rightCol = !s.gems.isEmpty() || this.tier >= 1;

        // ---- Medidas: CSS a píxeles de pantalla (S) y a píxeles de interfaz (k)
        this.compact = !pinned && Keys.compactHeld() && !Keys.compareHeld();
        s.compact = this.compact;
        this.S = screenScale();
        this.k = this.S / (float) Minecraft.getInstance().getWindow().getGuiScale();
        this.key = s.key();
        this.cssFull = (Art.ready() ? PanelArt.measure(s) : 40) + 2 * PanelArt.BORDER;
        float maxCss = Math.max(60, maxHeight) / this.k;
        this.cssVisible = this.compact ? this.cssFull : pinned ? maxCss : Math.min(this.cssFull, maxCss);
        this.width = (int) Math.ceil(s.width * this.k);
        this.visibleHeight = (int) Math.ceil(this.cssVisible * this.k);
        this.fullHeight = (int) Math.ceil(this.cssFull * this.k);
        if (!pinned && !this.compact) {
            if (!ItemStack.matches(this.stack, CodexTooltip.scrollStack)) {
                CodexTooltip.scrollStack = this.stack.copy();
                CodexTooltip.scroll = 0;
            }
            CodexTooltip.maxScroll = this.overflow();
            CodexTooltip.scroll = Mth.clamp(CodexTooltip.scroll, 0, Math.max(0, CodexTooltip.maxScroll));
        }
    }

    /** Rango del jugador por diez: el de prueba de la configuración, o el que dé un mod de rangos. */
    static Integer playerRank10() {
        double test = CodexConfig.TEST_PLAYER_RANK.get();
        if (test >= 0) return (int) Math.round(test * 10);
        for (Integration in : Integration.ALL) {
            Integer r = in.playerRank10();
            if (r != null) return r;
        }
        return null;
    }

    private static final Pattern BRACKETS = Pattern.compile("^\\[(.+)]$");

    /**
     * Las líneas que quedan, de otros mods. Un hechizo imbuido (Iron's Spells: "Hechizo imbuido:", "[Nombre 5]",
     * la descripción y sus datos en color) se pasa a una caja de habilidad como en la lámina.
     */
    private List<String> otherLines(List<String> text0, List<Integer> color0, List<String> keys0) {
        // una línea con saltos ("Golpe de sol\nCon la mano vacía…") se parte, con la misma clave y color
        List<String> text = new ArrayList<>();
        List<Integer> color = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < text0.size(); i++) {
            for (String part : text0.get(i).split("\\R")) {
                if (part.isBlank()) continue;
                text.add(part.trim());
                color.add(color0.get(i));
                keys.add(keys0.get(i));
            }
        }
        int n = text.size();
        List<Abilities.Line> rest = new ArrayList<>();
        List<PanelArt.Ability> spells = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            boolean header = text.get(i).endsWith(":") && i + 1 < n && BRACKETS.matcher(text.get(i + 1)).matches();
            if (!header) {
                rest.add(new Abilities.Line(text.get(i), color.get(i), keys.get(i)));
                continue;
            }
            var m = BRACKETS.matcher(text.get(i + 1));
            m.matches();
            String name = m.group(1);
            List<String> desc = new ArrayList<>(), data = new ArrayList<>();
            int j = i + 2;
            while (j < n && !(text.get(j).endsWith(":") && j + 1 < n && BRACKETS.matcher(text.get(j + 1)).matches())) {
                int c = color.get(j);
                boolean plain = c == 0xD6D6D6 || c == 0xFFFFFF || c == 0xAAAAAA || c == 0x555555;
                if (plain && data.isEmpty()) desc.add(text.get(j));
                else data.add(text.get(j));
                j++;
            }
            spells.add(new PanelArt.Ability(I18n.get("codextooltips.spell"), null, name, 0x8FB4FF, String.join(" ", desc), String.join(" · ", data)));
            i = j - 1;
        }
        // habilidades de otros mods (activas, pasivas, de set, efectos únicos) a su cuadro; el resto queda como filas
        Abilities.Result r = Abilities.parse(rest, I18n::get);
        for (Abilities.Line l : r.rows())
            this.row(lineGroup(l.text()), new PanelArt.Row(null, 0, l.text(), l.color(), null, false, false), ItemStack.EMPTY);
        this.spec.abilities.addAll(r.abilities());
        this.spec.abilities.addAll(spells);
        return r.lore();
    }

    /** Clave de idioma de la línea, si es traducible (sirve para juntar las líneas de una misma habilidad). */
    private static String langKey(FormattedText t) {
        if (!(t instanceof Component c)) return null;
        if (c.getContents() instanceof TranslatableContents tc) return tc.getKey();
        for (Component sib : c.getSiblings()) {
            String k = langKey(sib);
            if (k != null) return k;
        }
        return null;
    }

    private void addBig(String label, double raw, int color) {
        this.bigLabel.add(label);
        this.bigRaw.add(raw);
        this.bigColor.add(color);
    }

    /** Pasa los números grandes al dibujo; en la comparación, con la diferencia contra el otro ítem. */
    private void fillBig() {
        this.spec.big.clear();
        String block = I18n.get("codextooltips.block");
        for (int i = 0; i < this.bigLabel.size(); i++) {
            String label = this.bigLabel.get(i);
            double raw = this.bigRaw.get(i);
            String diff = null;
            int diffColor = 0;
            Double other = this.compareTo != null ? this.compareTo.bigValue(label) : null;
            if (other != null && !Double.isInfinite(raw) && !Double.isInfinite(other)) {
                double d = raw - other;
                if (Math.abs(d) >= 0.05) {
                    diff = (d > 0 ? "+" : "") + fmt(d);
                    diffColor = d > 0 ? 0x6BE36B : 0xFF6B6B;
                }
            }
            this.spec.big.add(new PanelArt.Big(label, label.equals(block) ? "100%" : fmt(raw), this.bigColor.get(i), diff, diffColor));
        }
    }

    // Orden de las filas (pedido de Illya): lo que da al tenerla equipada (daño, poder, resistencia, defensa,
    // vida), las demás stats, lo que suman las gemas, encantamientos, otras líneas del arma, el alcance y
    // si es de dos manos o larga. Después van las habilidades y al final la historia.
    static final int G_CORE = 0, G_OTHER_STATS = 1, G_GEMS = 2, G_ENCHANT = 3, G_LINES = 4, G_RANGE = 5, G_HANDS = 6;
    private final List<List<Object[]>> groups = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
        new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));

    private static final String[] CORE = { "damage", "power", "resist", "armor", "toughness", "protection", "health", "crit", "pierce", "penetration",
        "absorption", "shield", "lifesteal", "life_steal" };

    private static boolean core(String id) {
        String p = id.toLowerCase();
        for (String c : CORE)
            if (p.contains(c)) return true;
        return false;
    }

    private static final Pattern RANGE = Pattern.compile("(?i)rango de ataque|alcance|attack range|reach");
    private static final Pattern HANDS = Pattern.compile("(?i)dos manos|una mano|two[- ]?hand|one[- ]?hand|arma larga|long weapon|ambas manos|off[- ]?hand");

    private static int lineGroup(String text) {
        if (HANDS.matcher(text).find()) return G_HANDS;
        if (RANGE.matcher(text).find()) return G_RANGE;
        return G_LINES;
    }

    private void row(int group, PanelArt.Row r, ItemStack gem) {
        this.groups.get(group).add(new Object[] { r, gem });
    }

    private void flushRows() {
        // el tipo de arma (alcance, dos manos, larga) va en su propia caja, antes de las habilidades
        List<String> type = new ArrayList<>();
        for (int gi : new int[] { G_RANGE, G_HANDS }) {
            for (Object[] o : this.groups.get(gi))
                type.add(((PanelArt.Row) o[0]).text());
            this.groups.get(gi).clear();
        }
        if (!type.isEmpty()) this.spec.abilities.add(0, new PanelArt.Ability(I18n.get("codextooltips.weapon_type"), null, String.join(" · ", type), 0xC9C9C9, "", ""));
        for (List<Object[]> g : this.groups) {
            for (Object[] o : g) {
                this.spec.rows.add((PanelArt.Row) o[0]);
                this.rowGems.add((ItemStack) o[1]);
            }
            g.clear();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Datos

    /** Los atributos de la primera ranura donde el ítem da alguno (el escudo los repite en las dos manos). */
    private Multimap<Attribute, AttributeModifier> modifiers(EquipmentSlot[] slots) {
        Multimap<Attribute, AttributeModifier> first = null;
        for (EquipmentSlot sl : slots) {
            Multimap<Attribute, AttributeModifier> m = this.stack.getAttributeModifiers(sl);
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
        t.visit((style, str) -> {
            if (!str.isBlank()) {
                any[0] = true;
                if (!style.isItalic()) all[0] = false;
            }
            return Optional.empty();
        }, Style.EMPTY);
        return any[0] && all[0];
    }

    /** El primer color que trae el texto, para dibujar la línea de otro mod en su color. */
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
        // códigos § antiguos dentro del texto
        String raw = t.getString();
        int i = raw.indexOf('§');
        if (i >= 0 && i + 1 < raw.length()) {
            ChatFormatting f = ChatFormatting.getByCode(raw.charAt(i + 1));
            if (f != null && f.getColor() != null) return f.getColor();
        }
        return fallback;
    }

    private static String fmt(double d) {
        if (Double.isInfinite(d) || Math.abs(d) > 1e12) return "∞";
        return Math.abs(d - Math.rint(d)) < 0.05 ? String.valueOf((long) Math.rint(d)) : String.format("%.1f", d);
    }

    int overflow() {
        return Math.max(0, this.fullHeight - this.visibleHeight);
    }

    int widthPx() {
        return this.width;
    }

    Double bigValue(String label) {
        int i = this.bigLabel.indexOf(label);
        return i < 0 ? null : this.bigRaw.get(i);
    }

    // ---------------------------------------------------------------------------------------------
    // Dibujo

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

    /** Las posiciones de las gemas de cada contenido ya dibujado. */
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
        // la comparación se arma después de crear los dos paneles: se agregan las diferencias aquí
        if (this.compareTo != null && !this.compared) {
            this.compared = true;
            this.fillBig();
            this.key = this.spec.key();
        }
        int max = this.pinned ? this.overflow() : CodexTooltip.maxScroll;
        int offGui = max > 0 ? (this.pinned ? Mth.clamp(this.localScroll, 0, max) : CodexTooltip.scroll) : 0;
        float scrollCss = Math.min(offGui / this.k, Math.max(0, this.cssFull - this.cssVisible));
        float S = this.S;
        PanelArt.Spec s = this.spec;
        float visible = this.cssVisible;

        ArtTex.Tex frame = ArtTex.get("frame\u0002" + this.key + "\u0002" + S + "\u0002" + visible, () -> PanelArt.frameImage(s, S, visible));
        String bodyKey = this.key + "\u0002" + S;
        ArtTex.Tex body = ArtTex.get("body\u0002" + bodyKey, () -> {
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
        // 1) sombra, marco, fondo y esquinas
        ArtTex.blit(gfx, frame, -m, -m, 0, 0, frame.w(), frame.h());
        int innerW = Math.round((s.width - 2 * PanelArt.BORDER) * S), innerH = Math.round((visible - 2 * PanelArt.BORDER) * S);
        // 2) brillo que barre el panel, detrás del texto como en la lámina
        if (CodexConfig.ANIMATIONS.get() && this.tier >= 4) this.sheen(gfx, b, b, innerW, innerH);
        // 3) contenido, desplazado
        int sy = Math.min(Math.round(scrollCss * S), Math.max(0, body.h() - 1));
        ArtTex.blit(gfx, body, b, b, 0, sy, Math.min(innerW, body.w()), Math.min(innerH, body.h() - sy));
        // 4) durabilidad, barra de desplazamiento y gemas encima
        this.overlays(gfx, S, visible, scrollCss);
        gfx.enableScissor(x0 + 1, y0 + 1, x0 + this.width - 1, y0 + this.visibleHeight - 1);
        for (PanelArt.Spot sp : spots) {
            if (sp.kind() == PanelArt.IMAGE) continue;
            if (sp.kind() == PanelArt.ICON) {
                float iy = sp.y() + PanelArt.BORDER - scrollCss;
                if (iy + sp.size() < 0 || iy > visible) continue;
                ArtIcons.draw(gfx, sp.icon(), Math.round((sp.x() + PanelArt.BORDER) * S), Math.round(iy * S), Math.round(sp.size() * S), sp.dim());
                continue;
            }
            ItemStack it = sp.kind() == PanelArt.ROW_GEM ? this.rowGems.get(sp.index()) : this.gemItems.get(sp.index());
            if (it.isEmpty()) continue;
            float y = sp.y() + PanelArt.BORDER - scrollCss;
            if (y + sp.size() < 0 || y > visible) continue;
            gfx.pose().pushPose();
            gfx.pose().translate((sp.x() + PanelArt.BORDER) * S, y * S, 0);
            float sc = sp.size() * S / 16F;
            gfx.pose().scale(sc, sc, 1);
            gfx.renderFakeItem(it, 0, 0);
            gfx.pose().popPose();
        }
        gfx.disableScissor();
        gfx.pose().popPose();
    }

    /** linear-gradient(90deg, transparente, blanco 12%, transparente) de 40% de ancho que cruza cada 3.4 s. */
    private void sheen(GuiGraphics gfx, int x, int y, int w, int h) {
        float t = (Util.getMillis() % 3400L) / 3400F;
        float p = Math.min(1, t / 0.6F);
        int bw = Math.round(w * 0.4F);
        int bx = x + Math.round(-bw + (w + bw) * p);
        int strips = 20;
        for (int i = 0; i < strips; i++) {
            int sx0 = bx + bw * i / strips, sx1 = bx + bw * (i + 1) / strips;
            int cx0 = Math.max(sx0, x), cx1 = Math.min(sx1, x + w);
            if (cx1 <= cx0) continue;
            float f = 1 - Math.abs((i + 0.5F) / strips * 2 - 1);
            int a = Math.round(0x1F * f);
            gfx.fill(cx0, y, cx1, y + h, (a << 24) | 0xFFFFFF);
        }
        gfx.flush();
    }

    /** Durabilidad, barra de desplazamiento y oscurecido de abajo, en píxeles de pantalla. */
    private void overlays(GuiGraphics gfx, float S, float h, float scroll) {
        PanelArt.Spec s = this.spec;
        if (PanelArt.hasDurability(s)) {
            int x = Math.round((s.width - PanelArt.BORDER - 5) * S), top = Math.round((PanelArt.BORDER + 8) * S), bot = Math.round((h - PanelArt.BORDER - 8) * S);
            int lw = Math.max(1, Math.round(2 * S));
            gfx.fill(x, top, x + lw, bot, 0xC8151515);
            if (s.durability < 0) gfx.fill(x, top, x + lw, bot, 0xFF6FE7FF);
            else {
                float f = Mth.clamp(s.durability, 0, 1);
                int col = f > 0.5F ? Art.mix(0xE0C040, 0x55DD55, (f - 0.5F) * 2) : Art.mix(0xE05050, 0xE0C040, f * 2);
                gfx.fill(x, bot - Math.round((bot - top) * f), x + lw, bot, 0xFF000000 | col);
            }
        }
        float max = this.cssFull - h;
        if (max > 0.5F) {
            float x = s.width - PanelArt.BORDER - 10, top = PanelArt.BORDER + 8, track = h - 2 * PanelArt.BORDER - 16;
            float bar = Math.max(12, track * h / (h + max));
            float by = top + (track - bar) * (scroll / max);
            gfx.fill(Math.round((x + 1) * S), Math.round(top * S), Math.round((x + 2) * S), Math.round((top + track) * S), 0x33FFFFFF);
            gfx.fill(Math.round(x * S), Math.round(by * S), Math.round((x + 3) * S), Math.round((by + bar) * S), 0xCC000000 | Art.lighten(s.line, 0.3F));
            if (scroll < max - 0.5F) {
                int b = Math.round(PanelArt.BORDER * S);
                gfx.fillGradient(b, Math.round((h - PanelArt.BORDER - 34) * S), Math.round((s.width - PanelArt.BORDER) * S), Math.round((h - PanelArt.BORDER) * S), 0x00000000, 0xE0000000);
            }
        }
        gfx.flush();
    }
}
