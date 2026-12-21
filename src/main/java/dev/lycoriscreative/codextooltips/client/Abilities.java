package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Saca de las líneas sueltas de otros mods las habilidades (activas, pasivas, de set, efectos únicos) para dibujarlas
 * en su propio cuadro. Lee el texto que se ve (inglés o español) y, cuando la línea es traducible, su clave de idioma:
 * las líneas seguidas con la misma raíz de clave ("item.mod.espada.tooltip1", "...tooltip2") van al mismo cuadro.
 * Java puro, sin Minecraft, para poder probarlo fuera del juego.
 */
final class Abilities {

    private Abilities() {}

    /** Una línea de tooltip: texto sin códigos de formato, su color y su clave de idioma (o null). */
    record Line(String text, int color, String key) {}

    record Result(List<Line> rows, List<PanelArt.Ability> abilities, List<String> lore) {}

    static final int ACTIVE = 0xFFB347, PASSIVE = 0x7FD6FF, SET = 0x7CFF9E, ABILITY = 0xFFD75E;

    private static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String SET_W = "set bonus|armor set|full set|set ability|bonificaci[oó]n (de|del) (conjunto|set)|bono (de|del) (set|conjunto)|"
        + "habilidad (de|del) (set|conjunto|armadura)|efecto (de|del) (set|conjunto)|conjunto completo";
    private static final String PASSIVE_W = "passive|pasiv[ao]s?|while (worn|held|equipped|wearing|holding)|when (worn|equipped|held)|"
        + "mientras (lo |la )?(llevas|lleves|tengas|sostienes|sostengas|est[eé]s|est[aá] equipad)|al (llevarl|equipar)|equipad[ao] como";
    private static final String ACTIVE_W = "active|activ[ao]s?|(shift[- ]?)?(right|left)[- ]?click|clic?k? (derecho|izquierdo)|press |presiona|pulsa |"
        + "mant[eé]n |hold \\S+ to|on use|al usar";
    private static final String ABILITY_W = "unique effect|efecto [uú]nico|runic power|poder r[uú]nico|abilit(y|ies)|habilidad(es)?|special|especial|skill";

    private static final Pattern SET_P = Pattern.compile(SET_W, F), PASSIVE_P = Pattern.compile(PASSIVE_W, F),
        ACTIVE_P = Pattern.compile(ACTIVE_W, F), ABILITY_P = Pattern.compile(ABILITY_W, F);
    /** "Efecto único: Asalto arcano", "Habilidad activa:", "On Right Click:" */
    private static final Pattern HEADER = Pattern.compile("^([^:]{2,40}):\\s*(.*)$");
    /** Frase que por sí sola describe una acción o un efecto del arma. */
    private static final Pattern TRIGGER = Pattern.compile("^(?:[-•·]\\s*)?(?:"
        + "(?:shift[- ]?)?(?:right|left)[- ]?click|(?:haz |si haces |si presionas )?(?:shift\\s*\\+?\\s*)?clic?k? (?:derecho|izquierdo)"
        + "|(?:si )?presiona |press |pulsa |hold \\S+ |mant[eé]n "
        + "|when (?:worn|held|equipped|hit|you hit)|while (?:worn|held|equipped|wearing|holding)|on hit\\b|mientras |al (?:golpear|recibir|equipar|llevar)"
        + "|haz clic|con la mano vac[ií]a|with (?:an )?empty hand"
        + "|(?:your )?attacks |(?:los |tus )?ataques |each hit|cada golpe)", F);
    private static final Pattern FOOT = Pattern.compile("^(?:[-•·]\\s*)?(?:\\d[\\d.,]*\\s*(?:s|sec|seconds?|segundos?)\\s+)?(?:de\\s+)?"
        + "(?:[cс][oо]oldown|enfriamiento|recarga|tiempo de recarga|tiempo de espera|espera|mana cost|costo de man[aá]|coste de man[aá]|cuesta|costs|⌛|✦)", F);
    private static final Pattern QUOTE = Pattern.compile("^[\"“«].*[\"”»]$");
    private static final Pattern STAT = Pattern.compile("^[+\\-]?\\d");
    private static final Pattern KEY_PRESS = Pattern.compile("(?i:press|presiona|pulsa|hold|mant[eé]n)\\s+(?i:la tecla\\s+)?\\[?([A-Z0-9]{1,3}|SHIFT|ALT|CTRL|SPACE|ESPACIO|TAB|MOUSE\\d|BOTÓN\\d)\\]?[\\s,.]");
    private static final Pattern RIGHT = Pattern.compile("(right[- ]?click|clic?k? derecho)", F), LEFT = Pattern.compile("(left[- ]?click|clic?k? izquierdo)", F);
    private static final Pattern SHIFT = Pattern.compile("(shift|agachad|sneak)", F);
    /** Claves de curios ("Cuando se lleva como anillo:") encabezan atributos, no habilidades. */
    private static final Pattern NOT_ABILITY_KEY = Pattern.compile("^curios\\.modifiers\\.|^item\\.modifiers\\.|^attribute\\.");
    /** Familias de claves que siempre son habilidades aunque no traigan encabezado. */
    private static final Pattern ABILITY_KEY = Pattern.compile("^item\\.simplyswords\\..+\\.tooltip\\d+$|^item\\.cataclysm\\..+\\.desc\\d*$"
        + "|^tooltip\\.soulsweapons\\.|^item\\.mowziesmobs\\..+\\.text\\.\\d+$|^tooltip\\.enigmaticlegacy\\.");
    /** Línea corta tipo título ("Golpe de sol", "Gaze of Heat") que puede nombrar la habilidad de abajo. */
    private static final Pattern TITLE = Pattern.compile("^[\\p{L}'’][\\p{L}'’ ]{2,28}$");
    private static final Pattern KEY_STEM = Pattern.compile("[._-]?\\d+$");

    static String stem(String key) {
        return key == null ? null : KEY_STEM.matcher(key).replaceAll("");
    }

    /** tr: traducción de las claves codextooltips.ability.* (en el juego, I18n.get). */
    static Result parse(List<Line> in, Function<String, String> tr) {
        List<Line> rows = new ArrayList<>();
        ROWS.set(rows);
        List<PanelArt.Ability> out = new ArrayList<>();
        List<String> lore = new ArrayList<>();
        Block cur = null;
        boolean lastWasAbility = false;
        for (Line l : in) {
            if (cur != null) lastWasAbility = true;
            String t = l.text().trim();
            if (t.isEmpty()) {
                cur = flush(cur, out, tr);
                continue;
            }
            boolean keyOk = l.key() == null || !NOT_ABILITY_KEY.matcher(l.key()).find();
            String st = stem(l.key());
            boolean sameFamily = cur != null && st != null && st.equals(cur.stem);
            if (keyOk && QUOTE.matcher(t).matches() && t.length() > 12) {
                lore.add(t);
                continue;
            }
            Matcher h = HEADER.matcher(t);
            int hk = keyOk && h.matches() ? kind(h.group(1)) : -1;
            if (hk >= 0) {
                cur = flush(cur, out, tr);
                cur = new Block(st, hk, h.group(2).trim(), key(t, tr));
                continue;
            }
            boolean trigger = keyOk && TRIGGER.matcher(t).find();
            boolean abilityKey = l.key() != null && ABILITY_KEY.matcher(l.key()).find();
            if (cur != null && (sameFamily || continues(cur, l, t))) {
                // otra acción con su propio título dentro del mismo bloque: cuadro aparte
                if (trigger && !cur.lines.isEmpty() && cur.titleNext != null) {
                    String name = cur.titleNext;
                    cur.dropTitle();
                    cur = flush(cur, out, tr);
                    cur = new Block(st, triggerKind(t), name, key(t, tr));
                    cur.add(t, l.color());
                    continue;
                }
                if (trigger && !cur.lines.isEmpty() && cur.name.isEmpty() && cur.kind != K_ABILITY && triggerKind(t) != cur.kind) {
                    cur = flush(cur, out, tr);
                    cur = new Block(st, triggerKind(t), "", key(t, tr));
                    cur.add(t, l.color());
                    continue;
                }
                if (FOOT.matcher(t).find() || !TITLE.matcher(t).matches() || cur.lines.isEmpty()) cur.titleNext = null;
                else cur.titleNext = t;
                cur.add(t, l.color());
                if (cur.key == null) cur.key = key(t, tr);
                if (cur.kind == K_ABILITY && trigger && (cur.name.isEmpty() || cur.weak)) cur.kind = triggerKind(t);
                if (trigger) cur.weak = false;
                continue;
            }
            // tiempo de espera justo debajo de un cuadro: va a su pie
            if (cur == null && lastWasAbility && !out.isEmpty() && FOOT.matcher(t).find() && t.length() < 60) {
                PanelArt.Ability a = out.remove(out.size() - 1);
                out.add(new PanelArt.Ability(a.kind(), a.key(), a.name(), a.color(), a.desc(), a.foot().isEmpty() ? t : a.foot() + " · " + t));
                continue;
            }
            cur = flush(cur, out, tr);
            if (trigger || abilityKey) {
                // un título justo arriba ("Golpe de sol") nombra la habilidad
                String name = "";
                if (!rows.isEmpty()) {
                    Line prev = rows.get(rows.size() - 1);
                    boolean near = prev.key() == null ? l.key() == null : st != null && st.equals(stem(prev.key()));
                    if (near && TITLE.matcher(prev.text().trim()).matches()) {
                        name = prev.text().trim();
                        rows.remove(rows.size() - 1);
                    }
                }
                if (!trigger && name.isEmpty() && TITLE.matcher(t).matches()) {
                    cur = new Block(st, K_ABILITY, t, null);
                    cur.weak = true;
                    continue;
                }
                cur = new Block(st, trigger ? triggerKind(t) : K_ABILITY, name, key(t, tr));
                cur.weak = !trigger;
                cur.add(t, l.color());
                continue;
            }
            lastWasAbility = false;
            rows.add(l);
        }
        flush(cur, out, tr);
        return new Result(rows, out, lore);
    }

    private static boolean continues(Block b, Line l, String t) {
        if (!b.lines.isEmpty() && Character.isLowerCase(t.codePointAt(0))) return true; // la frase sigue en otra línea
        if (FOOT.matcher(t).find() && t.length() < 60) return true;
        if (b.stem != null && l.key() != null) return false; // claves de otra familia: otro bloque
        if (TRIGGER.matcher(t).find() && b.lines.isEmpty()) return true;
        if (t.startsWith("-") || t.startsWith("•") || t.startsWith("·")) return true;
        if (STAT.matcher(t).find()) return false;
        // sin claves: sigue mientras el color sea el de la línea anterior del cuadro (o es la primera tras el encabezado)
        return b.lines.isEmpty() ? l.key() == null : b.lastColor == l.color();
    }

    private static final ThreadLocal<List<Line>> ROWS = new ThreadLocal<>();

    private static final int K_ACTIVE = 0, K_PASSIVE = 1, K_SET = 2, K_ABILITY = 3;

    private static int kind(String head) {
        if (SET_P.matcher(head).find()) return K_SET;
        if (PASSIVE_P.matcher(head).find()) return K_PASSIVE;
        if (ACTIVE_P.matcher(head).find()) return K_ACTIVE;
        if (ABILITY_P.matcher(head).find()) return K_ABILITY;
        return -1;
    }

    private static int triggerKind(String t) {
        if (ACTIVE_P.matcher(t).find() && !PASSIVE_P.matcher(t).find()) return K_ACTIVE;
        return K_PASSIVE;
    }

    private static String key(String t, Function<String, String> tr) {
        boolean shift = SHIFT.matcher(t).find();
        String k = null;
        if (RIGHT.matcher(t).find()) k = tr.apply("codextooltips.ability.right_click");
        else if (LEFT.matcher(t).find()) k = tr.apply("codextooltips.ability.left_click");
        else {
            Matcher m = KEY_PRESS.matcher(t + " ");
            if (m.find()) {
                String g = m.group(1).replaceAll("[\\[\\](),.:]", "");
                if (!g.isEmpty() && !g.equalsIgnoreCase("to") && !g.equalsIgnoreCase("para")) k = g.toUpperCase(Locale.ROOT);
            }
        }
        if (k != null && shift && !k.startsWith("SHIFT")) k = "SHIFT+" + k;
        return k;
    }

    private static Block flush(Block b, List<PanelArt.Ability> out, Function<String, String> tr) {
        if (b == null) return null;
        if (b.weak && b.kind == K_ABILITY && b.key == null && b.foot.isEmpty() && (b.name.isEmpty() ? b.desc.size() <= 1 : b.desc.isEmpty())) {
            if (ROWS.get() != null) {
                if (!b.name.isEmpty()) ROWS.get().add(new Line(b.name, b.lastColor, null));
                for (String d : b.desc) ROWS.get().add(new Line(d, b.lastColor, null));
            }
            return null;
        }
        if (b.desc.isEmpty() && b.foot.isEmpty() && b.name.isEmpty()) return null; // encabezado solo, sin nada debajo
        if (b.kind == K_ABILITY && b.key != null) b.kind = K_ACTIVE; // tiene tecla: se activa
        String kind = switch (b.kind) {
            case K_ACTIVE -> tr.apply("codextooltips.ability.active");
            case K_PASSIVE -> tr.apply("codextooltips.ability.passive");
            case K_SET -> tr.apply("codextooltips.ability.set");
            default -> tr.apply("codextooltips.ability.ability");
        };
        int color = switch (b.kind) {
            case K_ACTIVE -> ACTIVE;
            case K_PASSIVE -> PASSIVE;
            case K_SET -> SET;
            default -> ABILITY;
        };
        String name = b.name;
        // las líneas se unen; si la anterior no cerró la frase y la nueva empieza con mayúscula, se pone punto
        StringBuilder sb = new StringBuilder();
        for (String d : b.desc) {
            if (sb.length() > 0) {
                char last = sb.charAt(sb.length() - 1);
                if (".!?:;,)".indexOf(last) < 0 && Character.isUpperCase(d.codePointAt(0))) sb.append('.');
                sb.append(' ');
            }
            sb.append(d);
        }
        String desc = sb.toString();
        // sin nombre y una sola frase corta: la frase pasa a ser el nombre
        if (name.isEmpty() && b.desc.size() == 1 && desc.length() <= 28) {
            name = desc;
            desc = "";
        }
        out.add(new PanelArt.Ability(kind, b.key, name, color, desc, String.join(" · ", b.foot)));
        return null;
    }

    private static final class Block {
        final String stem;
        int kind;
        final String name;
        String key;
        final List<String> lines = new ArrayList<>(), desc = new ArrayList<>(), foot = new ArrayList<>();
        int lastColor;
        String titleNext;
        /** Empezó solo por la clave, sin encabezado ni acción: si queda en una frase suelta, vuelve a ser una fila. */
        boolean weak;

        /** Quita el título que se coló como última línea de la descripción. */
        void dropTitle() {
            if (!this.desc.isEmpty() && this.desc.get(this.desc.size() - 1).equals(this.titleNext)) this.desc.remove(this.desc.size() - 1);
            this.titleNext = null;
        }

        Block(String stem, int kind, String name, String key) {
            this.stem = stem;
            this.kind = kind;
            this.name = name;
            this.key = key;
        }

        void add(String t, int color) {
            this.lines.add(t);
            this.lastColor = color;
            String s = t.replaceFirst("^[-•·]\\s*", "");
            if (FOOT.matcher(s).find() && s.length() < 60) this.foot.add(s);
            else this.desc.add(s);
        }
    }
}
