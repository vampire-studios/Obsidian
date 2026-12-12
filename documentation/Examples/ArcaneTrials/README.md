# Arcane Trials

One small loop that touches all six of the newer systems: a mana resource you can see, spend and refill;
two abilities on keys; a ranged mob, a two-phase boss and an NPC; and a block that answers redstone.

Everything uses vanilla models and textures. Nothing here has been run in game yet — this pack is as much
a test plan for those systems as it is a tutorial, and the checks below say what each step should show.

## Set up

Copy this folder into `obsidian_addons/`, restart, and open the **Arcane Trials** creative tab. Because
the pack adds two key bindings, it has to be installed before the game starts — keys cannot be added to a
running client.

Use a flat test world on Easy or harder, and play in Survival so damage and targeting are real.

Summon an Archivist to begin. The tag keeps it from wandering off when you do:

```mcfunction
/summon arcane_example:archivist ~ ~ ~ {PersistenceRequired:1b}
```

## The loop

1. **Join.** A mana bar appears above the right half of the hotbar, starting at 50 and rising by 2 a
   second to 100.
2. **Talk to the Archivist.** Right-click it and take the starter kit: a Focus Crystal, three Mana Shards
   and a Warden Sigil. The kit is given once.
3. **Use the abilities.** Press **R** for Arcane Pulse, or hold the Focus Crystal and press **G** to heal.
4. **Fight imps** for mana. Summon a few with `/summon arcane_example:cinder_imp`.
5. **Call the boss.** Place a Trial Altar and use the Warden Sigil on it.
6. **Claim the trophy** from the Archivist once the Ash Warden is dead.

## What each piece shows

| File | System | What to check |
| --- | --- | --- |
| [`world/trigger/arcane.json`](./content/arcane_example/world/trigger/arcane.json) | [Triggers](../../formats/Triggers.md), [player state](../../formats/PlayerState.md) | First join sets mana to 50 and greets you once; rejoining does neither. `repeat` refills 2 a second and stops at 100. Respawning resets mana to 25. Killing an imp gives 10 mana. |
| [`client/hud/mana.json`](./content/arcane_example/client/hud/mana.json) | [HUDs](../../formats/Huds.md) | The bar, icon and `50 / 100` readout track the counter as it changes. |
| [`client/hud/trials.json`](./content/arcane_example/client/hud/trials.json) | HUD `visible_when` | Nothing in the top-left corner until the first Warden kill, then a running count. |
| [`key_binding/arcane_pulse.json`](./content/arcane_example/key_binding/arcane_pulse.json) | [Key bindings](../../formats/KeyBindings.md), [`area`, `delay`](../../Events.md#delay) | **R** costs 30 mana, hurts mobs within 5 blocks, then again within 7 blocks about half a second later. Under 30 mana it does nothing but say so. Pressing again within 2 seconds is ignored. The key is listed under *Pack Abilities* in Controls and can be rebound. |
| [`key_binding/focus.json`](./content/arcane_example/key_binding/focus.json) + [`item/focus_crystal.json`](./content/arcane_example/item/focus_crystal.json) | Gear-bound keys | **G** does nothing empty-handed. Holding the crystal in either hand, it heals 3 hearts for 15 mana and wears the crystal down by one. |
| [`item/mana_shard.json`](./content/arcane_example/item/mana_shard.json) | `add_counter`, `counter` | Restores 40 mana and is used up. At full mana it is refused and kept. |
| [`entity/cinder_imp.json`](./content/arcane_example/entity/cinder_imp.json) | [Ranged attack](../../formats/Entities.md#fighting), `hurt_by_target` | Targets you on sight, keeps its distance and shoots arrows. Hitting one brings nearby imps onto you. Sometimes drops a Mana Shard. |
| [`entity/ash_warden.json`](./content/arcane_example/entity/ash_warden.json) | Melee, boss bar, [phases](../../formats/Entities.md#a-boss-with-two-phases), events, timers | See below. |
| [`entity/archivist.json`](./content/arcane_example/entity/archivist.json) + [`gui/archivist.json`](./content/arcane_example/gui/archivist.json) | Interactions, `run`, flags | Right-click opens a screen. The kit is once only; a sigil costs 50 mana; the trophy needs a Warden kill and is once only. Runs from imps and the Warden. |
| [`item/warden_sigil.json`](./content/arcane_example/item/warden_sigil.json) + [`block/trial_altar.json`](./content/arcane_example/block/trial_altar.json) | `spawn_entity` of a pack mob | On the altar: lightning, the boss, and one sigil gone. Anywhere else: a message, and the sigil is kept. |
| [`block/ward_lamp.json`](./content/arcane_example/block/ward_lamp.json) | `on_neighbor_update`, `redstone_power`, `area` | Power it with a lever: every mob within 8 blocks glows for 10 seconds. Unpowered, nothing. |

## The Ash Warden

A 120-health boss borrowing the zombie model.

* **On spawn** it plays a sound, and a red boss bar appears for players within 48 blocks.
* **With a target** it walks up and hits for 8, setting you alight half the time. Every 6 seconds it
  sends out a shockwave that deals 6 to everything within 5 blocks — you included, itself not.
* **Below half health** it is enraged: it announces it once to nearby players, takes less damage for 3
  seconds, moves faster, swings twice as often and starts leaping. This is a state rule on
  `obsidian:health_percent` swapping in the `enraged` component set; the announcement is an `on_hurt`
  event guarded by a property so it happens once.
* **Losing its target** stops the shockwave timer.
* **On death** it drops three Mana Shards and 60 experience. The kill sets your `warden_slain` flag and
  adds to `warden_kills`.

Save and reload mid-fight to check that an enraged Warden comes back enraged and announces nothing new.

## Inspecting state

```mcfunction
/obsidian state @s list
/obsidian state @s set "arcane_example:mana" 100
/obsidian state @s clear
```

`clear` resets the whole pack for you: the greeting, the kit and the trophy can all be claimed again.

## Things that may surprise you

* `"who": "mobs"` means everything that is not a player. Arcane Pulse and the Ward Lamp both reach the
  Archivist. Narrow an area with `entities` when that matters.
* A press on cooldown is dropped without a message, and so is a pulse without the mana for its first
  four actions — only the action carrying `spend` reports the shortfall. Every action checks the mana
  first and the last one pays, because each action's conditions are tested on their own.

## Customize

* Tie Arcane Pulse to gear instead: move its actions onto an item as `key_press:arcane_example:arcane_pulse`
  and delete the binding's own `events`.
* Give the Warden a ranged phase by adding `minecraft:behavior.ranged_attack` to the `enraged` set.
* Put the imps in a [world event](../../formats/WorldEvents.md) wave — a pack mob is spawned by id like any
  other.

## Not included

Spawn rules, loot tables, crafting recipes and custom art. Both hostile mobs exist only when summoned.
