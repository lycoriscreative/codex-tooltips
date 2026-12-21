package dev.lycoriscreative.codextooltips.client;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

/** Qué es equipo y de qué tipo, sin depender de ningún mod. Las integraciones pueden opinar antes. */
public final class Gear {

    private Gear() {}

    public enum Kind {
        WEAPON, RANGED, ARMOR, SHIELD, TOOL, OTHER
    }

    public static boolean isGear(ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (Integration i : Integration.ALL) {
            Boolean b = i.isGear(stack);
            if (b != null) return b;
        }
        var item = stack.getItem();
        return item instanceof TieredItem || item instanceof ArmorItem || item instanceof ShieldItem || item instanceof ProjectileWeaponItem
            || item instanceof TridentItem || (stack.isDamageableItem() && stack.getMaxStackSize() == 1 && !stack.isEdible());
    }

    public static Kind kind(ItemStack stack) {
        var item = stack.getItem();
        if (item instanceof ArmorItem) return Kind.ARMOR;
        if (item instanceof ShieldItem || stack.canPerformAction(net.minecraftforge.common.ToolActions.SHIELD_BLOCK)) return Kind.SHIELD;
        if (item instanceof ProjectileWeaponItem) return Kind.RANGED;
        if (item instanceof SwordItem || item instanceof TridentItem || item instanceof AxeItem) return Kind.WEAPON;
        if (item instanceof DiggerItem) return Kind.TOOL;
        if (LivingEntity.getEquipmentSlotForItem(stack).getType() == EquipmentSlot.Type.ARMOR) return Kind.ARMOR;
        return stack.getAttributeModifiers(EquipmentSlot.MAINHAND).isEmpty() ? Kind.OTHER : Kind.WEAPON;
    }

    public static EquipmentSlot[] slots(ItemStack stack) {
        for (Integration i : Integration.ALL) {
            EquipmentSlot[] s = i.slots(stack);
            if (s != null) return s;
        }
        EquipmentSlot s = LivingEntity.getEquipmentSlotForItem(stack);
        if (kind(stack) == Kind.SHIELD) return new EquipmentSlot[] { EquipmentSlot.OFFHAND, EquipmentSlot.MAINHAND };
        return new EquipmentSlot[] { s };
    }

    public static Component category(ItemStack stack) {
        for (Integration i : Integration.ALL) {
            Component c = i.gearCategory(stack);
            if (c != null) return c;
        }
        Kind k = kind(stack);
        if (k == Kind.ARMOR) return Component.translatable("codextooltips.slot." + LivingEntity.getEquipmentSlotForItem(stack).getName());
        if (k == Kind.TOOL) {
            String cls = stack.getItem().getClass().getSimpleName().toLowerCase();
            for (String t : new String[] { "pickaxe", "shovel", "hoe", "axe" })
                if (cls.contains(t)) return Component.translatable("codextooltips.tool." + t);
        }
        return Component.translatable("codextooltips.kind." + k.name().toLowerCase());
    }

    /** Rareza: la de una integración, la del archivo de datos o la de vanilla. */
    public static CodexData.Look rarity(ItemStack stack) {
        for (Integration i : Integration.ALL) {
            CodexData.Look l = i.rarity(stack);
            if (l != null) return l;
        }
        CodexData.Info info = CodexData.get(stack);
        return info != null ? info.rarity() : CodexData.vanilla(stack);
    }
}
