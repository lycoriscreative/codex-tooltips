package dev.lycoriscreative.codextooltips.client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * El panel de equipo dibujado con las medidas exactas de la lámina (Tooltip.dc.html), en píxeles de CSS.
 * S = píxeles de pantalla por píxel de CSS. Devuelve una imagen lista para subir como textura, con un margen
 * alrededor para la sombra y las esquinas, y dónde van los ítems (gemas) que dibuja Minecraft encima.
 */
final class PanelArt {

    private PanelArt() {}

    // Medidas de la lámina
    static final float PAD_T = 18, PAD_X = 16, PAD_B = 14, BORDER = 3, MARGIN = 24;
    static final float RIGHT_W = 64, COL_GAP = 12, GAP = 10;

    record Chip(String text, int color) {}

    record Big(String label, String value, int color, String diff, int diffColor) {}

    /** icon: nombre del ícono o null; gem: true si a la izquierda va el ítem de la gema en chico. */
    record Row(String icon, int iconColor, String text, int color, String extra, boolean gem, boolean indent, float space) {
        Row(String icon, int iconColor, String text, int color, String extra, boolean gem, boolean indent) {
            this(icon, iconColor, text, color, extra, gem, indent, 0);
        }

        /** Un hueco de alto h (px de CSS) donde Minecraft dibuja la imagen de otro mod. */
        static Row space(float h) {
            return new Row(null, 0, "", 0, null, false, false, h);
        }
    }

    record SetBox(String title, List<String> lines, List<Integer> colors) {}

    record Gem(String name, String quality, int qualityColor, int glow, boolean empty) {}

    record Ability(String kind, String key, String name, int color, String desc, String foot) {}

    /** Colores de la lámina sacados del color de la rareza (Mítica #FF5555 da los de la Coraza). */
    static void palette(Spec s, int c) {
        s.conic = new int[] { c, Art.mix(c, 0, 0.78F), Art.mix(Art.lighten(c, 0.2F), 0xFF8A3A, 0.35F), Art.mix(c, 0, 0.78F), c };
        s.shadow = 0x77000000 | c;
        s.bg0 = Art.mix(c, 0, 0.78F);
        s.bg1 = Art.mix(c, 0, 0.92F);
        s.corner = Art.lighten(c, 0.35F);
        s.line = c;
        s.bannerColor = Art.lighten(c, 0.85F);
        s.nameColor = Art.lighten(c, 0.45F);
        s.glow = c;
        s.loreLine = 0x44000000 | c;
        s.loreColor = Art.mix(Art.lighten(c, 0.4F), 0x9A9A9A, 0.45F);
    }

    static final class Spec {
        float width = 420;
        String banner;
        float bannerLs = 0.3F;
        String name = "";
        float namePx = 18;
        String sub = "";
        List<Chip> chips = new ArrayList<>();
        List<Big> big = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        SetBox set;
        boolean rightCol;
        List<Gem> gems = new ArrayList<>();
        int stars, maxStars = 5;
        List<Ability> abilities = new ArrayList<>();
        String lore;
        String modLine;
        /** -1 irrompible, NaN sin durabilidad, si no la fracción que queda. */
        float durability = Float.NaN;
        boolean compact;
        boolean nameGlow = true;
        float bigPx = 26;
        /** Aviso rojo con candado (equipo de un rango mayor); null si no va. */
        String lockTitle, lockDetail;
        String gemsLabel = "GEMAS", upgradeLabel = "MEJORA";
        // colores de la rareza
        int[] conic = { 0x888888, 0x222222, 0x888888 };
        int shadow = 0x55888888; // ARGB
        int bg0 = 0x1E1E24, bg1 = 0x0E0E12;
        int corner = 0xAAAAAA, line = 0x888888, bannerColor = 0xDDDDDD, nameColor = 0xFFFFFF, glow = 0x888888;
        int loreLine = 0x44888888, loreColor = 0xBBBBBB;
        boolean cornerStar;

        /** Clave para la caché de texturas: todo lo que cambia el dibujo. */
        String key() {
            return String.join("\u0001", String.valueOf(this.width), String.valueOf(this.banner), this.name, this.sub, this.chips.toString(),
                this.big.toString(), this.rows.toString(), String.valueOf(this.set), String.valueOf(this.rightCol), this.gems.toString(),
                this.stars + "/" + this.maxStars, this.abilities.toString(), String.valueOf(this.lore), String.valueOf(this.modLine),
                String.valueOf(this.durability), String.valueOf(this.compact) + this.nameGlow + this.bigPx, this.lockTitle + "|" + this.lockDetail, java.util.Arrays.toString(this.conic), this.shadow + "," + this.bg0 + "," + this.bg1 + ","
                    + this.corner + "," + this.line + "," + this.bannerColor + "," + this.nameColor + "," + this.glow + "," + this.loreLine + "," + this.loreColor,
                this.gemsLabel, this.upgradeLabel);
        }
    }

    /** Un ítem que dibuja Minecraft encima: caja en px de CSS relativa a la esquina del panel (sin margen). */
    static final int GEM = 0, ROW_GEM = 1, IMAGE = 2, ICON = 3;

    /** icon y dim solo para ICON: el ícono animado (PNG) que dibuja Minecraft, y si va apagado (estrella vacía). */
    record Spot(int index, int kind, float x, float y, float size, String icon, boolean dim) {
        Spot(int index, int kind, float x, float y, float size) {
            this(index, kind, x, y, size, null, false);
        }
    }

    /**
     * Un ícono de fila. Los de imagen (PNG animados, estilo de las gemas) van como lugar para que Minecraft los
     * anime; si drawImages, se dibuja el primer cuadro aquí mismo (pruebas fuera del juego).
     */
    static boolean drawImages = false;

    private static void icon(Graphics2D g, List<Spot> spots, String name, int color, boolean dim, float x, float y, float size) {
        if (Art.isImage(name)) {
            float big = size + 4;
            float bx = x - 2, by = y - 2;
            if (spots != null) spots.add(new Spot(-1, ICON, bx, by, big, name, dim));
            if (g != null && drawImages) Art.image(g, name, bx, by, big, dim);
            return;
        }
        if (g != null) Art.icon(g, name, Art.color(color), x, y, size);
    }

    static final class Result {
        BufferedImage image;
        float cssWidth, cssHeight; // tamaño del panel (sin margen)
        float fullHeight; // alto que necesitaría sin recortar
        List<Spot> spots = new ArrayList<>();
    }

    // ---------------------------------------------------------------------------------------------

    private static Font silk(float px) {
        return Art.silk(px);
    }

    /** Alto total del contenido en px de CSS (sin el borde de 3). */
    static float measure(Spec s) {
        return layout(s, null, 0, new ArrayList<>());
    }

    /** El marco (sombra, borde, fondo y esquinas) de un panel de alto h px de CSS, con MARGIN alrededor. */
    static BufferedImage frameImage(Spec s, float S, float h) {
        int iw = (int) Math.ceil((s.width + 2 * MARGIN) * S), ih = (int) Math.ceil((h + 2 * MARGIN) * S);
        BufferedImage img = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Art.quality(img.createGraphics());
        g.scale(S, S);
        g.translate(MARGIN, MARGIN);
        frame(g, s, S, h, img);
        corners(g, s, h);
        g.dispose();
        return img;
    }

    record Content(BufferedImage image, float height, List<Spot> spots) {}

    /** Todo el contenido, de alto completo y fondo transparente; empieza en la esquina interior (dentro del borde). */
    static Content contentImage(Spec s, float S) {
        float h = measure(s);
        float iw = s.width - 2 * BORDER;
        BufferedImage img = new BufferedImage(Math.max(1, (int) Math.ceil(iw * S)), Math.max(1, (int) Math.ceil(h * S)), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Art.quality(img.createGraphics());
        g.scale(S, S);
        List<Spot> spots = new ArrayList<>();
        layout(s, g, S, spots);
        g.dispose();
        return new Content(img, h, spots);
    }

    static boolean hasDurability(Spec s) {
        return s.durability == s.durability || s.durability < 0;
    }

    /** Para pruebas fuera del juego: todo junto en una imagen, como lo arma el juego. */
    static Result render(Spec s, float S, float visibleH, float scroll) {
        Result r = new Result();
        Content c = contentImage(s, S);
        float full = c.height() + 2 * BORDER;
        float h = visibleH <= 0 ? full : Math.min(full, visibleH);
        float maxScroll = Math.max(0, full - h);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        r.cssWidth = s.width;
        r.cssHeight = h;
        r.fullHeight = full;
        BufferedImage img = frameImage(s, S, h);
        Graphics2D g = Art.quality(img.createGraphics());
        int px = Math.round((MARGIN + BORDER) * S), py = Math.round((MARGIN + BORDER) * S);
        int vw = c.image().getWidth(), vh = Math.round((h - 2 * BORDER) * S), sy = Math.round(scroll * S);
        g.drawImage(c.image().getSubimage(0, Math.min(sy, c.image().getHeight() - 1), vw, Math.min(vh, c.image().getHeight() - sy)), px, py, null);
        g.scale(S, S);
        g.translate(MARGIN, MARGIN);
        if (hasDurability(s)) durability(g, s, h);
        if (maxScroll > 0) scrollbar(g, s, h, scroll, maxScroll);
        g.dispose();
        for (Spot sp : c.spots()) {
            float y = sp.y() + BORDER - scroll;
            if (y + sp.size() > BORDER && y < h - BORDER) r.spots.add(new Spot(sp.index(), sp.kind(), sp.x() + BORDER, y, sp.size(), sp.icon(), sp.dim()));
        }
        r.image = img;
        return r;
    }

    // ---- marco: sombra, borde cónico, fondo radial

    private static void frame(Graphics2D g, Spec s, float S, float h, BufferedImage img) {
        float w = s.width;
        // box-shadow: 0 0 30px
        int pad = (int) Math.ceil(MARGIN * S);
        BufferedImage sh = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D sg = sh.createGraphics();
        sg.setColor(Art.argb(s.shadow));
        sg.fillRect(pad, pad, Math.round(w * S), Math.round(h * S));
        sg.dispose();
        Art.blur(sh, 15 * S / 2F);
        AffineTransform keep = g.getTransform();
        g.setTransform(new AffineTransform());
        g.drawImage(sh, 0, 0, null);
        // borde cónico de 3 px: cada píxel toma el color según su ángulo desde el centro
        int x0 = pad, y0 = pad, pw = Math.round(w * S), ph = Math.round(h * S), b = Math.max(1, Math.round(BORDER * S));
        BufferedImage ring = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
        int[] st = s.conic;
        double cx = pw / 2.0, cy = ph / 2.0;
        for (int yy = 0; yy < ph; yy++) {
            boolean rowEdge = yy < b || yy >= ph - b;
            for (int xx = 0; xx < pw; xx++) {
                if (!rowEdge && xx >= b && xx < pw - b) {
                    xx = pw - b - 1;
                    continue;
                }
                double a = (Math.toDegrees(Math.atan2(xx - cx, -(yy - cy))) - 40 + 720) % 360 / 360.0 * (st.length - 1);
                int i = (int) a;
                double t = a - i;
                ring.setRGB(xx, yy, 0xFF000000 | Art.mix(st[i], st[Math.min(i + 1, st.length - 1)], (float) t));
            }
        }
        g.drawImage(ring, x0, y0, null);
        g.setTransform(keep);
        // fondo: radial-gradient(ellipse at 50% 0%, bg0, bg1 70%)
        float iw = w - 2 * BORDER, ihh = h - 2 * BORDER;
        float rx = (float) (iw / 2 * Math.sqrt(2)), ry = (float) (ihh * Math.sqrt(2));
        AffineTransform gt = new AffineTransform();
        gt.translate(BORDER + iw / 2, BORDER);
        gt.scale(1, ry / rx);
        RadialGradientPaint rp = new RadialGradientPaint(new Point2D.Float(0, 0), rx, new Point2D.Float(0, 0), new float[] { 0F, 0.7F },
            new Color[] { Art.color(s.bg0), Art.color(s.bg1) }, MultipleGradientPaint.CycleMethod.NO_CYCLE, MultipleGradientPaint.ColorSpaceType.SRGB, gt);
        g.setPaint(rp);
        g.fill(new Rectangle2D.Float(BORDER, BORDER, iw, ihh));
    }

    private static void corners(Graphics2D g, Spec s, float h) {
        // SVG de 22×22 en (-7,-7): L de 12 de largo y 4 de grueso, y un cuadro blanco de 4 en (6,6)
        float[][] at = { { -7, -7, 1, 1 }, { s.width + 7, -7, -1, 1 }, { -7, h + 7, 1, -1 }, { s.width + 7, h + 7, -1, -1 } };
        for (float[] a : at) {
            AffineTransform keep = g.getTransform();
            g.translate(a[0], a[1]);
            g.scale(a[2], a[3]);
            Path2D p = new Path2D.Float();
            p.moveTo(0, 0);
            p.lineTo(12, 0);
            p.lineTo(12, 4);
            p.lineTo(4, 4);
            p.lineTo(4, 12);
            p.lineTo(0, 12);
            p.closePath();
            g.setColor(Art.color(s.corner));
            g.fill(p);
            g.setColor(Color.WHITE);
            g.fill(new Rectangle2D.Float(6, 6, 4, 4));
            g.setTransform(keep);
        }
    }

    private static void durability(Graphics2D g, Spec s, float h) {
        float x = s.width - BORDER - 5, top = BORDER + 8, bot = h - BORDER - 8, lw = 2;
        g.setColor(new Color(0x15, 0x15, 0x15, 200));
        g.fill(new Rectangle2D.Float(x, top, lw, bot - top));
        if (s.durability < 0) {
            g.setColor(Art.color(0x6FE7FF));
            g.fill(new Rectangle2D.Float(x, top, lw, bot - top));
            return;
        }
        float f = Math.max(0, Math.min(1, s.durability));
        int col = f > 0.5F ? Art.mix(0xE0C040, 0x55DD55, (f - 0.5F) * 2) : Art.mix(0xE05050, 0xE0C040, f * 2);
        float ft = bot - (bot - top) * f;
        g.setColor(Art.color(col));
        g.fill(new Rectangle2D.Float(x, ft, lw, bot - ft));
    }

    private static void scrollbar(Graphics2D g, Spec s, float h, float scroll, float max) {
        float x = s.width - BORDER - 10, top = BORDER + 8, track = h - 2 * BORDER - 16;
        float bar = Math.max(12, track * h / (h + max));
        float by = top + (track - bar) * (scroll / max);
        g.setColor(new Color(255, 255, 255, 0x33));
        g.fill(new Rectangle2D.Float(x + 1, top, 1, track));
        g.setColor(Art.alpha(Art.lighten(s.line, 0.3F), 0xCC));
        g.fill(new Rectangle2D.Float(x, by, 3, bar));
        if (scroll < max) {
            g.setPaint(new java.awt.GradientPaint(0, h - BORDER - 34, new Color(0, 0, 0, 0), 0, h - BORDER, new Color(0, 0, 0, 0xE0)));
            g.fill(new Rectangle2D.Float(BORDER, h - BORDER - 34, s.width - 2 * BORDER, 34));
        }
    }

    // ---- contenido: devuelve el alto que usa. Con g == null solo mide.

    private static float layout(Spec s, Graphics2D g, float S, List<Spot> spots) {
        float inner = s.width - 2 * BORDER;
        float cw = inner - 2 * PAD_X - (hasDurability(s) ? 6 : 0);
        float cx = inner / 2;
        float y = PAD_T;
        Font f9 = silk(9), f10 = silk(10), f11 = silk(11), f20 = silk(s.bigPx);
        float bigLh = s.bigPx * 1.1F;
        // brillo que barre, detrás de todo (foto fija; Minecraft lo anima encima)
        // ---- encabezado: franja de rareza, nombre, tipo, cuadros (flex column, gap 2)
        if (s.banner != null) {
            Font fb = Art.cinzel(11);
            float ls = 11 * s.bannerLs;
            float tw = Art.width(s.banner, fb, ls);
            float bw = tw + 24;
            if (g != null) {
                g.setColor(Art.color(s.line));
                g.fill(new Rectangle2D.Float(cx - bw / 2, y, bw, 1));
                g.fill(new Rectangle2D.Float(cx - bw / 2, y + 22.6F, bw, 1));
                Art.text(g, s.banner, cx - tw / 2, y + 3, 17.6F, fb, Art.color(s.bannerColor), ls, false);
            }
            y += 23.6F + 2;
        }
        {
            Font fn = Art.cinzel(s.namePx);
            List<String> lines = Art.wrap(s.name, fn, cw);
            float lh = s.namePx * 1.6F;
            for (String l : lines) {
                float tw = Art.width(l, fn);
                if (g != null) {
                    if (s.nameGlow) Art.glowText(g, l, cx - tw / 2, y, lh, fn, Art.color(s.nameColor), Art.color(s.glow), 10);
                    else Art.text(g, l, cx - tw / 2, y, lh, fn, Art.color(s.nameColor));
                }
                y += lh;
            }
            y += 2;
        }
        if (!s.sub.isEmpty()) {
            float tw = Art.width(s.sub, f10);
            if (g != null) Art.text(g, s.sub, cx - tw / 2, y, 16, f10, Art.color(0x8F8F8F));
            y += 16 + 2;
        }
        if (!s.chips.isEmpty()) {
            y += 4;
            float tot = -6;
            for (Chip c : s.chips)
                tot += Art.width(c.text(), f10) + 16 + 6;
            float x = cx - tot / 2;
            for (Chip c : s.chips) {
                float w = Art.width(c.text(), f10) + 16;
                if (g != null) {
                    g.setColor(new Color(255, 255, 255, 0x10));
                    g.fill(new Rectangle2D.Float(x, y, w, 20));
                    g.setColor(Art.color(c.color()));
                    g.setStroke(new BasicStroke(1));
                    g.draw(new Rectangle2D.Float(x + 0.5F, y + 0.5F, w - 1, 19));
                    Art.text(g, c.text(), x + 8, y + 2, 16, f10, Art.color(c.color()));
                }
                x += w + 6;
            }
            y += 20 + 2;
        }
        y -= 2;
        if (s.compact) return compactBody(s, g, y, cx, cw, spots);
        boolean body = !s.big.isEmpty() || !s.rows.isEmpty() || s.set != null || s.rightCol || !s.abilities.isEmpty()
            || (s.lore != null && !s.lore.isEmpty()) || s.modLine != null || s.lockTitle != null;
        if (!body) return y + PAD_B;
        y += GAP;
        // divisor: degradado transparente, blanco 0x88, transparente
        if (g != null) {
            g.setPaint(new java.awt.LinearGradientPaint(PAD_X, 0, PAD_X + cw, 0, new float[] { 0, 0.5F, 1 },
                new Color[] { new Color(255, 255, 255, 0), new Color(255, 255, 255, 0x88), new Color(255, 255, 255, 0) }));
            g.fill(new Rectangle2D.Float(PAD_X, y, cw, 2));
        }
        y += 2 + GAP;

        // ---- cuerpo: columna izquierda y columna de gemas
        float lx = PAD_X;
        float lw = s.rightCol ? cw - COL_GAP - RIGHT_W : cw;
        float ly = y;
        boolean anyLeft = false;
        if (!s.big.isEmpty()) {
            float x = lx;
            for (Big b : s.big) {
                float vw = Art.width(b.value(), f20);
                if (g != null) {
                    Art.text(g, b.label(), x, ly, 14.4F, f9, Art.color(0x8A8A8A), 0.9F, false);
                    Art.text(g, b.value(), x, ly + 14.4F, bigLh, f20, Art.color(b.color()));
                    if (b.diff() != null) Art.text(g, b.diff(), x + vw + 4, ly + 14.4F + bigLh - 16, 16, f10, Art.color(b.diffColor()));
                }
                float dw = b.diff() == null ? 0 : Art.width(b.diff(), f10) + 4;
                x += Math.max(Art.width(b.label(), f9, 0.9F), vw + dw) + 14;
            }
            ly += 14.4F + bigLh;
            anyLeft = true;
        }
        if (!s.rows.isEmpty()) {
            if (anyLeft) ly += 8;
            for (int i = 0; i < s.rows.size(); i++) {
                Row r = s.rows.get(i);
                if (r.space() > 0) {
                    spots.add(new Spot(i, IMAGE, lx, ly, r.space()));
                    ly += r.space() + 3;
                    continue;
                }
                float tx = r.indent() || r.icon() != null || r.gem() ? lx + 20 : lx;
                List<String> lines = Art.wrap(r.text(), f11, lw - (tx - lx));
                for (int j = 0; j < lines.size(); j++) {
                    if (g != null) {
                        Art.text(g, lines.get(j), tx, ly, 17.6F, f11, Art.color(r.color()));
                        if (j == lines.size() - 1 && r.extra() != null) Art.text(g, r.extra(), tx + Art.width(lines.get(j), f11) + 6, ly, 17.6F, f11, Art.color(0x8A8A8A));
                    }
                    if (j == 0 && r.icon() != null) icon(g, spots, r.icon(), r.iconColor(), false, lx, ly + 1.8F, 14);
                    if (j == 0 && r.gem()) spots.add(new Spot(i, ROW_GEM, lx, ly + 1.8F, 14));
                    ly += 17.6F + 3;
                }
            }
            ly -= 3;
            anyLeft = true;
        }
        if (s.set != null) {
            if (anyLeft) ly += 8;
            float bh = 6 + 17.6F;
            List<List<String>> wrapped = new ArrayList<>();
            for (String l : s.set.lines()) {
                List<String> wl = Art.wrap(l, f10, lw - 16);
                wrapped.add(wl);
                bh += 2 + wl.size() * 16;
            }
            bh += 6;
            if (g != null) {
                g.setColor(new Color(255, 255, 255, 8));
                g.fill(new Rectangle2D.Float(lx, ly, lw, bh));
                Art.text(g, s.set.title(), lx + 8, ly + 6, 17.6F, f11, Art.color(s.nameColor));
                float yy = ly + 6 + 17.6F;
                for (int i = 0; i < wrapped.size(); i++) {
                    yy += 2;
                    for (String l : wrapped.get(i)) {
                        Art.text(g, l, lx + 8, yy, 16, f10, Art.color(s.set.colors().get(i)));
                        yy += 16;
                    }
                }
            }
            ly += bh;
        }
        float bottom = ly;
        if (s.rightCol) {
            float rx = lx + lw + COL_GAP;
            float gcx = rx + 1 + 10 + (RIGHT_W - 11) / 2;
            float gy = y;
            boolean first = true;
            if (!s.gems.isEmpty()) {
                if (g != null) Art.text(g, s.gemsLabel, gcx - Art.width(s.gemsLabel, f9, 0.9F) / 2, gy, 14.4F, f9, Art.color(0x8A8A8A), 0.9F, false);
                gy += 14.4F;
                first = false;
                for (int i = 0; i < s.gems.size(); i++) {
                    Gem gm = s.gems.get(i);
                    gy += GAP;
                    if (g != null) diamond(g, gcx - 13, gy, gm);
                    if (!gm.empty()) spots.add(new Spot(i, GEM, gcx - 11, gy + 2, 22));
                    gy += 26 + 6;
                    for (String l : Art.wrap(gm.name(), f9, RIGHT_W - 11)) {
                        if (g != null) Art.text(g, l, gcx - Art.width(l, f9) / 2, gy, 10.8F, f9, Art.color(0x9A9A9A));
                        gy += 10.8F;
                    }
                    if (gm.quality() != null) {
                        if (g != null) Art.text(g, gm.quality(), gcx - Art.width(gm.quality(), f9) / 2, gy, 10.8F, f9, Art.color(gm.qualityColor()));
                        gy += 10.8F;
                    }
                }
            }
            if (!first) gy += GAP + 4;
            if (g != null) Art.text(g, s.upgradeLabel, gcx - Art.width(s.upgradeLabel, f9, 0.9F) / 2, gy, 14.4F, f9, Art.color(0x8A8A8A), 0.9F, false);
            gy += 14.4F + GAP;
            for (int i = 0; i < s.maxStars; i++) {
                icon(g, spots, "star", i < s.stars ? 0xFFD75E : 0x3A3A3A, i >= s.stars, gcx - 8, gy, 16);
                gy += 16 + 3;
            }
            gy -= 3;
            bottom = Math.max(bottom, gy);
            if (g != null) {
                g.setColor(new Color(255, 255, 255, 0x1A));
                g.fill(new Rectangle2D.Float(rx, y, 1, bottom - y));
            }
        }
        y = bottom;

        // ---- habilidades
        for (int i = 0; i < s.abilities.size(); i++) {
            Ability a = s.abilities.get(i);
            y += i == 0 ? GAP : 6;
            List<String> desc = a.desc() == null || a.desc().isEmpty() ? List.of() : Art.wrap(a.desc(), f10, cw - 2 - 16);
            List<String> foot = a.foot() == null || a.foot().isEmpty() ? List.of() : Art.wrap(a.foot(), f10, cw - 2 - 16);
            float bh = 6 + 17.6F + (desc.isEmpty() ? 0 : 3 + desc.size() * 15) + (foot.isEmpty() ? 0 : 3 + foot.size() * 16) + 6;
            if (g != null) {
                g.setColor(new Color(255, 255, 255, 8));
                g.fill(new Rectangle2D.Float(lx, y, cw, bh));
                g.setColor(Art.color(a.color()));
                g.fill(new Rectangle2D.Float(lx, y, 2, bh));
                float ax = lx + 10, ay = y + 6;
                float kw = Art.width(a.kind(), f9, 0.9F) + 12, kh = 16.4F, ky = ay + (17.6F - kh) / 2;
                g.fill(new Rectangle2D.Float(ax, ky, kw, kh));
                Art.text(g, a.kind(), ax + 6, ky + 1, 14.4F, f9, Art.color(0x120C00), 0.9F, false);
                ax += kw + 6;
                if (a.key() != null) {
                    float tw = Art.width(a.key(), f10) + 12, th = 18, ty = ay + (17.6F - th) / 2;
                    g.setColor(Art.color(0x555555));
                    g.fill(new Rectangle2D.Float(ax, ty + 2, tw, th));
                    g.setColor(new Color(0x16, 0x10, 0x10));
                    g.fill(new Rectangle2D.Float(ax, ty, tw, th));
                    g.setColor(Art.color(0xCCCCCC));
                    g.draw(new Rectangle2D.Float(ax + 0.5F, ty + 0.5F, tw - 1, th - 1));
                    Art.text(g, a.key(), ax + 6, ty + 1, 16, f10, Color.WHITE);
                    ax += tw + 6;
                }
                Art.text(g, a.name(), ax, ay, 17.6F, f11, Art.color(a.color()));
                ay += 17.6F;
                if (!desc.isEmpty()) ay += 3;
                for (String l : desc) {
                    Art.text(g, l, lx + 10, ay, 15, f10, Art.color(0xC9C9C9));
                    ay += 15;
                }
                if (!foot.isEmpty()) ay += 3;
                for (String l : foot) {
                    Art.text(g, l, lx + 10, ay, 16, f10, Art.color(0x8A8A8A));
                    ay += 16;
                }
            }
            y += bh;
        }

        // ---- historia
        if (s.lore != null && !s.lore.isEmpty()) {
            y += GAP;
            if (g != null) {
                g.setColor(Art.argb(s.loreLine));
                g.fill(new Rectangle2D.Float(lx, y, cw, 1));
            }
            y += 1 + 8;
            for (String l : Art.wrap(s.lore, f10, cw)) {
                if (g != null) Art.text(g, l, lx, y, 16, f10, Art.color(s.loreColor), 0, true);
                y += 16;
            }
        }
        if (s.lockTitle != null) {
            y += GAP;
            List<String> det = s.lockDetail == null ? List.of() : Art.wrap(s.lockDetail, f10, cw - 20 - 22);
            List<String> tit = Art.wrap(s.lockTitle, f11, cw - 20 - 22);
            float bh = 8 + tit.size() * 17.6F + (det.isEmpty() ? 0 : 2 + det.size() * 16) + 8;
            if (g != null) {
                g.setColor(Art.color(0x3A0C0C));
                g.fill(new Rectangle2D.Float(lx, y, cw, bh));
                g.setColor(Art.color(0xFF5555));
                g.setStroke(new BasicStroke(1));
                g.draw(new Rectangle2D.Float(lx + 0.5F, y + 0.5F, cw - 1, bh - 1));
                lock(g, lx + 10, y + 8 + 2);
                float ty = y + 8;
                for (String l : tit) {
                    Art.text(g, l, lx + 10 + 22, ty, 17.6F, f11, Art.color(0xFF8A8A));
                    ty += 17.6F;
                }
                if (!det.isEmpty()) ty += 2;
                for (String l : det) {
                    Art.text(g, l, lx + 10 + 22, ty, 16, f10, Art.color(0xCC9999));
                    ty += 16;
                }
            }
            y += bh;
        }
        if (s.modLine != null) {
            y += 6;
            if (g != null) Art.text(g, s.modLine, lx, y, 14.4F, f9, Art.color(0x6F7BFF), 0, true);
            y += 14.4F;
        }
        return y + PAD_B;
    }

    /** Vista mínima (Ctrl): encabezado, números grandes y gemas en fila. */
    private static float compactBody(Spec s, Graphics2D g, float y, float cx, float cw, List<Spot> spots) {
        Font f9 = silk(9), f20 = silk(s.bigPx);
        float bigLh = s.bigPx * 1.1F;
        if (!s.big.isEmpty()) {
            y += GAP;
            float tot = -14;
            for (Big b : s.big)
                tot += Math.max(Art.width(b.label(), f9, 0.9F), Art.width(b.value(), f20)) + 14;
            float x = cx - tot / 2;
            for (Big b : s.big) {
                if (g != null) {
                    Art.text(g, b.label(), x, y, 14.4F, f9, Art.color(0x8A8A8A), 0.9F, false);
                    Art.text(g, b.value(), x, y + 14.4F, bigLh, f20, Art.color(b.color()));
                }
                x += Math.max(Art.width(b.label(), f9, 0.9F), Art.width(b.value(), f20)) + 14;
            }
            y += 14.4F + bigLh;
        }
        if (!s.gems.isEmpty()) {
            y += GAP;
            float x = cx - (s.gems.size() * 32 - 6) / 2F;
            for (int i = 0; i < s.gems.size(); i++) {
                Gem gm = s.gems.get(i);
                if (g != null) diamond(g, x, y, gm);
                if (!gm.empty()) spots.add(new Spot(i, GEM, x + 2, y + 2, 22));
                x += 32;
            }
            y += 26;
        }
        return y + PAD_B;
    }

    /** Candado de la lámina (14×14): cuerpo de 8×6 y arco de 1.5 de grueso. */
    private static void lock(Graphics2D g, float x, float y) {
        AffineTransform keep = g.getTransform();
        g.translate(x, y);
        g.scale(14 / 12F, 14 / 12F);
        g.setColor(Art.color(0xFF6B6B));
        g.fill(new Rectangle2D.Float(2, 5, 8, 6));
        Path2D p = new Path2D.Float();
        p.moveTo(4, 5);
        p.lineTo(4, 3.5F);
        p.append(new java.awt.geom.Arc2D.Float(4, 1.5F, 4, 4, 180, -180, java.awt.geom.Arc2D.OPEN), true);
        p.lineTo(8, 5);
        g.setStroke(new BasicStroke(1.5F));
        g.draw(p);
        g.setStroke(new BasicStroke(1));
        g.setTransform(keep);
    }

    /** Hueco de gema de 26×26: rombo de 18 girado 45°, punteado si está vacío; con brillo si tiene gema. */
    private static void diamond(Graphics2D g, float x, float y, Gem gm) {
        AffineTransform keep = g.getTransform();
        g.translate(x + 13, y + 13);
        g.rotate(Math.PI / 4);
        Rectangle2D.Float sq = new Rectangle2D.Float(-9, -9, 18, 18);
        if (gm.empty()) {
            g.setColor(Art.color(0x777777));
            g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] { 4, 3 }, 2));
            g.draw(new Rectangle2D.Float(-8, -8, 16, 16));
            g.setStroke(new BasicStroke(1));
        }
        else {
            // fondo tenue del color de la calidad; el ítem de la gema lo dibuja Minecraft encima
            for (int i = 4; i >= 1; i--) {
                g.setColor(Art.alpha(gm.glow(), 18));
                g.fill(new Rectangle2D.Float(-9 - i, -9 - i, 18 + 2 * i, 18 + 2 * i));
            }
            g.setColor(Art.alpha(gm.glow(), 0x55));
            g.fill(sq);
            g.setColor(new Color(255, 255, 255, 0x55));
            g.setStroke(new BasicStroke(2));
            g.draw(new Rectangle2D.Float(-8, -8, 16, 16));
            g.setStroke(new BasicStroke(1));
        }
        g.setTransform(keep);
    }
}
