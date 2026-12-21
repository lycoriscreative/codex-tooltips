package dev.lycoriscreative.codextooltips.client;

import java.util.Map;

import net.minecraft.client.gui.GuiGraphics;

/** Íconos de 8×8 dibujados con píxeles; codex/attributes.json elige uno por atributo. */
public final class Icons {

    private Icons() {}

    private static final Map<String, String[]> SHAPES = Map.ofEntries(
        Map.entry("fire", new String[] { "...#....", "...##...", "..###...", "..####..", ".######.", ".##..##.", ".##..##.", "..####.." }),
        Map.entry("ice", new String[] { "...##...", "#..##..#", ".#.##.#.", "########", "########", ".#.##.#.", "#..##..#", "...##..." }),
        Map.entry("lightning", new String[] { "....###.", "...###..", "..###...", ".######.", "...###..", "..###...", ".##.....", "#......." }),
        Map.entry("poison", new String[] { "...##...", "...##...", "..####..", ".######.", "########", "########", ".######.", "..####.." }),
        Map.entry("wind", new String[] { "....###.", ".......#", "#######.", "........", "########", "......#.", "....##..", "........" }),
        Map.entry("darkness", new String[] { "..####..", ".###....", "###.....", "###.....", "###.....", "###.....", ".###....", "..####.." }),
        Map.entry("light", new String[] { "...##...", "...##...", "..####..", "########", "########", "..####..", "...##...", "...##..." }),
        Map.entry("star", new String[] { "...#....", "...#....", "..###...", "#######.", ".#####..", "..###...", ".##.##..", "#.....#." }),
        Map.entry("rune", new String[] { "...##...", "..#..#..", ".#.##.#.", "#.#..#.#", "#.#..#.#", ".#.##.#.", "..#..#..", "...##..." }),
        Map.entry("sword", new String[] { ".......#", "......#.", ".....#..", "#...#...", ".#.#....", "..#.....", ".#.#....", "#......." }),
        Map.entry("shield", new String[] { "########", "#......#", "#......#", "#......#", ".#....#.", ".#....#.", "..#..#..", "...##..." }),
        Map.entry("heart", new String[] { "........", ".##..##.", "########", "########", ".######.", "..####..", "...##...", "........" }),
        Map.entry("speed", new String[] { "#...#...", ".#...#..", "..#...#.", "...#...#", "..#...#.", ".#...#..", "#...#...", "........" }),
        Map.entry("boot", new String[] { "..###...", "..###...", "..###...", "..###...", "..####..", "..#####.", "########", "########" }),
        Map.entry("clover", new String[] { ".##..##.", "########", "########", ".######.", ".######.", "########", "###..###", "...##..." }),
        Map.entry("reach", new String[] { "........", ".....#..", "......#.", "########", "######.#", "......#.", ".....#..", "........" }),
        Map.entry("crit", new String[] { "#..#..#.", ".#.#.#..", "..###...", "####.###", "..###...", ".#.#.#..", "#..#..#.", "........" }),
        Map.entry("pick", new String[] { ".#####..", "#..#..#.", "...#...#", "...#....", "...#....", "...#....", "...#....", "...#...." }),
        Map.entry("bow", new String[] { "####....", "#..#....", "#...#...", ".#...#..", "..#...#.", "...#...#", "....#..#", ".....###" }),
        Map.entry("dot", new String[] { "........", "..####..", ".######.", ".######.", ".######.", ".######.", "..####..", "........" }));

    public static boolean exists(String icon) {
        return SHAPES.containsKey(icon);
    }

    public static void draw(GuiGraphics gfx, String icon, int color, int x, int y) {
        String[] s = SHAPES.getOrDefault(icon, SHAPES.get("dot"));
        int c = 0xFF000000 | color;
        for (int j = 0; j < s.length; j++) {
            for (int i = 0; i < s[j].length(); i++) {
                if (s[j].charAt(i) == '#') gfx.fill(x + i, y + j, x + i + 1, y + j + 1, c);
            }
        }
    }
}
