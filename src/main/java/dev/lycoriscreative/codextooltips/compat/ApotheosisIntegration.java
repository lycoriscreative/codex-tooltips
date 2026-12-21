package dev.lycoriscreative.codextooltips.compat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dev.lycoriscreative.codextooltips.client.CodexData;
import dev.lycoriscreative.codextooltips.client.Integration;
import dev.shadowsoffire.apotheosis.adventure.affix.AffixHelper;
import dev.shadowsoffire.apotheosis.adventure.client.SocketTooltipRenderer;
import dev.shadowsoffire.apotheosis.adventure.loot.LootCategory;
import dev.shadowsoffire.apotheosis.adventure.loot.LootRarity;
import dev.shadowsoffire.apotheosis.adventure.socket.SocketHelper;
import dev.shadowsoffire.apotheosis.adventure.socket.gem.GemInstance;
import dev.shadowsoffire.placebo.reload.DynamicHolder;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Apotheosis: categoría de equipo, rareza de los afijos y gemas engastadas.
 * Si el fork de Trascendencia está instalado, también muestra las subestadísticas de cada gema.
 * Esta clase solo se carga si Apotheosis está instalado.
 */
public class ApotheosisIntegration implements Integration {

    private final Method substats;

    public ApotheosisIntegration() {
        Method m = null;
        try {
            m = Class.forName("dev.shadowsoffire.apotheosis.adventure.trascendencia.Substats").getMethod("describe", ItemStack.class);
        }
        catch (Throwable ignored) {}
        this.substats = m;
    }

    @Override
    public Boolean isGear(ItemStack stack) {
        return LootCategory.forItem(stack).isNone() ? null : true;
    }

    @Override
    public Component gearCategory(ItemStack stack) {
        LootCategory cat = LootCategory.forItem(stack);
        return cat.isNone() ? null : Component.translatable(cat.getDescId());
    }

    @Override
    public EquipmentSlot[] slots(ItemStack stack) {
        LootCategory cat = LootCategory.forItem(stack);
        return cat.isNone() ? null : cat.getSlots();
    }

    @Override
    public CodexData.Look rarity(ItemStack stack) {
        DynamicHolder<LootRarity> rar = AffixHelper.getRarity(stack);
        if (!rar.isBound()) return null;
        LootRarity r = rar.get();
        return new CodexData.Look("apotheosis:" + rar.getId().getPath(), r.toComponent(), r.getColor().getValue() & 0xFFFFFF, Math.min(6, 1 + r.ordinal()));
    }

    @Override
    public List<Socket> sockets(ItemStack stack) {
        int n = SocketHelper.getSockets(stack);
        if (n <= 0) return List.of();
        List<GemInstance> gems = SocketHelper.getGems(stack);
        List<Socket> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            GemInstance inst = i < gems.size() ? gems.get(i) : null;
            if (inst == null || !inst.isValid()) {
                out.add(Socket.empty());
                continue;
            }
            String nameKey = "item.apotheosis.gem." + inst.gem().getId();
            Component name = I18n.exists(nameKey) ? Component.translatable(nameKey) : inst.gemStack().getHoverName();
            String qKey = "gem_quality." + inst.rarity().getId();
            Component quality = I18n.exists(qKey) ? Component.translatable(qKey) : inst.rarity().get().toComponent();
            out.add(new Socket(inst.gemStack(), name, quality, inst.rarity().get().getColor().getValue() & 0xFFFFFF,
                List.of(SocketTooltipRenderer.getSocketDesc(inst)), substats(inst.gemStack())));
        }
        return out;
    }

    @Override
    public int[] socketCount(ItemStack stack) {
        int n = SocketHelper.getSockets(stack);
        if (n <= 0) return null;
        int filled = 0;
        for (GemInstance inst : SocketHelper.getGems(stack)) {
            if (inst != null && inst.isValid()) filled++;
        }
        return new int[] { n, Math.min(n, filled) };
    }

    @SuppressWarnings("unchecked")
    private List<Component> substats(ItemStack gem) {
        if (this.substats == null) return List.of();
        try {
            return (List<Component>) this.substats.invoke(null, gem);
        }
        catch (Throwable t) {
            return List.of();
        }
    }

    @Override
    public boolean hideLine(String text) {
        return "APOTH_REMOVE_MARKER".equals(text);
    }
}
