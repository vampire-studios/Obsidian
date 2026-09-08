# Offering Garden

Three filtered display blocks form a small offering puzzle. Completing it consumes the displayed
items and gives the activating player a Garden Sigil, a decorative keepsake.

## Quick start

Copy this folder into `obsidian_addons/`, restart, and open **Offering Garden**.
For a complete set, run these commands individually:

```mcfunction
/give @s offering_garden_example:sun_pedestal
/give @s offering_garden_example:moon_pedestal
/give @s offering_garden_example:earth_pedestal
/give @s minecraft:gold_ingot
/give @s minecraft:amethyst_shard
/give @s minecraft:emerald
/give @s minecraft:stick
```

Place all three pedestals at the same height in an adjacent west-to-east row:

```text
Sun | Moon | Earth
```

The entire row may also be rotated by 90, 180, or 270 degrees. Moon is always the middle block.
Put a gold ingot on Sun, an amethyst shard on Moon, and an emerald on Earth. Right-click **Moon
with a stick** to activate. The stick remains; each displayed offering is consumed; you receive one
Garden Sigil and hear a chime. Refill the displays to repeat.

Click a filled pedestal with an empty hand to retrieve its item before activating. Each filter
accepts only that pedestal's designated item. The Garden Sigil is a keepsake, not an activator.

## How it fits together

| File | Role |
| --- | --- |
| [Sun pedestal](./content/offering_garden_example/block/sun_pedestal.json) | One display slot filtered to gold. |
| [Moon pedestal](./content/offering_garden_example/block/moon_pedestal.json) | The clicked anchor, filtered to amethyst. |
| [Earth pedestal](./content/offering_garden_example/block/earth_pedestal.json) | One display slot filtered to emerald. |
| [Offering pattern](./content/offering_garden_example/world/pattern/garden_offering.json) | Matches the row and checks all three displays. |
| [Garden Sigil](./content/offering_garden_example/item/garden_sigil.json) | The reward. |

## In-game checks

Try the full shape with one offering missing: it should show a message and consume nothing.
Try an incorrect block arrangement: it should not activate. Then complete the offering and repeat
with the row rotated. Filled displays should also produce a comparator signal.

The definitions and references were checked against the current source. Interactions, rendering,
and comparator behavior still need in-game verification. Obtain the pedestals from the tab or
commands; this pack does not add crafting recipes for them.
