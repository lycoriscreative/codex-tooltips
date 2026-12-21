package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;

import dev.lycoriscreative.codextooltips.CodexTooltips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Silueta de cada ítem en la cuadrícula de 16x16 de la interfaz, para dibujarle un contorno.
 * El ítem se dibuja una sola vez en una textura aparte y se guarda qué píxeles tapa; después
 * el contorno son solo rectángulos de 1 px, así que no cuesta nada dibujarlo cada cuadro.
 */
final class ItemMask {

    private ItemMask() {}

    /**
     * rows: un int por fila, bit x = el ítem tapa ese píxel.
     * ring1: píxeles pegados al ítem (contorno). ring2: los de alrededor (halo). Cada uno empaquetado como x | y << 8.
     */
    static record Mask(int[] rows, int[] ring1, int[] ring2) {
        boolean covers(int x, int y) {
            return x >= 0 && x < 16 && y >= 0 && y < 16 && (this.rows[y] >> x & 1) != 0;
        }
    }

    private static final Mask EMPTY = new Mask(new int[16], new int[0], new int[0]);
    private static final Map<Item, Mask> CACHE = new HashMap<>();
    private static TextureTarget target;
    private static boolean broken;

    static void clear() {
        CACHE.clear();
    }

    static Mask get(GuiGraphics gfx, ItemStack stack) {
        Mask m = CACHE.get(stack.getItem());
        if (m != null) return m;
        m = broken ? EMPTY : render(gfx, stack);
        CACHE.put(stack.getItem(), m);
        return m;
    }

    private static Mask render(GuiGraphics gfx, ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        Matrix4f oldProj = RenderSystem.getProjectionMatrix();
        VertexSorting oldSort = RenderSystem.getVertexSorting();
        NativeImage img = null;
        try {
            gfx.flush();
            if (target == null) {
                target = new TextureTarget(16, 16, true, Minecraft.ON_OSX);
                target.setClearColor(0, 0, 0, 0);
            }
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            // la misma proyección que usa la interfaz, pero de 16x16
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, 16, 16, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            g.renderFakeItem(stack, 0, 0);
            g.flush();
            img = new NativeImage(16, 16, false);
            RenderSystem.bindTexture(target.getColorTextureId());
            img.downloadTexture(0, false);
            int[] rows = new int[16];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    // la textura viene de abajo hacia arriba
                    int a = img.getPixelRGBA(x, 15 - y) >>> 24;
                    if (a > 24) rows[y] |= 1 << x;
                }
            }
            return build(rows);
        }
        catch (Throwable t) {
            broken = true;
            CodexTooltips.LOGGER.error("Codex Tooltips: could not read item outlines, slots will skip them: {}", t.toString());
            return EMPTY;
        }
        finally {
            if (img != null) img.close();
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    static Mask build(int[] rows) {
        Mask probe = new Mask(rows, null, null);
        List<Integer> r1 = new ArrayList<>(), r2 = new ArrayList<>();
        boolean[] in1 = new boolean[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (probe.covers(x, y)) continue;
                if (probe.covers(x + 1, y) || probe.covers(x - 1, y) || probe.covers(x, y + 1) || probe.covers(x, y - 1)) {
                    r1.add(x | y << 8);
                    in1[y * 16 + x] = true;
                }
            }
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (probe.covers(x, y) || in1[y * 16 + x]) continue;
                boolean near = false;
                for (int dy = -1; dy <= 1 && !near; dy++)
                    for (int dx = -1; dx <= 1 && !near; dx++) {
                        int nx = x + dx, ny = y + dy;
                        near = nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && in1[ny * 16 + nx];
                    }
                if (near) r2.add(x | y << 8);
            }
        }
        return new Mask(rows, r1.stream().mapToInt(Integer::intValue).toArray(), r2.stream().mapToInt(Integer::intValue).toArray());
    }
}
