# Codex Tooltips

Tooltips for Minecraft Forge 1.20.1 that read like an item card: a frame in the color of the item's rarity,
big numbers for damage and armor, socketed gems with what each one adds, every enchantment, a durability
line on the edge, and a side-by-side comparison of two items. Client only. MIT license.

*Español más abajo.*

## Controls

All keys can be changed in Options › Controls › Codex Tooltips. The on-screen hints show the key you set.

| Key (default) | What it does |
|---|---|
| Hold **Shift** + mouse wheel | Scroll a tooltip that doesn't fit on screen |
| Hold **Ctrl** | Compact view: name, rarity, big numbers and gems |
| **Alt** over an item | Store it; **Alt** over another item shows both side by side. Wheel over each one scrolls it |
| **Esc** | Leave the comparison (closing the inventory does too) |
| **Ctrl + Alt** | Show the original tooltip |

## What gets the Codex tooltip

- **Gear** (weapons, armor, tools, shields): always, with big numbers, gems and durability.
- **Other items**: every item; one that no data file lists uses its vanilla rarity (`allItems` in `config/codextooltips-client.toml`, on by default).
- Items from mods listed in `vanillaMods` keep the vanilla tooltip.
- If another mod draws an image in the tooltip (a backpack's contents, a map), that tooltip is left alone.

## Inventory slots

Slots are painted by the rarity of their item, and each rarity adds something to the one before it:

| frame | What the slot gets |
|---|---|
| 0 | Nothing, it looks vanilla |
| 1-2 | Background in the rarity color, stronger at the bottom |
| 3 | A 1 px frame |
| 4 | An outline around the item with a glow, a shine and sparkles |
| 5 | Corner pieces outside the slot |
| 6 | A star on top |

A rarity with `"prism": true` cycles through colors. Gear also shows its rank and a dot per gem socket.
In `config/codextooltips-client.toml`, under `[slots]`: `borders`, `gems` and `rank` (`ALL`, `GEAR` or `NONE`).

## Data for modpacks

Any resource pack or mod can add these files under `assets/<namespace>/codex/`. When two packs give the same
file, the one loaded last wins.

**rarities.json**: the rarities and how their frame looks. `frame` goes from 0 (plain) to 6: 4 adds a shine,
5 corner pieces, 6 a star on top. `"prism": true` makes the color cycle.

```json
{ "rarities": [ { "id": "mythic", "name": "rarity.mypack.mythic", "color": "#FF5555", "frame": 5 } ] }
```

Codex ships nine: common, uncommon, rare, epic, legendary, mythic, supreme, exotic, unique.

**items.json**: rarity, rank and category for each item. Each entry is `[rank × 10 or -1, rarity index, category index]`.

```json
{
  "rarities": ["common", "rare", "mythic"],
  "categories": ["category.mypack.food", "category.mypack.materials"],
  "items": {
    "minecraft:golden_apple": [31, 1, 0],
    "minecraft:nether_star": [52, 2, 1]
  }
}
```

The golden apple shows as *Food · Rank 3.1* in a rare frame.

**attributes.json**: an icon and color for attributes. `chip: true` shows the attribute as a chip under the name
(useful for elemental damage). Icons: fire, ice, lightning, poison, wind, darkness, light, star, rune, sword,
shield, heart, dot.

```json
{ "mymod:fire_damage": { "icon": "fire", "color": "#FF7A2A", "chip": true } }
```

## Fonts

The tooltip panels are drawn with Java2D at screen resolution (not at the Minecraft GUI scale), using the
**Silkscreen** and **Cinzel Black** TTF fonts and 12×12 SVG icons from `codex/icons.json`, then uploaded as a
texture. Both fonts are under the SIL Open Font License 1.1; their licenses are in `licenses/`. The size follows
the window height (1 design pixel = 1 screen pixel at 1080); `panelScale` in the config sets it by hand.

### Icons from SVG files

A value in `codex/icons.json` can point to an SVG file instead of a path: `"fire": "svg:icons/fire.svg"` loads
`assets/codextooltips/icons/fire.svg` (a resource pack can add or replace files there). Every filled `<path>` is
used and scaled to fit; the icon takes the color of its stat, not the file's.

### Abilities from other mods

Lines that describe an ability ("Unique Effect: …", "Active ability:", "Right-click to …", "Press R to …", set bonuses, passives) are
moved into their own box with a kind chip (active, passive, set, ability), the key or click that triggers it and the
cooldown below. Lines with the same translation key stem (`….tooltip1`, `….tooltip2`) stay in the same box. Works with the
English and Spanish texts.

### Color icons

The built-in icons are color pixel art in the style of the gems: `"fire": "png:icons/fire.png"` loads a vertical strip
of square frames (8 frames of 32×32), shown animated at 150 ms per frame and keeping its own colors. A one-frame PNG
works too. A plain path or an `svg:` value still gives a single-color icon.

## Integrations

- **Apotheosis** (optional): gear categories, affix rarity and socketed gems.

---

# Codex Tooltips (español)

Tooltips para Minecraft Forge 1.20.1 que se leen como la ficha de un ítem: marco del color de su rareza,
números grandes de daño y armadura, gemas engastadas con lo que suma cada una, todos los encantamientos,
una línea de durabilidad en el borde y la comparación de dos ítems lado a lado. Solo cliente. Licencia MIT.

## Controles

Todas las teclas se cambian en Opciones › Controles › Codex Tooltips. Los avisos en pantalla muestran la tecla que tengas puesta.

| Tecla (de fábrica) | Qué hace |
|---|---|
| Mantener **Shift** + rueda | Desplaza un tooltip que no entra en la pantalla |
| Mantener **Ctrl** | Vista mínima: nombre, rareza, números grandes y gemas |
| **Alt** sobre un ítem | Lo guarda; **Alt** sobre otro muestra los dos lado a lado. La rueda sobre cada uno lo desplaza |
| **Esc** | Sale de la comparación (cerrar el inventario también) |
| **Ctrl + Alt** | Muestra el tooltip original |

## Ranuras del inventario

Las ranuras se pintan según la rareza del ítem, y cada rareza suma algo a la anterior: fondo del color de la
rareza (frame 1-2), marco de 1 píxel (3), contorno del ítem con halo, brillo y destellos (4), esquinas afuera de
la ranura (5) y una estrella arriba (6). Común queda como en vanilla. El equipo muestra además su rango y un punto
por ranura de gema. Se configura en la sección `[slots]` de `config/codextooltips-client.toml`.

## Fuentes

Los paneles del tooltip se dibujan con Java2D a la resolución de la pantalla (no a la escala de la interfaz de
Minecraft), con las fuentes TTF **Silkscreen** y **Cinzel Black** y los íconos SVG de 12×12 de `codex/icons.json`,
y se suben como textura. Las dos fuentes tienen licencia SIL Open Font License 1.1; las licencias están en
`licenses/`. El tamaño sigue al alto de la ventana (a 1080, un píxel del diseño es un píxel de pantalla);
`panelScale` en la configuración lo fija a mano.

### Íconos desde archivos SVG

Un valor de `codex/icons.json` puede apuntar a un archivo SVG en vez de un path: `"fire": "svg:icons/fire.svg"`
carga `assets/codextooltips/icons/fire.svg` (un resource pack puede agregar o reemplazar archivos ahí). Se usan
todos los `<path>` rellenos, escalados para que entren; el ícono toma el color de su stat, no el del archivo.

### Habilidades de otros mods

Las líneas que describen una habilidad ("Efecto único: …", "Habilidad activa:", "Clic derecho para …", "Presiona R para …",
bonos de set, pasivas) pasan a su propio cuadro con la etiqueta del tipo (activa, pasiva, set, habilidad), la tecla o
el clic que la activa y la recarga abajo. Las líneas con la misma raíz de clave de idioma (`….tooltip1`, `….tooltip2`)
quedan en el mismo cuadro. Funciona con los textos en inglés y en español.

### Íconos a color

Los íconos que trae el mod son pixel art a color en el estilo de las gemas: `"fire": "png:icons/fire.png"` carga una
tira vertical de cuadros cuadrados (8 cuadros de 32×32), animada a 150 ms por cuadro y con sus propios colores. Un PNG
de un solo cuadro también sirve. Un path o un valor `svg:` sigue dando un ícono de un solo color.

## Datos para modpacks

Cualquier resource pack o mod puede poner `rarities.json`, `items.json` y `attributes.json` en
`assets/<namespace>/codex/`, con el formato de arriba. Si dos packs dan el mismo archivo, gana el último que se carga.
