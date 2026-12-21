package dev.lycoriscreative.codextooltips;

import java.util.List;

import net.minecraftforge.common.ForgeConfigSpec;

/** Opciones del cliente (config/codextooltips-client.toml). */
public final class CodexConfig {

    private CodexConfig() {}

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue GEAR;
    public static final ForgeConfigSpec.BooleanValue OTHER_ITEMS;
    public static final ForgeConfigSpec.BooleanValue ALL_ITEMS;
    public static final ForgeConfigSpec.IntValue MARGIN_PERCENT;
    public static final ForgeConfigSpec.IntValue WIDTH_PERCENT;
    public static final ForgeConfigSpec.BooleanValue DURABILITY;
    public static final ForgeConfigSpec.BooleanValue ENCHANTMENTS;
    public static final ForgeConfigSpec.BooleanValue RANK;
    public static final ForgeConfigSpec.BooleanValue ANIMATIONS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> VANILLA_MODS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("What gets the Codex tooltip").push("items");
        GEAR = b.comment("Weapons, armor, tools and shields").define("gear", true);
        OTHER_ITEMS = b.comment("Other items listed in a pack's codex/items.json").define("otherItems", true);
        ALL_ITEMS = b.comment("Every other item too, using its vanilla rarity when no data file lists it").define("allItems", false);
        VANILLA_MODS = b.comment("Mod ids whose items always keep the vanilla tooltip").defineListAllowEmpty("vanillaMods", List.of(), o -> o instanceof String);
        b.pop();
        b.comment("Layout").push("layout");
        MARGIN_PERCENT = b.comment("Top and bottom margin, as a percent of the screen height").defineInRange("marginPercent", 6, 0, 25);
        WIDTH_PERCENT = b.comment("Max width of the text column, as a percent of the screen width").defineInRange("widthPercent", 30, 15, 60);
        DURABILITY = b.comment("Durability line on the right edge").define("durability", true);
        ENCHANTMENTS = b.comment("Always list every enchantment with its level").define("enchantments", true);
        RANK = b.comment("Show the rank from the pack's data, when it has one").define("rank", true);
        ANIMATIONS = b.comment("Shine and bouncing arrows").define("animations", true);
        b.pop();
        SPEC = b.build();
    }
}
