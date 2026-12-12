# Screen styles

Every screen Obsidian draws itself takes the same style: a [processing station](./ProcessingStations.md),
a [container block](./Blocks.md#a-containers-own-look), a [crate menu](./CustomMenu.md) and a
[pack-defined screen](./Guis.md). Each writes it under its own `gui`, and what a screen leaves out comes
from the **preset** it names.

Fields about work in progress or picking a recipe — `progress`, `fuel_gauge`, `selection`, `book_button`,
`recipe_book` — only mean anything on a station; other screens ignore them.

## Presets

| `preset` | Look |
| --- | --- |
| `obsidian:vanilla` (default) | The Java inventory: a light grey `JAVA_CLASSIC` panel with sunken slots, a large slot for a lone output, the stonecutter's own recipe buttons and scrollbar, and the arrow and flame drawn in the same greys. |
| `obsidian:ore_ui` | A dark `CLIPPED` panel with recessed slots. |
| `obsidian:modern` | `ore_ui` in cooler greys with a blue accent. |
| `obsidian:dark` | `modern`, darker. |
| `obsidian:minimal` | `dark` with the `MINIMAL` frame and no large result slot. |
| `obsidian:light` | `CLIPPED` in light greys with a blue accent. |
| `obsidian:flat` | `FLAT` rectangles in lighter colours, with no large result slot. What `"style": "CUSTOM"` used to be. |
| `obsidian:high_contrast` | `FLAT`, black and white. |

A bare name means one of Obsidian's own, so `"preset": "flat"` works too. The older `style` still loads:
`VANILLA` is `obsidian:vanilla` and `CUSTOM` is `obsidian:flat`. Every part is drawn in the look's colours
unless the screen gives it a [texture](#textures), and the recipe book works with any look.

## Fields

Every field is optional, and colours are `#RRGGBB` or `#AARRGGBB`. The finished style is sent to the
client as the menu opens, so it reaches the screen even for a player whose client has no definition for
the block, item or crate that opened it.

```json
"gui": {
  "preset": "flat",
  "title": "Ashworks Kiln",
  "show_labels": true,
  "colors": { "panel": "#2A1F1B", "progress_fill": "#E08A3C", "fuel": "#E6AA52" },
  "progress": { "x": 90, "y": 35, "width": 25, "height": 7 },
  "fuel_gauge": { "x": 30, "y": 56, "width": 4, "height": 16 },
  "slots": [{ "x": 38, "y": 30 }, { "x": 38, "y": 56 }, { "x": 124, "y": 30 }]
}
```

| Field | Default | What it does |
| --- | --- | --- |
| `preset` | `obsidian:vanilla` | The look every field below is laid over. See [Screen presets](#screen-presets). |
| `title` | the block's name | Heading drawn on the screen. A [name](./Names.md): `"<gold>Ashworks Kiln"` with inline colour tags, or the object form with `translations` for several languages. At most 128 characters. |
| `show_labels` | `false` | Draws "Inputs", "Result" and "Fuel" near their actual slot groups, where space permits. |
| `text_shadow` | `false` | Draws the heading and captions with a shadow, which suits light text on a dark panel. |
| `frame` | `JAVA_CLASSIC` | Shared shape for panels, slots, recesses and buttons. See [Frames](#frames) for all styles. |
| `frames.panel` / `.slot` / `.button` | inherit `frame` | Independent frames for the panel, slot wells and recesses, and recipe buttons and scrollbar thumb. |
| `slot_styles` | shared slot styling | Overrides for `input`, `fuel`, `output` and `inventory` slots. See [Slot styles](#slot-styles). |
| `labels.inputs` / `.result` / `.fuel` | automatic | Optional absolute `{ "x", "y" }` caption positions; requires `show_labels`. |
| `selection_markers` | `true` | Draws corner markers over the picked recipe's icon. A `button_selected` sprite removes them by itself. |
| `cost_marker` | `true` | Marks a recipe there is too little material for with an exclamation mark. |
| `large_result` | `true` | Draws a lone output in the large result slot. |
| `colors.border` / `.panel_edge` / `.panel` | `#000000` / `#555555` / `#C6C6C6` | The panel's outer edge, the ring inside it (its shadow, on `JAVA_CLASSIC`), and the panel. |
| `colors.slot_border` / `.slot_edge` / `.slot` | `#373737` / `#FFFFFF` / `#8B8B8B` | Every slot, and the recess behind the recipe grid and its scrollbar. On `JAVA_CLASSIC`, `slot_edge` is also the panel's light edge, unless `panel_highlight` is set. |
| `colors.panel_highlight` | `slot_edge` | The light top-left edge of a `JAVA_CLASSIC` panel and its raised buttons. |
| `colors.text` / `.text_secondary` | `#404040` / `#404040` | The heading and captions, and the inventory caption. |
| `colors.button` / `.button_hovered` / `.button_selected` | `#C6C6C6` / `#FFFFFF` / `#8B8B8B` | A recipe button plain, under the cursor, and picked. |
| `colors.button_selected_hovered` | selected colour, lighter | Fill when a selected recipe is hovered. A selected colour already close to white turns darker instead, so hovering always shows. |
| `colors.selection_outline` | `colors.text` | Selection corner markers, drawn over the recipe icon; lighter on hover, or darker when already close to white. |
| `colors.button_unavailable` | blend of button and slot | Idle button fill when there are insufficient materials; selection and hover take precedence. |
| `colors.cost_available` / `.cost_unavailable` | `#AAAAAA` / `#FF5555` | Tooltip cost colours; the latter also colours the missing-material marker. |
| `colors.progress_track` / `.progress_fill` | `#8B8B8B` / `#FFFFFF` | The arrow's shape, and the part of it that has filled. |
| `colors.fuel_track` / `.fuel` | `#8B8B8B` / `#E6AA52` | The flame's shape, and the part of it still burning. |
| `textures` | none | A sprite for any part, drawn instead of its colours. See [Textures](#textures). |
| `progress` | suits the layout, `24×16` | Arrow/bar position and size. Not drawn on an `ON_DEMAND` bench, which has no work in flight. |
| `fuel_gauge` | beside the fuel slot, `14×14` | Flame/gauge position and size. |
| `slots` | suits the layout | Where the machine slots sit, in slot order. |
| `size` | `176×166`, or a container's rows | The panel's own size, `{ "width", "height" }`. 176–512 wide, 100–512 tall. |
| `inventory` | `8`, `height - 82` | Where the player's three rows and hotbar start, for a panel with room to move them. |
| `animation` | see [Reveal animations](#reveal-animations) | How the screen opens, and how a crate animates rewards arriving. |
| `decorations` | none | Text and sprites drawn on the panel. See [Decorations](#decorations). |
| `book_button` | suits the layout | Top-left of the `20×18` recipe-book button, movable for custom layouts. |
| `recipe_book` | `true` | Whether the station has a recipe book at all. See [Recipe book](./ProcessingStations.md#recipe-book). |
| `selection` | `(52,14)`, `4×3` | The grid of pickable recipes. Drawn only with `recipe_selection`. See [Where the choices are drawn](./ProcessingStations.md#where-the-choices-are-drawn). |

### Panel size

A screen is vanilla's `176×166`, and a container block's is as tall as its rows need. `size` asks for
another, and `inventory` moves the player's own slots to suit it:

```json
"gui": {
  "size": { "width": 176, "height": 200 },
  "inventory": { "x": 8, "y": 118 }
}
```

The player's three rows and hotbar are `162×76` together and have to fit inside the panel; everything
else placed — slots, the arrow and gauge, the book button, captions, the selection grid — is checked
against the size you asked for rather than against 176×166. Left out, `inventory` sits 82 pixels up from
the bottom, where vanilla puts it, and the inventory caption stays 94 up.

Width starts at 176 because nine columns of inventory need it, and both sides stop at 512: a panel
taller than the window at the player's GUI scale is cut off, and Obsidian cannot know their scale.

### Reveal animations

`animation` is what a [crate](./CustomMenu.md#revealing-the-rewards) uses while its rewards arrive. The
server decides, places and paces every reward; these only say how the screen draws that.

| Field | Default | Meaning |
| --- | --- | --- |
| `open` | `NONE` | How the whole panel arrives: `GROW` grows into place, `SLIDE` slides down from above. Works on every screen, not just crates. |
| `open_millis` | `180` | How long the opening takes, 0–5000. |
| `open_sound` | — | Played once for the player who opened the screen. |
| `waiting` | `CYCLE` | A slot whose reward has not landed: `CYCLE` shows the pool's items, dimmed; `PULSE` breathes a dim square; `HIDDEN` shows nothing. |
| `landing` | `BOUNCE` | How a reward arrives: `BOUNCE` lands large and settles, `DROP` falls in from above, `SPIN` spins as it shrinks into place, `FLASH` appears under a fading flash, `NONE` simply appears. |
| `landing_millis` | `280` | How long one landing takes, 0–5000. |
| `cycle_millis` | `80` | How long each item shows while cycling, 10–2000. Also paces `PULSE`. |
| `ring` | `true` | A ring in `colors.progress_fill` spreading out of the slot as a reward lands. |

```json
"gui": { "animation": { "waiting": "CYCLE", "landing": "SPIN", "landing_millis": 400, "ring": false } }
```

Names may be written in capitals or lower case. What the cycling shows is the pool's item list, sent when
the menu opens — it is never a preview of what the player will get.

A reward's **rarity** shows in its landing without any configuration: an uncommon, rare or epic item rings
in its own colour and lingers a little longer than a common one.

### Decorations

`decorations` draws text and sprites on the panel — a banner, a caption, a label beside a row of slots.
They sit over the panel and under the items, in the order they are written:

```json
"gui": {
  "decorations": [
    { "type": "TEXT", "x": 88, "y": 6, "centered": true, "text": "<gold>Rewards" },
    { "type": "SPRITE", "x": 8, "y": 20, "width": 16, "height": 16, "sprite": "examplepack:station/rune",
      "tooltip": "Carved before the first firing." }
  ]
}
```

| Field | Default | Meaning |
| --- | --- | --- |
| `type` | `TEXT` | `TEXT` for a line of text, `SPRITE` for a GUI sprite. |
| `x`, `y` | `0`, `0` | Where it goes, in panel pixels. |
| `text` | — | `TEXT` only: a [name](./Names.md), so `<gold>` and translations work. |
| `sprite` | — | `SPRITE` only: the GUI sprite to draw. Reported in the log if no pack provides it. |
| `width`, `height` | `16` | `SPRITE` only. Text measures itself. |
| `centered` | `false` | `TEXT` only: treat `x` as the middle of the text rather than its left edge. |
| `color` | `colors.text` | `TEXT` only. |
| `shadow` | `text_shadow` | `TEXT` only. |
| `tooltip` | — | Shown while the cursor is over the decoration, text or sprite. |

### Frames

`frame` is the shape every part without a texture is drawn in, in the screen's colours:

| `frame` | Draws |
| --- | --- |
| `CLIPPED` | A dark outer ring, a lighter ring inside it and a flat middle, with clipped corners. Buttons stand up with a light top-left and a dark bottom-right edge. |
| `JAVA_CLASSIC` | The Java inventory: a `border` outline, a light top-left edge in `panel_highlight` (or `slot_edge`) and a shadowed bottom-right one in `panel_edge`, and slots sunk in, dark along the top and left in `slot_border`. Buttons stand up in the same light and shadow. |
| `FLAT` | A border and a flat fill, with flat buttons. |
| `MINIMAL` | Only the fills: no borders, rings or edges at all. |
| `OUTLINED` | A single-pixel outline with a flat interior. |
| `BEVELED` | Shaded edges: raised panels and buttons, recessed slot wells and grid recesses. The bevel narrows to one pixel on small controls. |
| `DOUBLE_BORDER` | An outer outline and an inner outline, separated by a one-pixel gap in the fill colour. Controls whose shorter side is 20 pixels or less use a single outline to preserve space for icons. |
| `CHAMFERED` | A thin outline with diagonal corner cuts: two pixels on small controls, six on larger parts. `CUT_CORNERS` is an alias. |
| `PIXEL_ROUNDED` | A thin outline with stepped, rounded corners: a four-pixel radius on small controls, eight on larger parts, reduced further for tiny parts. |

A frame is written in capitals or lower case. The older `"bevel": true` still loads as `CLIPPED`, and
`"bevel": false` as `FLAT`.

The legacy `bevel` boolean keeps its original meaning; select `"frame": "BEVELED"` for the new shaded
style. New frames use the existing colours and slot-role overrides, and do not change slot positions or
hitboxes. Their transparent corner pixels reveal what is behind the part. Textures still take precedence.

Mix frames without changing the layout:

```json
"gui": {
  "preset": "ore_ui",
  "frames": { "panel": "CHAMFERED", "slot": "BEVELED", "button": "OUTLINED" }
}
```

An omitted frame override inherits `frame`. Set an inherited override to `null` to return that part
to the shared frame. Textured parts use their sprites instead of procedural frames. The slot frame also
controls the recipe-grid and scrollbar recesses; the button frame also controls the scrollbar thumb.
These button settings style the station's recipe grid, not the separate vanilla recipe-book widgets.

### Slot styles

Use `slot_styles.input`, `.fuel`, `.output` and `.inventory` to distinguish slot roles without moving
them. `inventory` includes the player's hotbar, and `contents` is a container screen's or crate's own
slots, which a station has none of. Each role accepts:

| Field | Fallback | Purpose |
| --- | --- | --- |
| `border`, `edge`, `fill` | `colors.slot_border`, `.slot_edge`, `.slot` | Procedural slot colours. |
| `texture` | shared slot sprite | Background for this role, at its normal or enlarged size. |
| `large_texture` | role `texture`, then shared `textures.large_slot`, then `textures.slot` | Background for a lone enlarged output. |
| `empty_icon` | none | A 16×16 GUI sprite inside an empty slot; hidden when the slot holds an item. |

```json
"gui": {
  "slot_styles": {
    "input": { "fill": "#28343C" },
    "fuel": { "fill": "#3A2B23", "border": "#A66A35" },
    "output": { "border": "#E6AA52", "edge": "#F8D28B" },
    "inventory": { "fill": "#242629" }
  }
}
```

Role colours do not recolour a supplied background sprite. Empty icons draw over either kind of
background. Colours and sprites inherit individually, including through preset parents.

### Screen presets

A pack's own look lives in `screen/style`, holding any of the `gui` fields above — usually
`colors`, `frame` and `textures` — and a `parent` for the rest. Objects merge field by field, so a preset,
or a station, that sets one colour keeps all the others:

```
obsidian_addons/ExamplePack/content/examplepack/screen/style/ember.json
```

```json
{ "parent": "obsidian:vanilla", "colors": { "panel": "#2A1F1B", "progress_fill": "#E08A3C" } }
```

```json
"gui": { "preset": "examplepack:ember" }
```

The defaults above are `obsidian:vanilla`'s. A preset without a `parent` does not start from it, but from the
dark greys and `CLIPPED` frame of `obsidian:ore_ui` — so name `obsidian:vanilla` as its parent to build on the
default look. Presets load before
blocks, so a station can name one from any pack; a `preset` naming nothing, or parents that loop back on
themselves, is reported at load. Only the finished look travels to the client, so a server's presets
reach players who do not have its pack.

### Textures

Any part can be drawn from a GUI sprite instead of its colours: `textures.panel`, `slot`, `large_slot`,
`recess` (behind the recipe grid and scrollbar), `progress` and `progress_empty`, `fuel` and `fuel_empty`,
`button`, `button_hovered` and `button_selected`, and `scroller` and `scroller_disabled`. A part without
one is drawn in colours as usual; `button_hovered`, `button_selected` and `scroller_disabled` fall back to
their plain sprite.

`textures.button_selected_hovered` supplies the combined selected-and-hovered state, falling back to
the selected sprite, then the hovered sprite, then the plain one. `textures.button_unavailable` supplies
the insufficient-material state when the button is neither selected nor hovered. The selection corners
are left out when a selected sprite was drawn, and the missing-material marker when `button_unavailable`
was, since the sprite already shows that state; over a plain `button` sprite, both are still drawn — unless
`selection_markers` or `cost_marker` turns them off.

`obsidian:vanilla` draws its recipe buttons and scrollbar thumb with the stonecutter's own sprites, so on it
the button colours only apply once those are cleared:

```json
"textures": { "button": null, "button_hovered": null, "button_selected": null, "scroller": null, "scroller_disabled": null }
```

```json
"gui": {
  "textures": {
    "panel": "examplepack:station/panel",
    "slot": "examplepack:station/slot",
    "progress": "examplepack:station/arrow",
    "progress_empty": "examplepack:station/arrow_empty"
  }
}
```

A sprite id names `assets/<namespace>/textures/gui/sprites/<path>.png`, shipped in the addon like any other
asset. It is drawn at the part's full size, and the sprite's own `.mcmeta` decides how it fills that size.
A panel or slot that should keep its corners at any size is nine-sliced:

```json
{ "gui": { "scaling": { "type": "nine_slice", "width": 176, "height": 166, "border": 4 } } }
```

`progress` and `fuel` are drawn whole and cut to how far they have come — the arrow from the left, the
flame from the bottom — over `progress_empty` and `fuel_empty`. Without those, the empty part is the filled
sprite again, in `colors.progress_track` or `colors.fuel_track`, which gives the right outline for a sprite
with a transparent background. Vanilla's own furnace sprites have the panel's grey painted in behind them,
so they only suit a panel of exactly that grey.

A sprite no resource pack provides draws as the missing texture, and is named once in the log when a screen
using it first opens.

