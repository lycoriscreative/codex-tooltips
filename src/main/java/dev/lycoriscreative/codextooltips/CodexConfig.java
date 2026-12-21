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
    public static final ForgeConfigSpec.BooleanValue PIXEL_FONT;
    public static final ForgeConfigSpec.DoubleValue PANEL_SCALE;
    public static final ForgeConfigSpec.DoubleValue TEST_PLAYER_RANK;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> VANILLA_MODS;
    public static final ForgeConfigSpec.BooleanValue SLOT_BORDERS;
    public static final ForgeConfigSpec.BooleanValue SLOT_GEMS;
    public static final ForgeConfigSpec.EnumValue<RankMode> SLOT_RANK;

    /** Qué ranuras muestran el rango. */
    public enum RankMode {
        ALL, GEAR, NONE
    }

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
        ANIMATIONS = b.comment("Shine, sparkles and bouncing arrows, in tooltips and slots").define("animations", true);
        PIXEL_FONT = b.comment("Pixel font (Silkscreen) for the text and Cinzel for names; false uses the Minecraft font").define("pixelFont", true);
        PANEL_SCALE = b.comment("Screen pixels per design pixel for the tooltip panels; 0 = follow the window height (1.0 at 1080)").defineInRange("panelScale", 0.0, 0.0, 6.0);
        TEST_PLAYER_RANK = b.comment("For testing the locked notice until a rank mod is linked: the player's rank (e.g. 3.5); -1 = off").defineInRange("testPlayerRank", -1.0, -1.0, 100.0);
        b.pop();
        b.comment("Inventory slots").push("slots");
        SLOT_BORDERS = b.comment("Paint inventory slots by the rarity of their item (common items and blocks without data stay vanilla)").define("borders", true);
        SLOT_GEMS = b.comment("A dot per gem socket in the top left corner").define("gems", true);
        SLOT_RANK = b.comment("Show the rank in the slot: ALL, GEAR (weapons, armor, tools) or NONE").defineEnum("rank", RankMode.GEAR);
        b.pop();
        SPEC = b.build();
    }
}
