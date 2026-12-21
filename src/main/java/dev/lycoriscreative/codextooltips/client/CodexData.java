package dev.lycoriscreative.codextooltips.client;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.lycoriscreative.codextooltips.CodexTooltips;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Datos que cada pack puede dar, en cualquier namespace de assets (resource packs incluidos):
 * <ul>
 * <li>codex/rarities.json: {"rarities":[{"id","name","color","frame"}]}. Mismo id = se reemplaza.</li>
 * <li>codex/items.json: {"rarities":[ids], "categories":[claves de idioma], "items":{"mod:item":[rango x10 o -1, rareza, categoría]}}</li>
 * <li>codex/attributes.json: {"mod:atributo":{"icon":"fire","color":"#FF7A2A","chip":true}}</li>
 * <li>codex/lore.json: {"items":{"mod:item":{"lore":"clave de idioma de la historia","set":"clave del nombre del set"}}}</li>
 * </ul>
 * Los archivos se leen en orden de prioridad de los packs: el último gana.
 */
public final class CodexData extends SimplePreparableReloadListener<CodexData.Loaded> {

    public static final CodexData INSTANCE = new CodexData();

    /** Cómo se ve una rareza. frame: 0 sin adorno, 4 brillo, 5 esquinas, 6 estrella. */
    public static record Look(String id, Component name, int color, int frame) {}

    /** Datos de un ítem: rango x10 (-1 si no tiene), rareza y clave de idioma de su categoría. */
    public static record Info(int rank10, Look rarity, String category) {}

    /** Historia del ítem y nombre de su set, como claves de idioma (cualquiera puede ser null). */
    public static record Lore(String text, String set) {}

    /** Estilo de un atributo: ícono, color y si se muestra como chip (daño de un elemento). */
    public static record AttrStyle(String icon, int color, boolean chip) {}

    static record Loaded(Map<String, Look> rarities, java.util.Set<String> prism, Map<ResourceLocation, RawInfo> items, Map<ResourceLocation, AttrStyle> attrs, Map<ResourceLocation, Lore> lore) {}

    static record RawInfo(int rank10, String rarity, String category) {}

    private static Map<String, Look> rarities = Map.of();
    private static java.util.Set<String> prism = java.util.Set.of();
    private static Map<Item, Info> items = Map.of();
    private static Map<Attribute, AttrStyle> attrs = Map.of();
    private static Map<Item, Lore> lore = Map.of();

    private CodexData() {}

    public static Info get(ItemStack stack) {
        return stack.isEmpty() ? null : items.get(stack.getItem());
    }

    public static Lore lore(ItemStack stack) {
        return stack.isEmpty() ? null : lore.get(stack.getItem());
    }

    public static Look rarity(String id) {
        return rarities.get(id);
    }

    /** La rareza cambia de color con el tiempo ("prism": true en rarities.json). */
    public static boolean prism(Look look) {
        return prism.contains(look.id());
    }

    /** El estilo del atributo: el del archivo, o uno adivinado por su nombre (fire, mana, cooldown...). */
    public static AttrStyle style(Attribute a) {
        AttrStyle s = attrs.get(a);
        return s != null ? s : GUESSED.computeIfAbsent(a, CodexData::guess);
    }

    private static final Map<Attribute, AttrStyle> GUESSED = new HashMap<>();

    private static final String[][] GUESS = { { "fire", "fire", "#FF7A2A" }, { "flame", "fire", "#FF7A2A" }, { "ice", "ice", "#8FE3FF" },
        { "frost", "ice", "#8FE3FF" }, { "lightning", "lightning", "#FFE14A" }, { "thunder", "lightning", "#FFE14A" }, { "poison", "poison", "#7DFF5A" },
        { "nature", "leaf", "#7DFF5A" }, { "wind", "wind", "#BDF5E6" }, { "holy", "light", "#FFF2A8" }, { "dark", "darkness", "#A07BFF" },
        { "shadow", "darkness", "#A07BFF" }, { "ender", "ender", "#C98BFF" }, { "blood", "blood", "#E0404A" }, { "eldritch", "eldritch", "#3FD0B0" },
        { "mana", "mana", "#6A8CFF" }, { "cooldown", "clock", "#8FE3FF" }, { "cast", "hourglass", "#FFE680" }, { "summon", "summon", "#9FE0A0" },
        { "spell", "magic", "#C27BFF" }, { "magic", "magic", "#C27BFF" }, { "crit", "crit", "#FF9A6B" }, { "attack_speed", "speed", "#FFE680" },
        { "move", "boot", "#BDF5E6" }, { "speed", "speed", "#FFE680" }, { "health", "heart", "#FF6B6B" }, { "life", "heart", "#FF6B6B" },
        { "regen", "regen", "#FF8A8A" }, { "heal", "regen", "#FF8A8A" }, { "armor", "shield", "#D9D9D9" }, { "resist", "resist", "#C9C9C9" },
        { "protection", "resist", "#C9C9C9" }, { "pierce", "pierce", "#FFCF9A" }, { "penetration", "pierce", "#FFCF9A" }, { "reach", "reach", "#BDF5E6" },
        { "range", "range", "#BDF5E6" }, { "arrow", "bow", "#D9D9D9" }, { "draw", "bow", "#D9D9D9" }, { "damage", "sword", "#D9D9D9" },
        { "luck", "clover", "#7DFF5A" }, { "experience", "xp", "#7DFF5A" }, { "mining", "pick", "#D9D9D9" }, { "dig", "pick", "#D9D9D9" },
        { "light", "light", "#FFF2A8" } };

    private static AttrStyle guess(Attribute a) {
        ResourceLocation id = ForgeRegistries.ATTRIBUTES.getKey(a);
        String p = id == null ? a.getDescriptionId().toLowerCase() : id.getPath().toLowerCase();
        for (String[] r : GUESS)
            if (p.contains(r[0])) return new AttrStyle(r[1], color(r[2]), false);
        return new AttrStyle("dot", 0xD9D9D9, false);
    }

    public static Map<Attribute, AttrStyle> styles() {
        return attrs;
    }

    /** Rareza de vanilla cuando el ítem no está en ningún archivo. */
    public static Look vanilla(ItemStack stack) {
        Rarity r = stack.getRarity();
        String id = switch (r) {
            case COMMON -> "common";
            case UNCOMMON -> "uncommon";
            case RARE -> "rare";
            case EPIC -> "epic";
        };
        Look l = rarities.get(id);
        if (l != null) return l;
        Integer c = r.color.getColor();
        return new Look(id, Component.literal(r.name()), c == null ? 0xAAAAAA : c, Math.min(r.ordinal(), 3));
    }

    @Override
    protected Loaded prepare(ResourceManager rm, ProfilerFiller profiler) {
        Map<String, Look> rar = new LinkedHashMap<>();
        java.util.Set<String> pr = new java.util.HashSet<>();
        Map<ResourceLocation, RawInfo> its = new HashMap<>();
        Map<ResourceLocation, AttrStyle> at = new HashMap<>();
        Map<ResourceLocation, Lore> lo = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<Resource>> en : rm.listResourceStacks("codex", p -> p.getPath().endsWith(".json")).entrySet()) {
            String file = en.getKey().getPath().substring("codex/".length());
            for (Resource res : en.getValue()) {
                try (Reader r = res.openAsReader()) {
                    JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
                    switch (file) {
                        case "rarities.json" -> readRarities(root, rar, pr);
                        case "items.json" -> readItems(root, its);
                        case "attributes.json" -> readAttrs(root, at);
                        case "lore.json" -> readLore(root, lo);
                        default -> {}
                    }
                }
                catch (Exception ex) {
                    CodexTooltips.LOGGER.error("Could not read {} from {}: {}", en.getKey(), res.sourcePackId(), ex.toString());
                }
            }
        }
        return new Loaded(rar, pr, its, at, lo);
    }

    private static void readRarities(JsonObject root, Map<String, Look> out, java.util.Set<String> prism) {
        for (JsonElement e : root.getAsJsonArray("rarities")) {
            JsonObject o = e.getAsJsonObject();
            String id = o.get("id").getAsString();
            String name = o.has("name") ? o.get("name").getAsString() : "rarity.codextooltips." + id;
            out.put(id, new Look(id, Component.translatable(name), color(o.get("color").getAsString()), o.has("frame") ? o.get("frame").getAsInt() : 0));
            if (o.has("prism") && o.get("prism").getAsBoolean()) prism.add(id);
            else prism.remove(id);
        }
    }

    private static void readItems(JsonObject root, Map<ResourceLocation, RawInfo> out) {
        JsonArray rars = root.getAsJsonArray("rarities");
        JsonArray cats = root.has("categories") ? root.getAsJsonArray("categories") : new JsonArray();
        for (Map.Entry<String, JsonElement> en : root.getAsJsonObject("items").entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(en.getKey());
            if (id == null) continue;
            JsonArray a = en.getValue().getAsJsonArray();
            int cat = a.size() > 2 ? a.get(2).getAsInt() : -1;
            out.put(id, new RawInfo(a.get(0).getAsInt(), rars.get(a.get(1).getAsInt()).getAsString(), cat >= 0 && cat < cats.size() ? cats.get(cat).getAsString() : null));
        }
    }

    private static void readAttrs(JsonObject root, Map<ResourceLocation, AttrStyle> out) {
        for (Map.Entry<String, JsonElement> en : root.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(en.getKey());
            if (id == null || !en.getValue().isJsonObject()) continue;
            JsonObject o = en.getValue().getAsJsonObject();
            out.put(id, new AttrStyle(o.has("icon") ? o.get("icon").getAsString() : "dot", o.has("color") ? color(o.get("color").getAsString()) : 0xFFFFFF,
                o.has("chip") && o.get("chip").getAsBoolean()));
        }
    }

    private static void readLore(JsonObject root, Map<ResourceLocation, Lore> out) {
        for (Map.Entry<String, JsonElement> en : root.getAsJsonObject("items").entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(en.getKey());
            if (id == null || !en.getValue().isJsonObject()) continue;
            JsonObject o = en.getValue().getAsJsonObject();
            out.put(id, new Lore(o.has("lore") ? o.get("lore").getAsString() : null, o.has("set") ? o.get("set").getAsString() : null));
        }
    }

    static int color(String s) {
        return Integer.parseInt(s.startsWith("#") ? s.substring(1) : s, 16) & 0xFFFFFF;
    }

    /** Fuentes TTF e íconos SVG del dibujo de los paneles (PanelArt), desde los recursos del juego. */
    private static void initArt(ResourceManager rm) {
        try {
            Map<String, String> icons = new java.util.LinkedHashMap<>();
            for (var res : rm.getResourceStack(new ResourceLocation(CodexTooltips.MODID, "codex/icons.json"))) {
                try (var r = res.openAsReader()) {
                    com.google.gson.JsonObject o = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
                    for (var en : o.entrySet())
                        icons.put(en.getKey(), en.getValue().getAsString());
                }
            }
            Art.init(path -> {
                try {
                    return rm.getResource(new ResourceLocation(CodexTooltips.MODID, path)).orElseThrow().open();
                }
                catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }, icons);
            ArtTex.clear();
        }
        catch (Throwable t) {
            CodexTooltips.LOGGER.error("Codex Tooltips: could not load the panel fonts or icons", t);
        }
    }

    @Override
    protected void apply(Loaded data, ResourceManager rm, ProfilerFiller profiler) {
        rarities = data.rarities();
        prism = data.prism();
        ItemMask.clear();
        initArt(rm);
        Map<Item, Info> m = new HashMap<>();
        int missing = 0;
        for (Map.Entry<ResourceLocation, RawInfo> en : data.items().entrySet()) {
            if (!ForgeRegistries.ITEMS.containsKey(en.getKey())) continue;
            Item item = ForgeRegistries.ITEMS.getValue(en.getKey());
            Look look = rarities.get(en.getValue().rarity());
            if (look == null) {
                missing++;
                continue;
            }
            m.put(item, new Info(en.getValue().rank10(), look, en.getValue().category()));
        }
        items = m;
        Map<Attribute, AttrStyle> a = new HashMap<>();
        for (Map.Entry<ResourceLocation, AttrStyle> en : data.attrs().entrySet()) {
            Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(en.getKey());
            if (attr != null) a.put(attr, en.getValue());
        }
        attrs = a;
        GUESSED.clear();
        Map<Item, Lore> l = new HashMap<>();
        for (Map.Entry<ResourceLocation, Lore> en : data.lore().entrySet()) {
            if (ForgeRegistries.ITEMS.containsKey(en.getKey())) l.put(ForgeRegistries.ITEMS.getValue(en.getKey()), en.getValue());
        }
        lore = l;
        CodexTooltips.LOGGER.info("Codex Tooltips: {} rarities, {} items, {} attribute styles{}", rarities.size(), m.size(), a.size(),
            missing > 0 ? " (" + missing + " items name an unknown rarity)" : "");
    }

    /** Rango para mostrar, por ejemplo "5.2". */
    public static String rankText(Info info) {
        return (info.rank10() / 10) + "." + (info.rank10() % 10);
    }

    static List<String> rarityIds() {
        return new ArrayList<>(rarities.keySet());
    }
}
