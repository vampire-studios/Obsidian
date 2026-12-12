# Processing stations example

This hand-authored pack demonstrates the processing and display formats with vanilla items and
models. Copy the directory into the game's `obsidian_addons/` folder, then reload or relaunch the
game.

The pack contains:

* `grinder` — the `processor` preset: one input, no fuel. Its second recipe takes anything in
  `#minecraft:logs`, to show a tag as an input.
* `mixer` — `processor` with `"input_slots": 2`.
* `furnace` — the `furnace` preset, burning charcoal or anything in `#minecraft:logs_that_burn`.
* `press` — `processor` with `"speed": 3`.
* `sifter` — `processor` with `"output_slots": 3`: gravel always gives sand, and sometimes flint and
  iron nuggets too, by `chance`.
* `assembler` — `furnace` with `"input_slots": 4` and `"output_slots": 2`, burning redstone blocks: four
  materials, one of them a tag, into a piston and now and then a spare stick.
* `carving_bench` — the `bench` preset: one material, sixteen things to make of it at different
  costs, picked by the player and made one at a time. Sixteen is four more than the grid holds, so it
  is also the example that shows the scrollbar. Fifteen ship in `data/processing_example/recipe/`, one
  file each, with `"type": "obsidian:processing"` and `"station": "processing_example:carving_bench"`.
  The sixteenth is written inline, and its result carries components — a rarity and an
  enchantment glint — the way a vanilla recipe's result can.
  Its `workshop` screen preset mixes a chamfered panel, beveled slots and outlined recipe buttons, with
  separate input, output and inventory colours. Selected recipes have corner markers; recipes needing
  more material show an exclamation mark. Captions follow the slots where there is room.
* `copper_mill` — the `stonecutter` preset: the same idea as a machine, the pick worked on over
  `ticks` and repeated while the ingots last.
* `tagged_bench` — the same bench, declaring no recipes of its own. It is deliberately **empty on its
  own**: its recipes are data-pack recipes in `datapack/` that name it as their station, which is what
  makes it a test of real data-pack recipes rather than of our own code.
* `display_altar` — a display slot that accepts an amethyst shard.
* `world/pattern/amethyst_ritual` — a one-block pattern that consumes the displayed shard.
* `styled_vault` — a 27-slot container drawn with the shared screen style instead of vanilla's chest
  screen, on the `obsidian:dark` preset with its own slot colours.
* `styled_niche` — a 5-slot container, so the hopper-shaped screen gets the same treatment.
* `styled_display_case` — 9 slots placed by the pack in a 3×3 grid with `gui.slots`, a `title` coloured
  with a `<gold>` tag, and the pack's own `processing_example:vault` preset.
* `example_crate` — a crate item whose rolled rewards are previewed on Obsidian's screen rather than
  vanilla's, with the corner markers turned off. Its three rewards drop in half a second apart, each with
  a bell a little higher than the last, instead of the menu opening with everything already in it. While a
  slot waits it cycles through the pool's items; the real reward lands with a bounce and a ring.
* `styled_altar` — three slots, placed in an arc by the pack. Only a container Obsidian draws can have a
  slot count that is not a row of nine. Its caption is a `decorations` entry with a tooltip, and the screen
  grows into place as it opens.
* `example_dungeon_crate` — rolls the vanilla `chests/simple_dungeon` loot table rather than its own
  entries, in `CLAIM` mode, so the player takes the rewards out themselves. Its waiting slots cycle through
  `preview_items`, since a loot table's contents cannot be listed ahead of time.
* `screen/style/vault` — a preset of the pack's own, built on `obsidian:dark`, shared by the display
  case and anything else that names it.
* `gui/reward_desk` — a screen of the pack's own: a filtered copper slot, a Trade button wired to pack
  actions, and a caption with a tooltip. Open it with `/obsidian screen processing_example:reward_desk`,
  or right-click `reward_desk_remote`. `/opengui` only draws it to look at — nothing in that preview is
  clickable.

Recipes are written as briefly as vanilla's own: a recipe with one ingredient names it with `input`
rather than a list in `inputs`, an input or result is just an item id when there is one of it,
and `{ "id": ..., "count": ... }` when there are several. A result takes `components` alongside
those when it needs them. Every item stack in the examples is written the way vanilla writes one — the
item under `"id"`, and no `"count"` when it is 1 — so recipes, fuels, offerings and rewards all read
the same way.

## Trying frame styles

The carving bench uses `processing_example:workshop`, which mixes the new frame styles. To compare
one style across all parts, set its `gui.preset` to `processing_example:outlined`,
`processing_example:beveled`, `processing_example:double_border`, `processing_example:chamfered`, or
`processing_example:pixel_rounded`, then reload the addon or relaunch. These presets share the workshop
colours, so only the frame geometry changes. Double borders use one ring on compact slots and buttons;
the panel and enlarged result slot show both rings. Restore `processing_example:workshop` for the mix.

## Trying styled containers and crates

The same screen style styles more than stations. Place `styled_vault` and `styled_niche` for a chest and
a hopper drawn by Obsidian, and `styled_display_case` for slots the pack placed itself. Use
`/give @s processing_example:example_crate` and right-click it for a styled reward preview, revealed one
reward at a time. Close the menu before the last one appears: everything the crate rolled is still
handed over.

A container or crate **without** a `gui` still opens vanilla's own screen, which is the comparison worth
making: put a vanilla chest beside `styled_vault` and only the styled one changes.

Presets live in `content/processing_example/screen/style/`, and the same file styles a station, a
container or a crate — `screen/style/vault.json` is used by the display case, and could be named by a
station's `gui.preset` just as well.

## Testing data-pack recipes

`datapack/` is an ordinary data pack holding four recipes in
`data/processing_example/recipe/tagged_bench/`, each `"type": "obsidian:processing"` with
`"station": "processing_example:tagged_bench"` and an `order` for its place in the grid.

1. Copy `datapack/` into a world's `datapacks/` folder, then `/reload` (or use `/datapack enable`).
2. Place a `tagged_bench`, put copper ingots in it.

Before the data pack is enabled the bench takes nothing and its grid is empty; after it, the four appear,
grate first. `/reload` with the pack removed empties it again without restarting. Adding a second data
pack with recipes naming the same station adds to the bench too, which is the point: another pack can
extend a station it does not own. The addon's own `data/` folder is served as a data pack as well, so the
recipes can ship inside the addon instead.

## Trying the benches

Place the `carving_bench`, put copper ingots in the left slot, and sixteen recipes appear down the
middle — three rows at a time, with a scrollbar beside them for the rest. Hover one to see what it
makes and what it costs, from 1 ingot for a grate to 9 for a block; the cost turns red when the slot
does not hold that many. Click one and its result appears on the right; taking it is what spends the
ingots. Empty the slot and the grid empties with it. Put the same ingots in the `copper_mill` instead
and the pick is milled over time, again and again, until the ingots run out.

Use `/give @s processing_example:grinder` (and the other block ids) to try the stations. Place the
altar, put an amethyst shard on it, and click it with an amethyst shard to activate the example
pattern.
