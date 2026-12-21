package dev.lycoriscreative.codextooltips.client;

import java.awt.geom.Path2D;

/** Lee el atributo d de un path de SVG (M L H V C S Q T A Z, absolutos y relativos) y lo pasa a Java2D. */
final class SvgPath {

    private SvgPath() {}

    private final static class Reader {
        final String s;
        int i;

        Reader(String s) {
            this.s = s;
        }

        void skip() {
            while (this.i < this.s.length() && (Character.isWhitespace(this.s.charAt(this.i)) || this.s.charAt(this.i) == ','))
                this.i++;
        }

        boolean number() {
            this.skip();
            if (this.i >= this.s.length()) return false;
            char c = this.s.charAt(this.i);
            return c == '-' || c == '+' || c == '.' || Character.isDigit(c);
        }

        double num() {
            this.skip();
            int st = this.i;
            if (this.i < this.s.length() && (this.s.charAt(this.i) == '-' || this.s.charAt(this.i) == '+')) this.i++;
            boolean dot = false, exp = false;
            while (this.i < this.s.length()) {
                char c = this.s.charAt(this.i);
                if (Character.isDigit(c)) this.i++;
                else if (c == '.' && !dot && !exp) {
                    dot = true;
                    this.i++;
                }
                else if ((c == 'e' || c == 'E') && !exp) {
                    exp = true;
                    this.i++;
                    if (this.i < this.s.length() && (this.s.charAt(this.i) == '-' || this.s.charAt(this.i) == '+')) this.i++;
                }
                else break;
            }
            return Double.parseDouble(this.s.substring(st, this.i));
        }

        /** Las banderas de un arco pueden venir pegadas ("a2 2 0 1 0-2-2"). */
        boolean flag() {
            this.skip();
            char c = this.s.charAt(this.i++);
            return c == '1';
        }
    }

    static Path2D.Double parse(String d) {
        Path2D.Double p = new Path2D.Double();
        Reader r = new Reader(d);
        double cx = 0, cy = 0, sx = 0, sy = 0, lcx = 0, lcy = 0;
        char cmd = 'M', prev = ' ';
        while (true) {
            r.skip();
            if (r.i >= d.length()) break;
            char c = d.charAt(r.i);
            if (Character.isLetter(c) && c != 'e' && c != 'E') {
                cmd = c;
                r.i++;
            }
            else if (cmd == 'M') cmd = 'L';
            else if (cmd == 'm') cmd = 'l';
            boolean rel = Character.isLowerCase(cmd);
            double ox = rel ? cx : 0, oy = rel ? cy : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M' -> {
                    cx = ox + r.num();
                    cy = oy + r.num();
                    sx = cx;
                    sy = cy;
                    p.moveTo(cx, cy);
                }
                case 'L' -> {
                    cx = ox + r.num();
                    cy = oy + r.num();
                    p.lineTo(cx, cy);
                }
                case 'H' -> {
                    cx = (rel ? cx : 0) + r.num();
                    p.lineTo(cx, cy);
                }
                case 'V' -> {
                    cy = (rel ? cy : 0) + r.num();
                    p.lineTo(cx, cy);
                }
                case 'C' -> {
                    double x1 = ox + r.num(), y1 = oy + r.num(), x2 = ox + r.num(), y2 = oy + r.num();
                    cx = ox + r.num();
                    cy = oy + r.num();
                    p.curveTo(x1, y1, x2, y2, cx, cy);
                    lcx = x2;
                    lcy = y2;
                }
                case 'S' -> {
                    boolean after = "CcSs".indexOf(prev) >= 0;
                    double x1 = after ? 2 * cx - lcx : cx, y1 = after ? 2 * cy - lcy : cy;
                    double x2 = ox + r.num(), y2 = oy + r.num();
                    cx = ox + r.num();
                    cy = oy + r.num();
                    p.curveTo(x1, y1, x2, y2, cx, cy);
                    lcx = x2;
                    lcy = y2;
                }
                case 'Q' -> {
                    double x1 = ox + r.num(), y1 = oy + r.num();
                    cx = ox + r.num();
                    cy = oy + r.num();
                    p.quadTo(x1, y1, cx, cy);
                    lcx = x1;
                    lcy = y1;
                }
                case 'T' -> {
                    boolean after = "QqTt".indexOf(prev) >= 0;
                    double x1 = after ? 2 * cx - lcx : cx, y1 = after ? 2 * cy - lcy : cy;
                    cx = ox + r.num();
                    cy = oy + r.num();
                    p.quadTo(x1, y1, cx, cy);
                    lcx = x1;
                    lcy = y1;
                }
                case 'A' -> {
                    double rx = r.num(), ry = r.num(), rot = r.num();
                    boolean large = r.flag(), sweep = r.flag();
                    double x = ox + r.num(), y = oy + r.num();
                    arc(p, cx, cy, rx, ry, rot, large, sweep, x, y);
                    cx = x;
                    cy = y;
                }
                case 'Z' -> {
                    p.closePath();
                    cx = sx;
                    cy = sy;
                }
                default -> {
                    return p;
                }
            }
            prev = cmd;
        }
        return p;
    }

    /** Arco elíptico de SVG convertido en curvas de Bézier (fórmulas de la especificación, apéndice F.6). */
    private static void arc(Path2D.Double p, double x1, double y1, double rx, double ry, double angle, boolean large, boolean sweep, double x2, double y2) {
        if (rx == 0 || ry == 0) {
            p.lineTo(x2, y2);
            return;
        }
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        double phi = Math.toRadians(angle), cos = Math.cos(phi), sin = Math.sin(phi);
        double dx = (x1 - x2) / 2, dy = (y1 - y2) / 2;
        double x1p = cos * dx + sin * dy, y1p = -sin * dx + cos * dy;
        double lam = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry);
        if (lam > 1) {
            rx *= Math.sqrt(lam);
            ry *= Math.sqrt(lam);
        }
        double num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;
        double den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
        double co = Math.sqrt(Math.max(0, num / den)) * (large == sweep ? -1 : 1);
        double cxp = co * rx * y1p / ry, cyp = -co * ry * x1p / rx;
        double cx = cos * cxp - sin * cyp + (x1 + x2) / 2, cy = sin * cxp + cos * cyp + (y1 + y2) / 2;
        double t1 = Math.atan2((y1p - cyp) / ry, (x1p - cxp) / rx);
        double t2 = Math.atan2((-y1p - cyp) / ry, (-x1p - cxp) / rx);
        double dt = t2 - t1;
        if (sweep && dt < 0) dt += 2 * Math.PI;
        else if (!sweep && dt > 0) dt -= 2 * Math.PI;
        int segs = (int) Math.ceil(Math.abs(dt) / (Math.PI / 2));
        double step = dt / segs, k = 4.0 / 3.0 * Math.tan(step / 4);
        double t = t1;
        for (int i = 0; i < segs; i++) {
            double c1 = Math.cos(t), s1 = Math.sin(t), c2 = Math.cos(t + step), s2 = Math.sin(t + step);
            double ex1 = c1 - k * s1, ey1 = s1 + k * c1, ex2 = c2 + k * s2, ey2 = s2 - k * c2;
            p.curveTo(cx + rx * (cos * ex1) - ry * (sin * ey1), cy + rx * (sin * ex1) + ry * (cos * ey1),
                cx + rx * (cos * ex2) - ry * (sin * ey2), cy + rx * (sin * ex2) + ry * (cos * ey2),
                cx + rx * (cos * c2) - ry * (sin * s2), cy + rx * (sin * c2) + ry * (cos * s2));
            t += step;
        }
    }
}
