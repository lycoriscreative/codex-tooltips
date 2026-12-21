package dev.lycoriscreative.codextooltips.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.settings.KeyConflictContext;

/**
 * Teclas del tooltip, cambiables en Controles (sección Codex Tooltips).
 * Dentro de un inventario las teclas mantenidas se leen directo del teclado, porque ahí
 * KeyMapping.isDown() no se actualiza.
 */
public final class Keys {

    private Keys() {}

    static final String CAT = "key.categories.codextooltips";

    /** Mantener + rueda: desplaza el tooltip. */
    public static final KeyMapping SCROLL = new KeyMapping("key.codextooltips.scroll", KeyConflictContext.GUI, Type.KEYSYM, GLFW.GLFW_KEY_LEFT_SHIFT, CAT);
    /** Mantener: versión mínima. */
    public static final KeyMapping COMPACT = new KeyMapping("key.codextooltips.compact", KeyConflictContext.GUI, Type.KEYSYM, GLFW.GLFW_KEY_LEFT_CONTROL, CAT);
    /** Presionar sobre un ítem: guardar o comparar. Junto con la vista mínima: tooltip original. */
    public static final KeyMapping COMPARE = new KeyMapping("key.codextooltips.compare", KeyConflictContext.GUI, Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CAT);
    /** Salir de la comparación. */
    public static final KeyMapping EXIT = new KeyMapping("key.codextooltips.exit", KeyConflictContext.GUI, Type.KEYSYM, GLFW.GLFW_KEY_ESCAPE, CAT);

    /** True si la tecla asignada está apretada ahora (sirve dentro de pantallas). */
    public static boolean held(KeyMapping key) {
        InputConstants.Key k = key.getKey();
        if (k.equals(InputConstants.UNKNOWN)) return false;
        long win = Minecraft.getInstance().getWindow().getWindow();
        if (k.getType() == Type.MOUSE) return GLFW.glfwGetMouseButton(win, k.getValue()) == GLFW.GLFW_PRESS;
        return InputConstants.isKeyDown(win, k.getValue());
    }

    public static boolean pressed(KeyMapping key, int keyCode, int scanCode) {
        return !key.getKey().equals(InputConstants.UNKNOWN) && key.getKey().getType() == Type.KEYSYM && key.matches(keyCode, scanCode);
    }

    /** Nombre de la tecla asignada, para los avisos en pantalla. */
    public static Component name(KeyMapping key) {
        return key.getTranslatedKeyMessage();
    }

    public static boolean scrollHeld() {
        return held(SCROLL);
    }

    public static boolean compactHeld() {
        return held(COMPACT);
    }

    public static boolean compareHeld() {
        return held(COMPARE);
    }
}
