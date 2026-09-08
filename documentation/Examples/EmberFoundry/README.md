# Ember Foundry

A larger production example: seven processing stations turn raw copper into a machine core, which
can be exchanged at a display plinth for a Foundry Seal. Nine items, two decorative blocks, one
display, one pattern, and a creative tab make the pack a self-contained workshop.

## Set up the workshop

Copy this folder into `obsidian_addons/`, restart, and open **Ember Foundry**.
Place one of each station and the Commissioning Plinth:

```mcfunction
/give @s ember_foundry_example:ore_crusher
/give @s ember_foundry_example:washer
/give @s ember_foundry_example:reduction_kiln
/give @s ember_foundry_example:alloy_mixer
/give @s ember_foundry_example:alloy_furnace
/give @s ember_foundry_example:plate_press
/give @s ember_foundry_example:assembly_bench
/give @s ember_foundry_example:commissioning_plinth
```

These are individual chat commands. Obtain the equipment from the tab or commands; this pack
concentrates on processing recipes and does not include station crafting recipes.

For one complete production run, start with:

```mcfunction
/give @s minecraft:raw_copper 2
/give @s minecraft:sand 3
/give @s minecraft:iron_ingot 1
/give @s minecraft:redstone 1
/give @s minecraft:charcoal 2
/give @s minecraft:stick 1
```

Use Survival to inspect consumption. Put one charcoal in each furnace's fuel slot. Inputs in a
two-input station are ordered: the first ingredient in the table goes in the first input slot.

## Production route

| Step | Station | Inputs per craft | Output |
| --- | --- | --- | --- |
| 1 | Ore Crusher | 1 raw copper | 2 Crushed Copper |
| 2 | Concentrate Washer | 1 Crushed Copper + 1 sand | 1 Copper Concentrate |
| 3 | Reduction Kiln | 1 Copper Concentrate; charcoal fuel | 1 Refined Copper |
| 4 | Alloy Mixer | 3 Refined Copper + 1 iron ingot | 4 Alloy Blend |
| 5 | Alloy Furnace | 1 Alloy Blend; charcoal or blaze-rod fuel | 1 Ember Alloy |
| 6a | Plate Press | 1 Ember Alloy | 1 Alloy Plate |
| 6b | Alloy Mixer | 1 Ember Alloy + 1 redstone | 1 Conductor Coil |
| 7 | Assembly Bench | 2 Alloy Plates + 1 Conductor Coil | 1 Machine Core |
| 8 | Commissioning Plinth | Display 1 Machine Core, click with a stick | 1 Foundry Seal |

Crush both raw copper, wash and reduce **three** of the four crushed pieces, then mix the three
Refined Copper with the iron. Fire all four Alloy Blend. Press two alloys and use a third for the
coil. Assemble the core, put it on the plinth, and click with the stick.

The run leaves one Crushed Copper and one Ember Alloy. Commissioning consumes the displayed core
and keeps the stick. The seal can be displayed on the same plinth; clicking a displayed seal with a
stick does not exchange it again.

## Features to inspect

- [Washer](./content/ember_foundry_example/block/washer.json): ordered inputs, retained progress,
  and a blue screen palette.
- [Reduction Kiln](./content/ember_foundry_example/block/reduction_kiln.json): fuel, smoke,
  fractional experience, and a fuel comparator.
- [Alloy Furnace](./content/ember_foundry_example/block/alloy_furnace.json): two fuel options and
  the faster blast-furnace profile.
- [Assembly Bench](./content/ember_foundry_example/block/assembly_bench.json): two-input
  `CUSTOM` topology, speed 2, and a purple screen palette.
- [Commissioning](./content/ember_foundry_example/world/pattern/commission_foundry.json): turns
  a displayed item into a reward through an offering.

The Crusher's comparator reports output fullness. The Kiln reports remaining fuel; other stations
use processing progress. These stations use static vanilla block models, so they do not visually
switch to a lit model. The Foundry Lamp is a separate decorative block with light level 12.

## In-game checks

Follow the full route using only the starter materials. Check input order, output names, fuel use,
experience on output collection, screen colors, and comparator readings. A missing coil should
prevent assembly. An empty plinth should produce a message without giving a seal. Put a finished
seal on the plinth to check its display.

Definitions, references, and starter quantities were checked statically. Station timing, visuals,
experience, and gameplay still need in-game testing. No custom art, generated JSON, or worldgen
is bundled.
