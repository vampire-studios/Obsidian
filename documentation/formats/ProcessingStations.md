# Processing stations

A block can be a processing station by declaring `behaviour.processing`. The station type chooses its
input layout and speed, while the recipes and fuel list stay pack-defined. This keeps a furnace-like
station, a two-input mixer, and a hand-powered press on the same format.

## Smallest useful example

```json
{
  "type": "GRINDER",
  "recipes": [
    {
      "id": "cobblestone_to_gravel",
      "inputs": [{ "item": "minecraft:cobblestone" }],
      "output": { "item": "minecraft:gravel", "count": 2 },
      "ticks": 160
    }
  ]
}
```

Put that object under a block's `behaviour.processing`. `GRINDER` has one input, no fuel, and the
normal processing speed.

## Choosing a type

| Type | Inputs | Fuel | Speed | Use it for |
| --- | ---: | --- | ---: | --- |
| `CUSTOM` | 2 by default | optional | 1× | General processing. Override its input count, speed, and fuel policy. |
| `FURNACE` | 1 | required | 1× | A normal heat-based station. |
| `BLAST_FURNACE` | 1 | required | 2× | Faster ore or heavy-material processing. |
| `SMOKER` | 1 | required | 2× | Faster food processing. |
| `CAMPFIRE` | 1 | no | 1× | Slow ambient or ritual-like processing. |
| `MIXER` | 2 | no | 1× | Combining two ordered ingredients. |
| `GRINDER` | 1 | no | 1× | Crushing, milling, or splitting one ingredient. |
| `PRESS` | 1 | no | 1× | Shaping or stamping one ingredient. |

Recipes match inputs by slot order. A recipe with one input leaves the other `CUSTOM` or `MIXER`
slot empty. Fuel types are declared on the station, so packs can use charcoal, a custom fuel, or a
container-returning fuel without adding Java.

`CUSTOM` accepts three optional fields: `input_slots` from 1 to 2, `speed` from 1 to 8, and
`requires_fuel`. A non-empty `fuels` list also enables fuel. This is the choice for a station whose
topology or pacing does not fit one of the named profiles.

```json
{
  "type": "FURNACE",
  "recipes": [
    {
      "id": "raw_copper_to_copper",
      "inputs": [{ "item": "minecraft:raw_copper" }],
      "output": { "item": "minecraft:copper_ingot" },
      "ticks": 200
    }
  ],
  "fuels": [
    { "item": "minecraft:charcoal", "ticks": 1600 }
  ]
}
```

Each fuel entry supplies its declared number of working ticks. `remainder` can return an empty
bucket or bottle when the fuel stack contains exactly one item.

## Experience

A recipe can bank experience in the station with `experience`. It is handed over when the output is
taken out, the way a furnace pays out on collection, so a station left running keeps what it earned
until someone empties it. Fractions add up: five crafts worth `0.2` pay one point.

```json
{ "id": "smelt", "inputs": [{ "item": "minecraft:raw_iron" }], "output": { "item": "minecraft:iron_ingot" }, "experience": 0.7 }
```

## Looking alive

A station that declares the `lit` block state property in `vanilla_properties` has it switched on
while it is working and off when it stops, so a pack's blockstate file can swap in a lit model
exactly like a furnace. Sound and particles are optional:

| Field | Default | What it does |
| --- | --- | --- |
| `working_sound` | none | Played every `sound_interval` ticks while working. Pack-supplied sound ids work. |
| `finished_sound` | none | Played once each time a recipe completes. |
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

Each automation face accepts `DEFAULT`, `NONE`, `INPUTS`, `INPUT_1`, `INPUT_2`, `FUEL` or `OUTPUT`.
`INPUT_2` needs two input slots; `FUEL` needs a fueled station. `front` follows horizontal block facing,
with north as the fallback for a block without that property. Left/right are relative to that facing.
Set `automation.enabled` to `false` to close every side to hoppers without disabling the GUI.
Output slots reject insertion; inputs reject extraction; fuel ports allow removal of spent containers.

## Comparators

`comparator` chooses what a comparator beside the station reads:

| Mode | Reads |
| --- | --- |
| `PROGRESS` (default) | How far the current recipe has come. |
| `OUTPUT` | How full the output slot is. |
| `FUEL` | How much of the current fuel item is left. Needs a fuel-burning station. |

Display blocks (`behaviour.showcase`) always report how many of their slots hold something, so a
pedestal can open a door once the right item is on it.

## The screen

`gui` styles the station's screen. Every field is optional, and colours are `#RRGGBB` or
`#AARRGGBB`. The station's settings are sent to the client as its menu opens, so they reach the screen
even for a station the client has no definition for.

```json
"gui": {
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
| `title` | the block's name | Heading drawn on the screen. |
| `show_labels` | `true` | Draws the "Inputs", "Result" and "Fuel" captions. |
| `colors.border` / `.panel` | `#CBC9C2` / `#333D42` | The outer edge and the panel inside it. |
| `colors.slot_border` / `.slot` | `#121A1F` / `#677379` | Every slot's outline and fill. |
| `colors.text` | `#FFFFFF` | Captions and both titles. |
| `colors.progress_track` / `.progress_fill` | `#182226` / `#72CDB2` | The progress bar, which fills eastward. |
| `colors.fuel` | `#E6AA52` | The fuel gauge, which fills upward. |
| `progress`, `fuel_gauge` | see above | Where each bar sits and how big it is. |
| `slots` | the default row | Where the machine slots sit, in slot order. |

`slots` needs one `{ "x", "y" }` per machine slot, in the station's own order: the inputs, then the
fuel slot when there is one, then the output. Two slots may not share a position, since one of them
would be unclickable. Leave it out for the default arrangement — inputs in a row at the top, the fuel
slot beneath the first of them, the output off to the right.

## Validation rules

The loader rejects unknown types, duplicate recipe or fuel ids, missing fuel for a fuel-powered type,
fuel on a non-fuel named type, recipes with too many inputs, invalid item/tag ingredients, malformed
colours, slot positions that are the wrong number for the station or sit on top of each other, `FUEL`
comparators on stations that do not burn anything, and counts or times outside their supported ranges. A block may use processing or showcase behaviour, but not
both at once; a normal container cannot be combined with either one.
