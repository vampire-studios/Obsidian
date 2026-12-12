# Processing stations

A block can be a processing station by declaring `behaviour.processing`. The station type chooses its
input layout and speed, while the recipes and fuel list stay pack-defined. This keeps a furnace-like
station, a two-input mixer, and a hand-powered press on the same format.

## Smallest useful example

```json
{
  "type": "processor",
  "recipes": [
    {
      "id": "cobblestone_to_gravel",
      "input": "minecraft:cobblestone",
      "result": { "id": "minecraft:gravel", "count": 2 },
      "ticks": 160
    }
  ]
}
```

Put that object under a block's `behaviour.processing`. `processor` has one input, no fuel, and the
normal processing speed.

## Inputs, results and fuels

What a recipe takes, what it makes and what a station burns can all be written as briefly as vanilla's
own recipes allow:

| Written | Means |
| --- | --- |
| `"minecraft:cobblestone"` | One of that item. |
| `"#minecraft:planks"` | One of anything in that item tag. Inputs and fuels only. |
| `{ "id": "minecraft:cobblestone", "count": 4 }` | Several — vanilla's item stack, with `count` left out when it is 1. `"tag"` names a tag, and a `#` means a tag wherever it is written. `"item"` still loads in place of `"id"`. |

A recipe with a single ingredient can say so with `input` instead of a list in `inputs`, written any
of those ways:

```json
{ "id": "nuggets", "input": "minecraft:iron_ingot", "result": { "id": "minecraft:iron_nugget", "count": 9 } }
{ "id": "plate", "input": { "id": "minecraft:iron_ingot", "count": 2 }, "result": "examplepack:iron_plate" }
```

A recipe takes one or the other, not both.

A **result** is vanilla's own item stack, so it takes exactly what a vanilla recipe's result does — an
id on its own, or an object of `id`, `count` and `components`:

```json
"result": {
  "id": "minecraft:iron_sword",
  "components": { "minecraft:rarity": "epic", "minecraft:enchantment_glint_override": true }
}
```

It is read with vanilla's item codec when the recipe is used rather than when the pack loads, so a
component can name something a data pack registers, such as an enchantment. `result` was called `output`
before; `output`, and `item` in place of `id`, still load.

### Several results

A station with more than one output slot — `"output_slots"`, up to 4 — can make several things at once.
`results` lists them, each written like `result`, and each may add a `chance` for a byproduct that only
comes some of the time:

```json
{
  "type": "processor",
  "output_slots": 3,
  "recipes": [
    {
      "id": "sift_gravel",
      "input": { "id": "minecraft:gravel", "count": 2 },
      "results": [
        "minecraft:sand",
        { "id": "minecraft:flint", "chance": 0.5 },
        { "id": "minecraft:iron_nugget", "count": 2, "chance": 0.1 }
      ]
    }
  ]
}
```

`chance` is above 0 and at most 1, rolled on every craft. A recipe has at most as many results as the
station has output slots, and it writes `result` or `results`, not both.

A result goes onto a stack of the same item that has room for it, and otherwise into an empty output
slot. A craft only starts when **every** result would fit, chance or not, so a byproduct is never lost on
the craft that happens to roll it. The first result is the recipe's main one: the recipe book shows it,
and a choice button draws it.

A **fuel** is named the same way as an input, by item or by tag, with its own `ticks`,
`speed_multiplier` and `remainder` alongside. Written as just an id or a tag, it burns for 1600 ticks
at normal speed:

```json
"fuels": ["minecraft:charcoal", { "tag": "minecraft:logs_that_burn", "ticks": 300 }]
```

## Choosing a type

`type` names a **preset**: a starting point for what kind of station this is. A station answers two
questions — does it burn fuel, and does the player choose what it makes — and Obsidian ships a preset
for each answer:

| `type` | Inputs | Fuel | Picks | Use it for |
| --- | ---: | --- | --- | --- |
| `processor` | 1 | no | no | Works over time on nothing but time: a grinder, a press, a mill. |
| `furnace` | 1 | yes | no | Works over time on fuel. |
| `stonecutter` | 1 | no | yes | The player picks, and the station works the pick over time. |
| `bench` | 1 | no | yes, instantly | The player picks, and taking the result is what makes it. |
| `custom` | 2 | no | no | The default when `type` is left out. |

A bare name means one of these, in any case — `"FURNACE"` from an older pack is `"furnace"`. The older,
more specific names still load too, as presets of their own: `grinder`, `press` and `campfire` are
`processor`, `mixer` is `processor` with two inputs, and `blast_furnace` and `smoker` are `furnace`
with `"speed": 2`.

**A preset is a starting point, not a straitjacket.** Everything it sets can be written on the station:

```json
{ "type": "processor", "input_slots": 3, "speed": 2, "fuels": [{ "id": "minecraft:coal" }] }
```

| Field | What it overrides |
| --- | --- |
| `input_slots` | 1–4. More than one is how a station combines several materials into one thing. |
| `output_slots` | 1–4. More than one lets a recipe make [several results](#several-results). |
| `speed` | How fast this block works — below 1 is slower than normal. Any number provider. |
| `requires_fuel` | Turns fuel on or off. A non-empty `fuels` list turns it on by itself. |
| `recipe_selection` | Whether the player picks. |
| `selection_mode` | `STATION` or `ON_DEMAND`. See [below](#machine-or-bench-selection_mode). |

### Your own presets

A pack defines its own kinds of station in `processing/preset`, and names them by id. Every field is
optional; one left out comes from `parent`, so a preset only says how it differs:

```
obsidian_addons/ExamplePack/content/examplepack/processing/preset/alloy_furnace.json
```

```json
{ "parent": "obsidian:furnace", "input_slots": 3, "speed": { "type": "minecraft:uniform", "min": 0.8, "max": 1.2 } }
```

```json
"processing": { "type": "examplepack:alloy_furnace", "recipes": [...] }
```

Six blocks naming `examplepack:alloy_furnace` then change together when the preset does. Presets load
before blocks, so a station can name one from any pack; a `parent` chain that loops back on itself, or a
`type` naming no preset, is reported at load.

### How long a craft takes

Three numbers decide it, the same three a vanilla furnace uses — the recipe's `ticks`, because cook
time belongs to what is being made; the block's `speed`, because a blast furnace is faster than a
furnace; and the burning fuel's `speed_multiplier`, because some fuel burns hotter:

```
ticks ÷ (speed × speed_multiplier), rounded up, and never less than one tick
```

Each of the three can be written three ways, using vanilla's own number providers:

| Form | Example |
| --- | --- |
| A plain number | `"speed": 2` |
| A provider, written out | `"ticks": { "type": "minecraft:uniform", "min": 150, "max": 250 }` |
| The id of a provider a data pack registers | `"speed": "examplepack:hot_forge"` |

Every provider type vanilla registers works written out — `uniform`, `weighted_list`, `add`, `mul`,
`score`, `storage`, `conditional` and the rest. Whole numbers (`ticks`) also have `binomial`; numbers
with a fraction (`speed`, `speed_multiplier`) do not. A named provider lives in a data pack at
`data/<namespace>/context_int_provider/<name>.json` for `ticks`, or `context_float_provider` for the two
speeds, and one that no data pack registers falls back to the default — 200 ticks, or normal speed.

```json
"fuels": [{ "id": "minecraft:blaze_rod", "ticks": 2400, "speed_multiplier": 1.5 }]
```

They are sampled **once when each craft starts**, in the same loot context a furnace samples its fuel
in, and kept for that craft — so two crafts can differ, but no craft speeds up or slows down part-way.
A fuel's multiplier is read when that fuel is lit and holds for as long as it burns. The sampled length
is saved with the block, so reloading mid-craft does not sample it again. Because a provider's value is
only known when it is sampled, nothing checks its range at load: a rate of zero or less is treated as
normal speed, and a craft is kept between one tick and 320000.

Recipes match inputs by slot order. A recipe with fewer inputs than the station has slots leaves the
rest empty. Fuels are declared on the station, so packs can use charcoal, a custom fuel, or a
container-returning fuel without adding Java. The third and fourth input slots bring `INPUT_3` and
`INPUT_4` automation ports with them.

```json
{
  "type": "furnace",
  "recipes": [
    {
      "id": "raw_copper_to_copper",
      "input": "minecraft:raw_copper",
      "result": "minecraft:copper_ingot",
      "ticks": 200
    }
  ],
  "fuels": ["minecraft:charcoal"]
}
```

Each fuel entry supplies its declared number of working ticks. `remainder` is an
[item stack](./ItemStack.md) returned in the fuel slot — an empty bucket or bottle — when the fuel stack
contains exactly one item.

## Keeping the recipes out of the block

A `recipes` entry is one of two things, and they mix freely in one list:

```json
"recipes": [
  "examplepack:copper_grate",
  { "id": "one_off", "inputs": [...], "result": "..." }
]
```

* **A recipe, written out.** What stations have always taken.
* **The id of a recipe file**, one recipe per file, in `content/<namespace>/processing/recipe/`.

A station also runs every [data-pack recipe](#recipes-from-data-packs) that names it, so it may declare
no recipes of its own at all — just leave `recipes` out.

A recipe in its own file needs no `id` — the file names it, as `examplepack:copper_grate` — though one
that writes an `id` keeps it:

```
obsidian_addons/ExamplePack/content/examplepack/processing/recipe/copper_grate.json
```

```json
{ "input": "minecraft:copper_ingot", "result": "minecraft:copper_grate" }
```

Each name is expanded where it appears, so what a pack writes is the order the player sees, and two
stations can share recipes — a bench and a machine offering the same cuts differ only in
`selection_mode`. Recipe files load before blocks, exactly as block properties do, so a station can
name a recipe from any pack; a name that resolves to nothing is reported at load.

## Recipes from data packs

Station recipes are ordinary data-pack recipes, of the type `obsidian:processing`. Every recipe a block
declares is written into one at startup, and any data pack — the addon's own `data/`, a world's
`datapacks/`, another mod — can add more, for any station, without touching its block:

```
data/examplepack/recipe/copper_grate.json
```

```json
{
  "type": "obsidian:processing",
  "station": "examplepack:carving_bench",
  "input": "minecraft:copper_ingot",
  "result": { "id": "minecraft:copper_grate", "count": 4 },
  "order": 0
}
```

Everything else is written exactly as a recipe in a station's `recipes` is, with two fields of its own:

| Field | What it does |
| --- | --- |
| `station` | The station or stations the recipe belongs to: a block id, a list of them, or a `#` block tag. |
| `order` | Where it sits in a picking grid. Lower comes first; recipes without one come after every recipe with one, by id. A block's own recipes are given the order it declares them in. |

A recipe without an `id` is known by its file's id — `examplepack:copper_grate` above — which is the name a
`PROCESSING` objective and a saved pick refer to it by.

These load and reload the way every data-pack recipe does, so `/reload` with a pack added or removed changes
what each station offers without a restart. A recipe that does not fit a station it names — more inputs or
results than the station has slots, or a `chance` on a bench — is left out of that station and logged, as is
a second recipe reaching a station under a name the station already has.

Recipe tags — `"#examplepack:copper"` in `recipes` — are no longer read, and a station naming one fails to
load: a recipe names its station instead, which lets another pack extend a station it does not own without a
list anyone has to keep in step.

## Letting the player pick

Set `recipe_selection` — or start from the `stonecutter` or `bench` preset, which set it — and the
station stops choosing for itself: the screen shows the recipes the
material in its slots could become, and it runs the one the player picked. This is the stonecutter
shape — one material, many things to make of it — except that each recipe can ask for its own amount.

The grid follows the slots, exactly as a stonecutter's does. With the inputs empty it shows nothing;
put a material in and every recipe that takes it appears, whether or not there is yet enough of it.

```json
{
  "type": "stonecutter",
  "recipes": [
    {
      "id": "silver_chair",
      "input": { "id": "examplepack:silent_silver_fragment", "count": 4 },
      "result": "examplepack:silent_silver_chair",
      "ticks": 40
    },
    {
      "id": "silver_table",
      "input": { "id": "examplepack:silent_silver_fragment", "count": 6 },
      "result": "examplepack:silent_silver_table",
      "ticks": 40
    },
    {
      "id": "silver_lamp",
      "input": { "id": "examplepack:silent_silver_fragment", "count": 9 },
      "result": "examplepack:silent_silver_lamp",
      "ticks": 60
    }
  ]
}
```

Drop fragments in and all three appear. Each button draws what it makes, and hovering one names it and
gives its cost — grey when the slot holds enough, red when it does not. Clicking one picks it, and the
station makes that one until the player picks something else. Take the fragments back out and the grid
empties again.

A station that lets the player pick **waits to be told**. With nothing picked it stays idle rather than
starting on whichever recipe was declared first — otherwise dropping in fragments would immediately
build whatever happened to be at the top of the list. The pick is saved with the station, so a picked
station keeps making the same thing after a reload, and hoppers feeding it keep it running.

Nothing else changes: `ticks`, `experience`, fuel, sounds and automation all work as they do on any
other station, so a picked recipe can still take time and still burn fuel.

### Machine or bench: `selection_mode`

| Mode | What picking does | Feels like |
| --- | --- | --- |
| `STATION` (default) | Points the station at a recipe. It then makes it over `ticks`, again and again, stacking results in the output slots until the inputs run out or the outputs fill. | A machine you give a job to. |
| `ON_DEMAND` | Shows what that recipe would make in the result slot. Taking it is what spends the inputs and makes it — one craft per take. | A stonecutter. |

`ON_DEMAND` — which the `bench` preset sets — is the one to use for a furniture bench, where a full stack
of material should not silently become a full stack of chairs:

```json
{
  "type": "bench",
  "recipes": [ ... ]
}
```

Pick a recipe and its result appears on the right, exactly as a stonecutter shows the cut you chose.
It is a preview until you take it: the inputs are spent at that moment, and taking it again makes
another while the materials last. `ticks` is ignored — there is no work to time — and the progress
arrow is not drawn at all, since nothing is ever travelling along it. Experience is handed over with
each craft rather than banked.

Each craft plays a sound. `finished_sound` is it, the same field a station uses when a recipe
completes; a bench that declares none uses the stonecutter's own `ui.stonecutter.take_result`, so it is
never silent. `working_sound` is ignored, since a bench never works over time.

The preview lives in the menu, not in the station, which is what stops it from being free furniture:
it is never saved, never dropped when the block breaks, and no hopper can reach it. A hopper under a
bench therefore pulls nothing, and one feeding materials in works as usual. A craft also leaves whole
— you cannot take half a chair and pay for a whole one.

A bench does no work over time, so it cannot burn fuel — `ON_DEMAND` with a fuel-burning type or a
`fuels` list is rejected at load. It also needs `recipe_selection: true`, since picking is the whole
mechanism. And since taking the result is the craft, a bench has one output slot, and its results
cannot have a `chance`.

### Where the choices are drawn

A station with `recipe_selection` gets a stonecutter-shaped default layout — material on the left,
result on the right, choices down the middle — so the buttons have room without the pack positioning
anything. `gui.selection` moves or resizes the grid:

| Field | Default | Meaning |
| --- | ---: | --- |
| `x`, `y` | `52`, `14` | The grid's top-left corner, in panel pixels. |
| `columns` | `4` | Buttons across, 1–9. |
| `rows` | `3` | Buttons down, 1–6. |

The grid is drawn whenever a station lets the player pick, empty or not — a sunken panel in the
screen, so it is clear where the choices will appear before there is any material in the slots. Each
button is 16×18, so the default grid holds twelve at a time. A material with more recipes than that
scrolls rather than growing the panel: a scrollbar sits three pixels to the right of the grid, in a
recess of its own, draggable, and the wheel works over either. It too is always drawn, greyed out
when there is nothing below the grid, the way a stonecutter shows a scroller it cannot use. Changing
the material puts the grid back to the top.
Setting `gui.slots` yourself overrides the default layout as usual — leave room to the right of the
grid for the bar, which is 12 pixels wide and as tall as the grid.

A button is drawn in one of three states, so the pick is visible at a glance: picked, hovered, and
plain — in `colors.button_selected`, `colors.button_hovered` and `colors.button`, or the matching
[textures](./ScreenStyle.md#textures) when the screen has them. The scrollbar's thumb takes the picked colour.

## Experience

A recipe can bank experience in the station with `experience`. It is handed over when the output is
taken out, the way a furnace pays out on collection, so a station left running keeps what it earned
until someone empties it. Fractions add up: five crafts worth `0.2` pay one point.

```json
{ "id": "smelt", "input": "minecraft:raw_iron", "result": "minecraft:iron_ingot", "experience": 0.7 }
```

## Looking alive

A station that declares the `lit` block state property in `vanilla_properties` has it switched on
while it is working and off when it stops, so a pack's blockstate file can swap in a lit model
exactly like a furnace. Sound and particles are optional:

| Field | Default | What it does |
| --- | --- | --- |
| `working_sound` | none | Played every `sound_interval` ticks while working. Pack-supplied sound ids work. Ignored on an `ON_DEMAND` bench, which never works over time. |
| `finished_sound` | none | Played once each time a recipe completes. On an `ON_DEMAND` bench this is the craft sound, and it defaults to `minecraft:ui.stonecutter.take_result` rather than silence. |
| `sound_interval` | `60` | Ticks between working sounds, 1–1200. |
| `working_particle` | none | A simple particle emitted above the station, e.g. `minecraft:smoke`. |
| `keep_progress` | `false` | By default a stalled station unwinds its progress, so a half-done input cannot be carried between stations to skip the wait. Set it to keep progress instead. |

## Hoppers and redstone

Stations already expose inputs from above, output (and spent fuel containers) below, and fuel from
horizontal sides when they burn fuel. Unfueled stations accept inputs horizontally. These defaults
continue to apply when no automation settings are declared.

For a mixer with one input on each side and a lever-controlled pause, add these fields inside
`behaviour.processing`:

```json
{
  "redstone": "UNPOWERED",
  "automation": {
    "top": "NONE",
    "left": "INPUT_1",
    "right": "INPUT_2",
    "front": "NONE",
    "back": "NONE",
    "bottom": "OUTPUT"
  }
}
```

`redstone` accepts `IGNORE` (default), `POWERED` (run only with power), and `UNPOWERED` (power pauses
the station). A redstone pause preserves progress and stored fuel regardless of `keep_progress` and
turns off working effects. Hoppers continue moving items while paused.

Each automation face accepts `DEFAULT`, `NONE`, `INPUTS`, `INPUT_1`, `INPUT_2`, `INPUT_3`, `INPUT_4`,
`FUEL` or `OUTPUT`. `INPUT_2` needs two input slots, `INPUT_3` three and `INPUT_4` four; `FUEL` needs a
fueled station; `OUTPUT` is every output slot. `front` follows horizontal block facing,
with north as the fallback for a block without that property. Left/right are relative to that facing.
Set `automation.enabled` to `false` to close every side to hoppers without disabling the GUI.
Output slots reject insertion; inputs reject extraction; fuel ports allow removal of spent containers.

## Comparators

`comparator` chooses what a comparator beside the station reads:

| Mode | Reads |
| --- | --- |
| `PROGRESS` (default) | How far the current recipe has come. |
| `OUTPUT` | How full the output slots are, together — the way a comparator reads a chest. |
| `FUEL` | How much of the current fuel item is left. Needs a fuel-burning station. |

A bench does no work over time and never stores a result, so `PROGRESS` and `OUTPUT` both read zero on
one. Read the material going in instead, with a comparator on the hopper feeding it.

Display blocks (`behaviour.showcase`) always report how many of their slots hold something, so a
pedestal can open a door once the right item is on it.

## Recipe book

Every processing station has a vanilla recipe book button, unless `gui.recipe_book` turns it off.
Opening a station reveals its recipes; the book shows only recipes for that station, with search, pages, a craftable filter and
missing-ingredient ghost slots. Input quantities and output counts are displayed. Click to fill one
batch, click again to add a batch, or shift-click to fill as many batches as fit. Fuel is supplied
separately; its ghost slot shows the fuels that station accepts. The craftable filter checks ingredients,
not fuel, output space or redstone power.

On a station that lets the player pick, the book still fills the inputs but does **not** make the
pick: filling a recipe's ingredients from the book leaves the station idle until that recipe is chosen
in the grid.

An `ON_DEMAND` bench has **no recipe book at all** — no button, and nothing to unlock. Every recipe it
has is already on its screen, so a book would only say the same thing again. `gui.book_button` is
ignored on one.

A station that lets the player pick shows every recipe in its grid too, so it can drop the book the same
way with `"gui": { "recipe_book": false }` — no button, and no book entries for it. The example
`copper_mill` does.

Placement preserves ordered inputs and item counts. If displaced inputs cannot fit back into the
inventory, nothing moves. Output and fuel remain in their slots. The book shows the same
`obsidian:processing` recipes the station runs, data packs' included; no advancements are needed. The book's
open/filter preferences are shared between processing stations and are separate from vanilla furnaces.

## The screen

A station's screen is drawn from a **preset** — a named look — with whatever the station writes in `gui`
laid over it. The presets, colours, frames, textures, decorations and animations are the shared
[screen style](./ScreenStyle.md), which container blocks and crates use too.

What follows is the part that is a station's own: where its slots, arrow, gauge and recipe grid go.

### Where a station's parts go

`slots` needs one `{ "x", "y" }` per machine slot, in the station's own order: the inputs, then the
fuel slot when there is one, then the outputs. Two slots may not share a position, since one of them
would be unclickable.

Leave `slots`, `progress`, `fuel_gauge` and `book_button` out and they are placed to suit the station's
shape, each one separately — a pack can move just the arrow and keep the rest:

* **Inputs** sit left of the arrow: one or two in a row, three or four in a 2×2 grid. **Outputs** sit the
  same way to its right, and a lone output gets the large result slot.
* **Fuel** follows vanilla's furnace: the fuel slot under the inputs, the flame between them. Under a
  2×2 grid there is no room between, so the flame sits beside the fuel slot instead.
* A station the player **picks** on gives the middle to the choices, like a stonecutter: inputs on the
  left, outputs on the right with the arrow under them, and the book button in the top-right corner.

For one input and one output that is vanilla's own furnace: input `(56,17)`, fuel `(56,53)`, flame
`(56,36)`, arrow `(79,34)`, output `(116,35)`. The book button sits at `(8,52)` through `(28,70)`. Keep
custom slots clear of it and of the player inventory, which begins at `y=84`. The panel is `176×166`
pixels, and everything placed on it — slots, the arrow and flame, the book button, captions, and the
selection grid with its scrollbar — has to fit inside it.

### Selection feedback and labels

Selected recipes have corner markers that remain visible over their icons. Hovering a selected recipe
uses `button_selected_hovered`; insufficient materials add a small exclamation mark. Those recipes remain
selectable and keep their tooltips.

Either marker can be turned off — `"selection_markers": false` and `"cost_marker": false` — for a screen
whose buttons say it themselves. A `button_selected` sprite already removes the corner markers, so
`obsidian:vanilla`, which uses the stonecutter's own buttons, never draws them:

```json
"gui": { "selection_markers": false }
```

With `show_labels: true`, captions try the space above, below, right and left of their slot groups.
They avoid slot wells, the selection grid, indicators, the recipe-book button, headings and other captions.
A caption with no free space is omitted. Custom layouts can place it explicitly:

```json
"gui": { "show_labels": true, "labels": { "fuel": { "x": 75, "y": 57 } } }
```

Explicit positions are measured from the panel's top-left and take precedence over automatic placement.
Keep them clear of controls; set one to `null` to restore automatic placement.

## Validation rules

The loader rejects a `type` naming no preset, `input_slots` or `output_slots` outside 1–4, duplicate
recipe or fuel ids, a station that burns fuel with no `fuels`, recipes with more inputs or results than
the station has slots for, a recipe writing both `input` and `inputs` or both `result` and `results`,
an input or fuel naming both an item and a tag or neither, a result naming no item, with a count
outside 1–99 or a `chance` outside above-0-to-1, malformed colours, a screen `preset` that names nothing or whose parents loop, a
`title` longer than 128 characters, a `size` outside 176–512 by 100–512, an `inventory` with no room for the
player's slots, an `animation` naming no such style or timed outside its limits, slot positions that are the
wrong number for the station, sit on top of
each other or leave the panel, an arrow, flame, book button or caption outside the panel, and `FUEL` comparators on stations
that do not burn anything. A result whose components cannot be read is reported once, when it is first
used. A block may use processing or showcase behaviour, but not both at once; a normal container cannot
be combined with either one.

For picking, it also rejects `selection_mode: ON_DEMAND` without `recipe_selection: true`, a bench
that burns fuel — whether from a fuel-burning type or a `fuels` list — a bench with more than one
output slot or a result with a `chance`, an unknown `selection_mode`,
and a `gui.selection` grid outside 1–9 columns, 1–6 rows, or one that, with its scrollbar, does not fit in the panel.
