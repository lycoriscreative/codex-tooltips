package dev.lycoriscreative.codextooltips.client;

import java.util.ArrayList;
import java.util.List;

import dev.lycoriscreative.codextooltips.CodexTooltips;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

/**
 * Lo que otro mod puede aportar al tooltip. Todos los métodos son opcionales.
 * Las integraciones se cargan solo si su mod está instalado.
 */
public interface Integration {

    /** null = no opina. */
    default Boolean isGear(ItemStack stack) {
        return null;
    }

    /** Nombre del tipo de equipo (Espada, Casco...). null = no opina. */
    default Component gearCategory(ItemStack stack) {
        return null;
    }

    /** Ranuras donde el ítem da atributos. null = no opina. */
    default EquipmentSlot[] slots(ItemStack stack) {
        return null;
    }

    /** Rareza propia de la pieza (por ejemplo, la de sus afijos). Gana sobre los archivos de datos. */
    default CodexData.Look rarity(ItemStack stack) {
        return null;
    }

    /** Ranuras de gemas, en orden. Una ranura vacía lleva gem vacío. */
    default List<Socket> sockets(ItemStack stack) {
        return List.of();
    }

    /** Ranuras de gemas para dibujar en la ranura del inventario: {total, llenas}. null = no opina. Debe ser rápido. */
    default int[] socketCount(ItemStack stack) {
        return null;
    }

    /** Líneas del tooltip que no se muestran (marcadores internos de otros mods). */
    /** Rango del jugador por diez (3.5 = 35), si un mod de rangos lo da; null si este no lo sabe. */
    default Integer playerRank10() {
        return null;
    }

    default boolean hideLine(String text) {
        return false;
    }

    /**
     * Una ranura de gema. bonus = lo que suma (va junto a las stats); substats = líneas extra debajo.
     * qualityColor es el color de la calidad.
     */
    static record Socket(ItemStack gem, Component name, Component quality, int qualityColor, List<Component> bonus, List<Component> substats) {
        public static Socket empty() {
            return new Socket(ItemStack.EMPTY, null, null, 0, List.of(), List.of());
        }

        public boolean isEmpty() {
            return this.gem.isEmpty();
        }
    }

    // ---------------------------------------------------------------------------------------------

    List<Integration> ALL = new ArrayList<>();

    static void load() {
        add("apotheosis", "dev.lycoriscreative.codextooltips.compat.ApotheosisIntegration");
    }

    private static void add(String modid, String cls) {
        if (!ModList.get().isLoaded(modid)) return;
        try {
            ALL.add((Integration) Class.forName(cls).getDeclaredConstructor().newInstance());
            CodexTooltips.LOGGER.info("Codex Tooltips: {} integration on", modid);
        }
        catch (Throwable t) {
            CodexTooltips.LOGGER.error("Codex Tooltips: could not load the {} integration: {}", modid, t.toString());
        }
    }
}
