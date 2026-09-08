# Stoneworks

A small workshop with two stations, one intermediate item, two decorative blocks, and a creative tab.
It teaches ordered processing, input counts, and references between definitions.

## Quick start

Copy this folder into `obsidian_addons/`, restart, and open the **Stoneworks** creative tab.
Alternatively, run these commands individually:

```mcfunction
/give @s stoneworks_example:crusher
/give @s stoneworks_example:press
/give @s minecraft:stone 2
/give @s minecraft:cobblestone 1
```

Place both stations and right-click to open their screens. Put two stone in the Crusher and collect
four Stone Grit. Put all four grit in the Press to obtain one Rough Paver. Process the Rough Paver
again to obtain a Polished Paver. No fuel is needed.

| Station | Input | Output | Base time |
| --- | --- | --- | --- |
| Crusher | 1 cobblestone | 1 gravel | 160 ticks |
| Crusher | 1 gravel | 1 sand | 160 ticks |
| Crusher | 1 stone | 2 Stone Grit | 120 ticks |
| Press | 4 Stone Grit | 1 Rough Paver | 120 ticks |
| Press | 1 Rough Paver | 1 Polished Paver | 120 ticks |

Times assume 20 ticks per second. The pavers are full decorative cubes that use vanilla models;
they have no stairs or slabs in this example.

## Files to start with

- [Crusher](./content/stoneworks_example/block/crusher.json): three recipes in one station.
- [Press](./content/stoneworks_example/block/press.json): a recipe requiring four input items.
- [Stone Grit](./content/stoneworks_example/item/stone_grit.json): item settings, model, and lore.
- [Creative tab](./content/stoneworks_example/creative_tab/main.json): the tab itself.

## In-game checks

Use Survival for consumption checks. Three grit should not start the paver recipe; four should.
Both stations should reject processing unrelated ingredients. Confirm the output names, creative
tab, and placed paver visuals. These expectations are source-checked, not yet runtime verified.

This pack has no station crafting recipes. Obtain the equipment through the tab or commands.
