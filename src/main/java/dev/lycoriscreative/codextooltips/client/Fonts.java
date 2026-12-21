package dev.lycoriscreative.codextooltips.client;

import java.util.Optional;

import dev.lycoriscreative.codextooltips.CodexConfig;
import dev.lycoriscreative.codextooltips.CodexTooltips;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * Las dos fuentes del tooltip: Silkscreen (pixelada) para el texto y Cinzel para el nombre y la rareza.
 * Las dos son SIL Open Font License; las licencias van en la carpeta licenses del repositorio.
 * Los caracteres que no tienen caen en la fuente de Minecraft.
 */
final class Fonts {

    private Fonts() {}

    static final ResourceLocation SILK = new ResourceLocation(CodexTooltips.MODID, "silk");
    static final ResourceLocation CINZEL = new ResourceLocation(CodexTooltips.MODID, "cinzel");

    static boolean on() {
        return CodexConfig.PIXEL_FONT.get();
    }

    static MutableComponent silk(String s) {
        return on() ? Component.literal(s).withStyle(st -> st.withFont(SILK)) : Component.literal(s);
    }

    static MutableComponent silk(Component c) {
        return restyle(c, SILK);
    }

    static MutableComponent cinzel(String s) {
        return on() ? Component.literal(s).withStyle(st -> st.withFont(CINZEL)) : Component.literal(s);
    }

    /** El mismo texto con sus colores y estilos, pero en otra fuente. */
    static MutableComponent restyle(FormattedText t, ResourceLocation font) {
        MutableComponent out = Component.empty();
        t.visit((style, s) -> {
            out.append(Component.literal(s).withStyle(on() ? style.withFont(font) : style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** Separa las letras (como letter-spacing) para los títulos en mayúsculas. */
    static String spaced(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return b.toString();
    }
}
