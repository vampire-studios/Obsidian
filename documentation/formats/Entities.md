# Entities

Mobs, described as state rather than as script: components give the entity its capabilities, properties
hold its runtime state, and states swap component bundles in and out as those properties change.

## Where it goes

```
obsidian_addons/ExamplePack/content/examplepack/entity/rubber_ball.json
```

The file name is the entity id.

## Shape of the file

```json
{
  "description": { "name": "Rubber Ball", "spawnable": true, "summonable": true },
  "properties": {},
  "components": {},
  "component_sets": {},
  "states": [],
  "predicates": {},
  "timers": {},
  "events": {},
  "interactions": [],
  "attributes": {},
  "ai": {}
}
```

| Section | Holds |
| --- | --- |
| `description` | Identity, spawn egg, model. Required. |
| `components` | Baseline capabilities. |
| `component_sets` | Named bundles of components, applied conditionally. |
| `properties` | Typed runtime state. |
| `states` | Rules that apply component sets based on properties or predicates. |
| `predicates` | Named reusable checks. |
| `timers` | Named delayed transitions. |
| `events` | Actions that change state, run timers, and chain into other events. |
| `interactions` | What happens on right-click. |
| `attributes` | `minecraft:*` attribute id → number. |
| `ai` | Goal selector and/or brain. |
| `animations`, `shadow_size` | Display. |

`information` is accepted as an alias for `description`, and `component_groups` for `component_sets`.

## Three components are mandatory

Whatever else the file contains, the entity fails to register without these:

```json
{
  "components": {
    "minecraft:collision_box": { "width": 0.6, "height": 0.6 },
    "minecraft:health": { "value": 20, "max": 20 },
    "minecraft:movement": { "value": 0.25 }
  }
}
```

They feed the entity's dimensions, its starting health and its base speed, all of which are needed
before the entity type can be built. A missing one shows up as `Failed to register entity` with no
further explanation.

## description

| Field | Meaning |
| --- | --- |
| `name` | Display name. |
| `spawnable` | Generates a spawn egg. |
| `summonable` | Allowed as a `/summon` target. |
| `spawn_egg` | `{ "base_color": "#RRGGBB", "overlay_color": "#RRGGBB" }`. Defaults to black on white. |
| `vanilla_entity_type` | Which vanilla model to borrow when the entity has no model of its own. Default `minecraft:pig`. |
| `custom_model`, `entityModelPath`, `textureLocation` | Use a custom model instead. |

Recognised borrowed models are pig, villager, chicken, squid, zombie, skeleton, fox, horse and bear.
Anything else falls back to the cow model.

## Properties

Typed values that live on the entity and persist:

```json
{
  "properties": {
    "size": { "type": "enum", "enum_values": ["small", "medium"], "default": "small", "client_sync": true },
    "has_block": { "type": "boolean", "default": false, "client_sync": true }
  }
}
```

| Field | Meaning |
| --- | --- |
| `type` | `boolean`, `enum`, `string`, `int` or `float`. |
| `default` | Starting value. `default_value` also accepted. |
| `enum_values` | The allowed values, for `enum`. |
| `client_sync` | Send to clients. Required if the model or renderer reads the property. |

## States

A state rule watches a property and applies component sets while it matches:

```json
{
  "states": [
    { "property": "size", "equals": "small", "apply": ["size_small"] },
    { "property": "size", "in": ["medium", "large"], "apply": ["size_big"] },
    { "predicate": "can_pickup_now", "apply": ["pickup_ready"] }
  ]
}
```

Match on `property` + `equals`, `property` + `in`, `property` + `min`/`max` for a number, or a named
`predicate`. `apply` names entries in `component_sets`, whose components override the baseline ones while
the rule holds.

When the set of active components changes, the mob is rebuilt around the new one: its goals are thrown
away and made again, its movement speed and experience reward are reapplied, and its boss bar appears or
goes. The new goals take over on the next tick, and the target it was fighting survives the swap. That is
what makes a state rule a phase change — see
[A boss with two phases](#a-boss-with-two-phases).

### Built-in properties

Two properties exist on every entity without being declared, and are kept current by the mob itself:

| Property | Value |
| --- | --- |
| `obsidian:health_percent` | 0–100, rounded up, so it only reads `0` when the mob is dead. |
| `obsidian:has_target` | `true` while the mob has something to attack. |

```json
{ "states": [ { "property": "obsidian:health_percent", "max": 50, "apply": ["enraged"] } ] }
```

They are recomputed rather than saved. Setting one with `set_property` does not last: the mob writes its
own value back.

## Timers and events

```json
{
  "timers": {
    "pickup_cooldown": { "duration_ticks": 100, "on_complete_event": "pickup_ready", "loop": false }
  },
  "events": {
    "picked_up_block": {
      "actions": [
        { "type": "set_property", "property": "has_block", "value": true },
        { "type": "start_timer", "timer": "pickup_cooldown" }
      ]
    }
  }
}
```

Event actions:

| `type` | Keys | Does |
| --- | --- | --- |
| `set_property` | `property`, `value` | Changes a property, and re-resolves the mob's states. |
| `trigger_event` | `event` | Runs another event. |
| `sequence` | `actions` | Runs a nested list. |
| `random_choice` | `choices` | Picks one of `{ "weight", "action" }` or `{ "weight", "actions" }`. |
| `if` | `predicate` or `condition`, `then` | Runs `then` when the check holds. |
| `start_timer` | `timer`, `duration_ticks` | Starts a timer, optionally overriding its length. |
| `stop_timer` | `timer` | |
| `run` | `run` | Runs actions from the [shared set](#reaching-the-world-run). |
| `heal` | `amount` | Heals the mob itself. Half-hearts, default `1`. |
| `apply_effect` | `effect`, `duration_ticks`, `amplifier` | Gives the mob itself an effect. Defaults `200` and `0`. |
| `despawn` | — | Removes the mob without a death. |

Note these use `type`, not `action` — an entity's own actions are about the entity's state. To act on
the world or on a player, wrap the [item and block actions](../Events.md) in a `run`.

### Events the game fires

An event with one of these names runs by itself when the thing happens. Any other name only runs when a
timer or another action triggers it.

| Event | Fires when | About |
| --- | --- | --- |
| `on_spawn` | The mob is spawned — by an egg, a spawner, a command, a wave. Not for one placed by world generation. | — |
| `on_hurt` | It takes damage and survives. | whoever hurt it |
| `on_death` | It dies. | whoever killed it |
| `on_attack` | Its melee hit lands. | what it hit |
| `on_shoot` | It fires a [ranged attack](#fighting). | what it shot at |
| `on_target_acquired` | It picks something to fight. | the target |
| `on_target_lost` | It gives up on its target. | the target it had |

"About" is who the shared actions inside a `run` act on.

### Reaching the world: `run`

```json
{
  "events": {
    "on_attack": {
      "actions": [
        { "type": "run", "run": [
          { "action": "apply_effect", "effect": "minecraft:poison", "duration": 100, "amplifier": 0 },
          { "action": "play_sound_at", "sound": "minecraft:entity.spider.hurt" }
        ] }
      ]
    }
  }
}
```

Everything in a `run` list is written exactly as on an item or block, `conditions`, `chance`, `delay` and
`area` included.

* **Positional actions** happen where the mob is standing.
* **Player actions** apply to whoever the event is about, when that is a player. On an event with nobody
  attached — `on_spawn`, a timer — they fall back to the mob's current target.
* When the other party is **not a player**, it is the context's target instead: `damage` and `ignite` hit
  it by default, and the effect actions reach it with [`"apply_to": "target"`](../Events.md#apply_to).
* An [`area`](../Events.md#area) leaves out the mob that ran it, and catches everyone else — including
  the player it is fighting.

An [interaction](#interactions)'s `actions` work the same way, with the player who clicked as the one it
is about — so a mob can open a [screen](./Guis.md) with `open_screen`, which is all an NPC is.

## Interactions

Right-click behaviour, executed on Obsidian entities:

```json
{
  "interactions": [
    {
      "id": "feed_cheese",
      "display_text": "Feed",
      "predicate": "is_hungry",
      "actions": [{ "type": "set_property", "property": "fed", "value": true }],
      "sound": "minecraft:entity.generic.eat",
      "item_damage": 1,
      "equipment_slot": "chest",
      "equipment_item": "examplepack:cheese_armor"
    }
  ]
}
```

## AI

```json
{
  "ai": {
    "goal_selector": {
      "backend": "goal_selector",
      "goals": [{ "id": "minecraft:behavior.look_at_player", "priority": 4 }],
      "targets": []
    },
    "brain": { "backend": "brain", "sensors": [], "activities": [], "memories": [] }
  }
}
```

`goal_selector` is the classic priority-ordered goal list; `brain` is reserved and does nothing yet. The
`ai` section is folded in as a `minecraft:ai` component, so a component set can swap an entity's whole AI.

The goal selector is optional. **Every behaviour component an entity has becomes a goal on its own**, at
the `priority` written on the component. List a behaviour under `goals` or `targets` only to give it a
different priority, or to use one with its defaults without declaring the component at all.

Lower priority numbers win. Goals and targets are separate lists: a target behaviour decides *who*, a
goal decides *what to do about it*.

### Behaviours

Each is a component id, `minecraft:behavior.<name>`.

| Behaviour | Keys (defaults) | Does |
| --- | --- | --- |
| `float` | `priority` (0) | Swims up in water instead of sinking. Nearly every land mob wants it. |
| `random_stroll` | `priority`, `speed_multiplier` (1) | Wanders. |
| `random_look_around` | `priority` | Glances about. |
| `look_at_player` | `priority` (7), `look_distance` (6), `probability` (0.02) | |
| `look_at_entity` | `priority` (7), `look_distance` (8), `probability` (0.02) | The same, for other mobs. |
| `panic` | `priority`, `speed_multiplier` (1.25) | Runs when hurt. |
| `tempt` | `priority`, `speed_multiplier` (1), `items`, `can_be_scared` | Follows a player holding one of `items`. |
| `avoid_mob_type` | `priority` (1), `targets`, `max_dist` (6), `walk_speed_multiplier` (1), `sprint_speed_multiplier` (1.2) | Keeps away from the listed entities. |
| `follow_mob` | `priority` (5), `speed_multiplier` (1), `stop_distance` (3), `search_range` (10) | Trails other mobs. |
| `flee_sun` | `priority` (3), `speed_multiplier` (1) | Seeks shade in daylight. |
| `open_door` | `priority` (3), `close_door_after` (true) | Walks through wooden doors. |
| `melee_attack` | `priority` (3), `speed_multiplier` (1), `track_target` (false), `cooldown_ticks` (20) | Walks up to its target and hits it. |
| `ranged_attack` | see [Fighting](#fighting) | Keeps its distance and shoots. |
| `leap_at_target` | `priority` (3), `leap_height` (0.4) | Jumps at a target a few blocks away, the way a spider does. |
| `move_towards_target` | `priority` (2), `speed_multiplier` (1), `within` (32) | Closes the distance without attacking. |

Target behaviours:

| Behaviour | Keys (defaults) | Picks |
| --- | --- | --- |
| `nearest_attackable_target` | `priority` (2), `targets` (`["minecraft:player"]`), `must_see` (true), `must_reach` (false), `scan_interval` (10) | The nearest of the listed entities. |
| `hurt_by_target` | `priority` (1), `alert_same_type` (false) | Whoever hurt it. With `alert_same_type`, nearby mobs of the same entity join in. |

`targets` entries are entity ids or `#tags` of entity types.

### Fighting

A mob needs three things to fight: something that picks a target, something that attacks it, and a
damage number.

```json
{
  "components": {
    "minecraft:collision_box": { "width": 0.6, "height": 1.8 },
    "minecraft:health": { "value": 30, "max": 30 },
    "minecraft:movement": { "value": 0.28 },
    "minecraft:behavior.float": {},
    "minecraft:behavior.random_stroll": { "priority": 6 },
    "minecraft:behavior.melee_attack": { "priority": 2, "speed_multiplier": 1.2 },
    "minecraft:behavior.hurt_by_target": {},
    "minecraft:behavior.nearest_attackable_target": { "targets": ["minecraft:player", "minecraft:villager"] }
  },
  "attributes": { "minecraft:attack_damage": 5.0, "minecraft:follow_range": 24.0 }
}
```

`minecraft:attack_damage` defaults to `2` when the entity does not set it.

A ranged attacker swaps `melee_attack` for:

```json
{
  "minecraft:behavior.ranged_attack": {
    "priority": 2, "attack_radius": 15,
    "attack_interval_min": 20, "attack_interval_max": 40,
    "projectile": "minecraft:arrow", "power": 1.6, "inaccuracy": 6, "arc": 0.2,
    "sound": "minecraft:entity.skeleton.shoot"
  }
}
```

`projectile` is any projectile entity, vanilla's or a pack's own. `arc` lifts the aim per block of
distance to allow for gravity; set it to `0` for a projectile gravity does not pull on.

Obsidian mobs are not flagged as monsters to the rest of the game, so iron golems ignore them and they
stay in peaceful difficulty.

## Other components

| Component | Keys | Does |
| --- | --- | --- |
| `minecraft:boss` | `name`, `hud_range` (55), `should_darken_sky`, `color` (`purple`), `style` (`progress`) | A boss bar tracking the mob's health, shown to players within `hud_range`. `name` is a [name](./Names.md) and defaults to the entity's own. |
| `minecraft:experience_reward` | `amount` | Experience dropped when a player kills it. |
| `minecraft:movement` | `value` | Walking speed. Applied again whenever a state swaps it. |

`color` is `pink`, `blue`, `red`, `green`, `yellow`, `purple` or `white`; `style` is `progress` or
`notched_6`, `notched_10`, `notched_12`, `notched_20`.

What a mob drops is an ordinary vanilla loot table at `data/<namespace>/loot_table/entities/<id>.json`
in the pack's [`data`](../PackStructure.md#assets-and-data) directory.

## A boss with two phases

```json
{
  "description": { "name": "Ash Warden", "spawnable": true, "summonable": true, "vanilla_entity_type": "minecraft:zombie" },
  "components": {
    "minecraft:collision_box": { "width": 0.8, "height": 2.2 },
    "minecraft:health": { "value": 120, "max": 120 },
    "minecraft:movement": { "value": 0.24 },
    "minecraft:boss": { "name": "<red>Ash Warden", "color": "red" },
    "minecraft:experience_reward": { "amount": 60 },
    "minecraft:behavior.float": {},
    "minecraft:behavior.melee_attack": { "priority": 2 },
    "minecraft:behavior.hurt_by_target": {},
    "minecraft:behavior.nearest_attackable_target": {}
  },
  "component_sets": {
    "enraged": {
      "minecraft:movement": { "value": 0.34 },
      "minecraft:behavior.melee_attack": { "priority": 2, "cooldown_ticks": 10 },
      "minecraft:behavior.leap_at_target": {}
    }
  },
  "states": [
    { "property": "obsidian:health_percent", "max": 50, "apply": ["enraged"] }
  ],
  "timers": {
    "shockwave": { "duration_ticks": 120, "loop": true, "on_complete_event": "shockwave" }
  },
  "events": {
    "on_target_acquired": { "actions": [ { "type": "start_timer", "timer": "shockwave" } ] },
    "on_target_lost": { "actions": [ { "type": "stop_timer", "timer": "shockwave" } ] },
    "shockwave": {
      "actions": [
        { "type": "run", "run": [
          { "action": "spawn_particles_at", "particle": "minecraft:explosion", "count": 3 },
          { "action": "play_sound_at", "sound": "minecraft:entity.generic.explode" },
          { "action": "damage", "amount": 6, "area": { "radius": 5 } }
        ] }
      ]
    },
    "on_death": {
      "actions": [
        { "type": "run", "run": [ { "action": "strike_lightning", "visual_only": true } ] }
      ]
    }
  },
  "attributes": { "minecraft:attack_damage": 8.0, "minecraft:follow_range": 32.0 }
}
```

Below half health the `enraged` set takes over: faster, a shorter swing cooldown, and a leap it did not
have before. Every six seconds while it has a target it hurts everything within five blocks.

## Saving

Declared properties and running timers are saved with the mob, so a boss that was enraged when the world
closed is enraged when it opens again.

## Attributes

Plain attribute id to number, applied when the entity type is built:

```json
{ "attributes": { "minecraft:tempt_range": 10.0, "minecraft:follow_range": 32.0 } }
```

Prefer this over duplicating a value inside a behaviour component — a real attribute is what the rest of
the game reads.

## Full example

```json
{
  "description": { "name": "Rubber Ball Creature", "spawnable": true, "summonable": true },
  "properties": {
    "size": { "type": "enum", "enum_values": ["small", "medium"], "default": "small", "client_sync": true },
    "can_pickup": { "type": "boolean", "default": true }
  },
  "components": {
    "minecraft:collision_box": { "width": 0.6, "height": 0.6 },
    "minecraft:health": { "value": 20, "max": 20 },
    "minecraft:movement": { "value": 0.25 },
    "minecraft:movement.basic": {}
  },
  "component_sets": {
    "size_small": { "minecraft:movement": { "value": 0.25 } },
    "size_medium": { "minecraft:movement": { "value": 0.18 } }
  },
  "states": [
    { "property": "size", "equals": "small", "apply": ["size_small"] },
    { "property": "size", "equals": "medium", "apply": ["size_medium"] }
  ],
  "predicates": {
    "can_pickup_now": { "property": "can_pickup", "value": true }
  },
  "timers": {
    "pickup_cooldown": { "duration_ticks": 100, "on_complete_event": "pickup_ready" }
  },
  "events": {
    "picked_up_block": {
      "actions": [
        { "type": "set_property", "property": "can_pickup", "value": false },
        { "type": "start_timer", "timer": "pickup_cooldown" }
      ]
    },
    "pickup_ready": {
      "actions": [{ "type": "set_property", "property": "can_pickup", "value": true }]
    }
  },
  "ai": {
    "goal_selector": {
      "backend": "goal_selector",
      "goals": [{ "id": "minecraft:behavior.look_at_player", "priority": 4 }]
    }
  }
}
```

## See also

* [Events](../Events.md) — the actions a `run` takes.
* [World Events](./WorldEvents.md) — waves can spawn a pack's own mobs.
* [Pack Structure](../PackStructure.md) — where entity files live.
