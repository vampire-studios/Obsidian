# HUDs

Bars, text and icons drawn over the game, each reading a live value.

## Where it goes

```
obsidian_addons/ExamplePack/content/examplepack/client/hud/mana.json
```

Each file is one group of elements that share an anchor. A pack may have several.

## Example

```json
{
  "anchor": "bottom",
  "x": 10,
  "y": -58,
  "elements": [
    { "type": "icon", "item": "minecraft:lapis_lazuli", "x": -18, "y": -6 },
    { "type": "bar", "value": "counter:examplepack:mana", "max": 100,
      "width": 81, "height": 5, "color": "#3A7BFF", "background": "#80000000", "border": "#FF000000" },
    { "type": "text", "text": "{value} / {max}", "value": "counter:examplepack:mana", "max": 100,
      "x": 40, "y": -10, "align": "center", "color": "#9FC2FF" }
  ]
}
```

A mana bar above the right half of the hotbar, with an icon to its left and a readout above it.

## The group

| Field | Default | Meaning |
| --- | --- | --- |
| `anchor` | `top_left` | Where the group hangs from: `top_left`, `top`, `top_right`, `left`, `center`, `right`, `bottom_left`, `bottom`, `bottom_right`. |
| `x`, `y` | `0` | Offset from the anchor, in GUI pixels. Negative moves left and up — which is what a group on a far edge needs. |
| `visible_when` | always | Hides the whole group unless a [check](#visible_when) holds. |
| `elements` | — | What to draw. |

The anchor is a point, not a box: `bottom` is the middle of the bottom edge, and elements are placed
from there. The screen is measured in GUI pixels, so a HUD scales with the player's GUI scale like
vanilla's does.

## Elements

Every element has a `type`, and an `x` and `y` inside the group.

### `bar`

| Field | Default | Meaning |
| --- | --- | --- |
| `value` | — | What fills it. A [value source](#value-sources). |
| `max` | `1` | What counts as full: a number, or another value source such as `"max_health"`. |
| `width`, `height` | `81`, `5` | |
| `color` | `#FFFFFF` | The filled part. |
| `background` | `#80000000` | The empty part. |
| `border` | none | A one-pixel outline in this colour. |
| `direction` | `right` | Which way it fills: `right`, `left`, `up` or `down`. |

### `text`

| Field | Default | Meaning |
| --- | --- | --- |
| `text` | — | The words. `{value}`, `{max}` and `{percent}` are filled in from `value` and `max`. |
| `value`, `max` | — | Needed only if the text uses a placeholder. |
| `color` | `#FFFFFF` | |
| `shadow` | `true` | |
| `align` | `left` | `left`, `center` or `right`, measured from the element's `x`. |

Text is plain: formatting tags such as `<gold>` are not read here, and the whole line takes `color`.
Whole numbers are shown without a decimal point, others to one place.

### `icon`

One of three things, tried in this order:

| Field | Draws |
| --- | --- |
| `item` | An item, at its usual 16×16. |
| `sprite` | A sprite from the GUI atlas — `examplepack:hud/mana` is `assets/examplepack/textures/gui/sprites/hud/mana.png`. Stretched to `width` × `height`. |
| `texture` | A texture file by its full path — `examplepack:textures/hud/mana.png`. Drawn whole at `width` × `height`. |

### Colours

`#RRGGBB`, or `#AARRGGBB` to set the opacity. Six digits are fully opaque.

## Value sources

| Source | Reads |
| --- | --- |
| `counter:<name>`, `flag:<name>` | One of the player's own [flags or counters](./PlayerState.md). |
| `health`, `max_health`, `absorption` | Half-hearts. |
| `food`, `saturation` | |
| `armor` | Armor points. |
| `air`, `max_air` | Breath, in ticks. |
| `experience_level`, `experience_progress` | The level, and progress to the next as 0–1. |
| `held_durability`, `held_max_durability` | Durability left on the main-hand item, and its total. Zero for an item without any. |
| `attribute:<id>` | One of the player's attributes. Only those the game sends to clients. |
| `effect:<id>` | Ticks left on a status effect, `0` when absent, `1` for one that never ends. |
| `cooldown:<item id>` | An item's use cooldown, from `1` just used down to `0` ready. |
| a number | Itself. |

A source that cannot be read is zero, which draws as an empty bar.

## `visible_when`

On a group or on a single element.

```json
{ "visible_when": { "value": "counter:examplepack:mana", "min": 1 } }
```

| Key | Meaning |
| --- | --- |
| `value` | A [value source](#value-sources). |
| `min`, `max` | Inclusive bounds. Either may be left out. |
| `equals` | One exact value, instead of a range. |

With no bound at all it passes when the value is anything but zero — so
`{ "value": "flag:examplepack:has_wand" }` reads "while the flag is set".

## What a HUD cannot do

* It is display only. Nothing on it can be clicked; for that, open a [screen](./Guis.md).
* It reads the client's copy of the player. Counters arrive from the server a moment after they change.
* It is hidden for spectators.

## See also

* [Player State](./PlayerState.md) — the counters a HUD usually shows.
* [Screens](./Guis.md) — interactive UI.
* [World Events](./WorldEvents.md#objective-tracker) — the built-in objective tracker.
