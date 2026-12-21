package dev.lycoriscreative.codextooltips.client;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Lo básico para dibujar el panel con Java2D, igual que la lámina: las fuentes TTF (Silkscreen y Cinzel Black),
 * los íconos SVG de 12×12, texto con espaciado, cursiva y resplandor, y desenfoque para sombras.
 * Todo se mide en píxeles de CSS de la lámina; el Graphics2D ya viene escalado a píxeles de pantalla.
 * No usa clases de Minecraft, así que se puede probar fuera del juego.
 */
final class Art {

    private Art() {}

    static Font silkBase, cinzelBase;
    static final Map<String, Path2D> ICONS = new HashMap<>();
    static final Map<String, Boolean> EVENODD = new HashMap<>();
    /** Íconos de imagen (PNG en tira vertical de cuadros cuadrados): ruta dentro de assets/codextooltips y primer cuadro. */
    static final Map<String, String> IMAGE_PATH = new HashMap<>();
    static final Map<String, BufferedImage> IMAGE_FIRST = new HashMap<>();
    static final Map<String, Integer> IMAGE_FRAMES = new HashMap<>();
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    /** open: abre un archivo de la carpeta assets/codextooltips por su ruta (font/silkscreen.ttf). */
    static void init(Function<String, InputStream> open, Map<String, String> icons) {
        try (InputStream a = open.apply("font/silkscreen.ttf"); InputStream b = open.apply("font/cinzel_black.ttf")) {
            silkBase = Font.createFont(Font.TRUETYPE_FONT, a);
            cinzelBase = Font.createFont(Font.TRUETYPE_FONT, b);
        }
        catch (Exception e) {
            throw new RuntimeException("Codex Tooltips: no se pudieron leer las fuentes", e);
        }
        ICONS.clear();
        EVENODD.clear();
        IMAGE_PATH.clear();
        IMAGE_FIRST.clear();
        IMAGE_FRAMES.clear();
        icons.forEach((k, v) -> {
            try {
                if (v.startsWith("png:")) {
                    // ícono a color estilo gemas: tira de cuadros de 32×32 que Minecraft anima
                    String path = v.substring(4);
                    try (InputStream in = open.apply(path)) {
                        BufferedImage strip = javax.imageio.ImageIO.read(in);
                        int sz = strip.getWidth();
                        IMAGE_FIRST.put(k, strip.getSubimage(0, 0, sz, Math.min(sz, strip.getHeight())));
                        IMAGE_PATH.put(k, path);
                        IMAGE_FRAMES.put(k, Math.max(1, strip.getHeight() / sz));
                    }
                    return;
                }
                if (v.startsWith("svg:")) {
                    // un archivo SVG (de un resource pack o del mod), escalado al cuadro de 12×12
                    try (InputStream in = open.apply(v.substring(4))) {
                        ICONS.put(k, svgFile(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
                    }
                    return;
                }
                boolean eo = v.startsWith("evenodd:");
                Path2D p = SvgPath.parse(eo ? v.substring(8) : v);
                p.setWindingRule(eo ? Path2D.WIND_EVEN_ODD : Path2D.WIND_NON_ZERO);
                ICONS.put(k, p);
            }
            catch (Exception e) {
                // un ícono roto no debe tumbar los demás: queda el punto
            }
        });
    }

    private static final java.util.regex.Pattern VIEWBOX = java.util.regex.Pattern.compile("viewBox\\s*=\\s*\"([^\"]+)\"");
    private static final java.util.regex.Pattern PATH = java.util.regex.Pattern.compile("<path\\b([^>]*)>");
    private static final java.util.regex.Pattern ATTR_D = java.util.regex.Pattern.compile("\\sd\\s*=\\s*\"([^\"]+)\"");

    /**
     * Las formas de un archivo SVG: todos sus path (relleno de un color, como los de game-icons.net o Lucide
     * rellenos), escalados para que su viewBox entre en 12×12. Los colores del archivo no se usan: el ícono toma
     * el color de la stat.
     */
    static Path2D svgFile(String svg) {
        float vx = 0, vy = 0, vw = 12, vh = 12;
        java.util.regex.Matcher vb = VIEWBOX.matcher(svg);
        if (vb.find()) {
            String[] n = vb.group(1).trim().split("[\\s,]+");
            vx = Float.parseFloat(n[0]);
            vy = Float.parseFloat(n[1]);
            vw = Float.parseFloat(n[2]);
            vh = Float.parseFloat(n[3]);
        }
        Path2D.Double all = new Path2D.Double();
        java.util.regex.Matcher m = PATH.matcher(svg);
        boolean evenOdd = false;
        while (m.find()) {
            String attrs = m.group(1);
            if (attrs.contains("fill=\"none\"")) continue;
            java.util.regex.Matcher d = ATTR_D.matcher(attrs);
            if (!d.find()) continue;
            if (attrs.contains("evenodd")) evenOdd = true;
            all.append(SvgPath.parse(d.group(1)), false);
        }
        all.setWindingRule(evenOdd ? Path2D.WIND_EVEN_ODD : Path2D.WIND_NON_ZERO);
        float sc = 12F / Math.max(vw, vh);
        AffineTransform t = new AffineTransform();
        t.scale(sc, sc);
        t.translate(-vx + (Math.max(vw, vh) - vw) / 2, -vy + (Math.max(vw, vh) - vh) / 2);
        all.transform(t);
        return all;
    }

    static boolean ready() {
        return silkBase != null;
    }

    private static final Map<Float, Font> SILK = new HashMap<>(), CINZEL = new HashMap<>();

    static Font silk(float px) {
        return SILK.computeIfAbsent(px, silkBase::deriveFont);
    }

    static Font cinzel(float px) {
        return CINZEL.computeIfAbsent(px, cinzelBase::deriveFont);
    }

    /** Ancho en px de CSS, con letter-spacing en px (CSS lo suma después de cada letra). */
    /** La fuente que dibuja cada parte: la pedida, o una del sistema para las letras que no tiene (∞, emojis, CJK). */
    static Font fontFor(Font f, int cp) {
        if (f.canDisplay(cp)) return f;
        return FALLBACK.computeIfAbsent(f.getSize2D(), px -> new Font(Font.DIALOG, Font.PLAIN, 1).deriveFont(px));
    }

    private static final Map<Float, Font> FALLBACK = new HashMap<>();

    private static boolean simple(String s, Font f) {
        return f.canDisplayUpTo(s) == -1;
    }

    static float width(String s, Font f, float ls) {
        if (s.isEmpty()) return 0;
        if (ls == 0 && simple(s, f)) return (float) f.getStringBounds(s, FRC).getWidth();
        if (ls == 0) {
            float w = 0;
            for (int i = 0; i < s.length();) {
                int cp = s.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                w += (float) fontFor(f, cp).getStringBounds(ch, FRC).getWidth();
                i += Character.charCount(cp);
            }
            return w;
        }
        float w = 0;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i);
            w += (float) fontFor(f, cp).getStringBounds(new String(Character.toChars(cp)), FRC).getWidth() + ls;
            i += Character.charCount(cp);
        }
        return w - ls;
    }

    static float width(String s, Font f) {
        return width(s, f, 0);
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int lighten(int c, float t) {
        return mix(c, 0xFFFFFF, t);
    }

    static Color color(int rgb) {
        return new Color(rgb & 0xFFFFFF);
    }

    static Color argb(int argb) {
        return new Color(argb, true);
    }

    static Color alpha(int rgb, int a) {
        return new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a);
    }

    /** Línea base de un texto en una caja de alto lh que empieza en y (centrado como CSS). */
    static float baseline(Font f, float y, float lh) {
        LineMetrics m = f.getLineMetrics("Hg", FRC);
        return y + (lh - (m.getAscent() + m.getDescent())) / 2 + m.getAscent();
    }

    static void text(Graphics2D g, String s, float x, float y, float lh, Font f, Color c, float ls, boolean italic) {
        if (s == null || s.isEmpty()) return;
        float base = baseline(f, y, lh);
        g.setFont(f);
        g.setColor(c);
        AffineTransform keep = g.getTransform();
        if (italic) {
            g.translate(x, base);
            g.shear(-0.21, 0);
            g.translate(-x, -base);
        }
        if (ls == 0 && simple(s, f)) g.drawString(s, x, base);
        else {
            float cx = x;
            for (int i = 0; i < s.length();) {
                int cp = s.codePointAt(i);
                String ch = new String(Character.toChars(cp));
                Font ff = fontFor(f, cp);
                g.setFont(ff);
                g.drawString(ch, cx, base);
                cx += (float) ff.getStringBounds(ch, FRC).getWidth() + ls;
                i += Character.charCount(cp);
            }
            g.setFont(f);
        }
        g.setTransform(keep);
    }

    static void text(Graphics2D g, String s, float x, float y, float lh, Font f, Color c) {
        text(g, s, x, y, lh, f, c, 0, false);
    }

    /** Texto con resplandor (text-shadow 0 0 blur color): se desenfoca su forma en una capa aparte. */
    static void glowText(Graphics2D g, String s, float x, float y, float lh, Font f, Color c, Color glow, float blurCss) {
        double sc = g.getTransform().getScaleX();
        float w = width(s, f);
        int pad = (int) Math.ceil(blurCss * 2 * sc) + 2;
        int iw = (int) Math.ceil(w * sc) + 2 * pad, ih = (int) Math.ceil(lh * sc) + 2 * pad;
        BufferedImage layer = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
        Graphics2D lg = quality(layer.createGraphics());
        lg.translate(pad, pad);
        lg.scale(sc, sc);
        text(lg, s, 0, 0, lh, f, glow);
        lg.dispose();
        blur(layer, blurCss / 2 * sc);
        // el resplandor de CSS es más intenso que un desenfoque simple: se pinta dos veces
        AffineTransform keep = g.getTransform();
        double dx = keep.getTranslateX() + x * sc - pad, dy = keep.getTranslateY() + y * sc - pad;
        g.setTransform(new AffineTransform());
        g.drawImage(layer, (int) Math.round(dx), (int) Math.round(dy), null);
        g.drawImage(layer, (int) Math.round(dx), (int) Math.round(dy), null);
        g.setTransform(keep);
        text(g, s, x, y, lh, f, c);
    }

    static Graphics2D quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        return g;
    }

    /** Ícono de 12×12 de la lámina dibujado en un cuadro de s px de CSS. */
    static void icon(Graphics2D g, String name, Color c, float x, float y, float s) {
        Path2D p = ICONS.get(name);
        if (p == null) p = ICONS.get("dot");
        if (p == null) return;
        AffineTransform keep = g.getTransform();
        g.translate(x, y);
        g.scale(s / 12F, s / 12F);
        g.setColor(c);
        g.fill(p);
        g.setTransform(keep);
    }

    static boolean isImage(String name) {
        return name != null && IMAGE_PATH.containsKey(name);
    }

    /** Primer cuadro de un ícono de imagen (para pruebas fuera del juego); apagado si dim. */
    static void image(Graphics2D g, String name, float x, float y, float s, boolean dim) {
        BufferedImage img = IMAGE_FIRST.get(name);
        if (img == null) return;
        java.awt.Composite keep = g.getComposite();
        if (dim) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3F));
        AffineTransform keepT = g.getTransform();
        g.translate(x, y);
        g.scale(s / img.getWidth(), s / img.getHeight());
        g.drawImage(img, 0, 0, null);
        g.setTransform(keepT);
        g.setComposite(keep);
    }

    /** Partes una frase en renglones que entran en maxw (por palabras). */
    static List<String> wrap(String s, Font f, float maxw) {
        List<String> out = new ArrayList<>();
        for (String para : s.split("\n")) {
            StringBuilder cur = new StringBuilder();
            for (String w : para.split(" ")) {
                String nxt = cur.length() == 0 ? w : cur + " " + w;
                if (cur.length() > 0 && width(nxt, f) > maxw) {
                    out.add(cur.toString());
                    cur = new StringBuilder(w);
                }
                else cur = new StringBuilder(nxt);
            }
            out.add(cur.toString());
        }
        return out;
    }

    /** Desenfoque gaussiano aproximado con tres pasadas de caja, sobre una imagen ARGB (en el lugar). */
    static void blur(BufferedImage img, double sigma) {
        if (sigma < 0.5) return;
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int[] tmp = new int[px.length];
        int[] boxes = boxes(sigma, 3);
        for (int b : boxes) {
            boxPass(px, tmp, w, h, (b - 1) / 2, true);
            boxPass(tmp, px, w, h, (b - 1) / 2, false);
        }
        img.setRGB(0, 0, w, h, px, 0, w);
    }

    private static int[] boxes(double sigma, int n) {
        double wIdeal = Math.sqrt(12 * sigma * sigma / n + 1);
        int wl = (int) Math.floor(wIdeal);
        if (wl % 2 == 0) wl--;
        int wu = wl + 2;
        double mIdeal = (12 * sigma * sigma - n * wl * wl - 4 * n * wl - 3 * n) / (-4 * wl - 4);
        long m = Math.round(mIdeal);
        int[] out = new int[n];
        for (int i = 0; i < n; i++)
            out[i] = i < m ? wl : wu;
        return out;
    }

    /** Una pasada de caja horizontal o vertical sobre ARGB premultiplicando para no ensuciar los bordes. */
    private static void boxPass(int[] src, int[] dst, int w, int h, int r, boolean horiz) {
        int len = horiz ? w : h, lines = horiz ? h : w;
        float norm = 1F / (2 * r + 1);
        for (int l = 0; l < lines; l++) {
            long sa = 0, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int p = src[idx(Math.max(0, Math.min(len - 1, i)), l, w, horiz)];
                int a = p >>> 24;
                sa += a;
                sr += ((p >> 16) & 255) * a;
                sg += ((p >> 8) & 255) * a;
                sb += (p & 255) * a;
            }
            for (int i = 0; i < len; i++) {
                int a = Math.round(sa * norm);
                int out = 0;
                if (sa > 0) out = (Math.min(255, a) << 24) | ((int) (sr / sa) << 16) | ((int) (sg / sa) << 8) | (int) (sb / sa);
                dst[idx(i, l, w, horiz)] = out;
                int pOut = src[idx(Math.max(0, i - r), l, w, horiz)], pIn = src[idx(Math.min(len - 1, i + r + 1), l, w, horiz)];
                int ao = pOut >>> 24, ai = pIn >>> 24;
                sa += ai - ao;
                sr += ((pIn >> 16) & 255) * ai - ((pOut >> 16) & 255) * ao;
                sg += ((pIn >> 8) & 255) * ai - ((pOut >> 8) & 255) * ao;
                sb += (pIn & 255) * ai - (pOut & 255) * ao;
            }
        }
    }

    private static int idx(int i, int l, int w, boolean horiz) {
        return horiz ? l * w + i : i * w + l;
    }

    static void clear(Graphics2D g) {
        g.setComposite(AlphaComposite.Clear);
        g.fillRect(-100000, -100000, 200000, 200000);
        g.setComposite(AlphaComposite.SrcOver);
    }
}
