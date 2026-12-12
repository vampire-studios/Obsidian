# Triggers

Actions that belong to no item, block or mob — things that happen because a player joined, died, killed
something, or simply because time passed.

## Where it goes

```
obsidian_addons/ExamplePack/content/examplepack/world/trigger/progression.json
```

The file name is only a label. A pack may ship as many trigger files as it likes; they do not replace one
another, and every file that lists an event has its actions run when that event fires.

## Example

```json
{
  "events": {
    "player_join": [
      { "action": "send_message", "message": "Welcome back.", "overlay": false }
    ],
    "kill_entity": [
      { "action": "add_counter", "counter": "examplepack:undead_slain",
        "conditions": [ { "condition": "entity_is", "tag": "minecraft:undead" } ] },
      { "action": "give_item", "id": "examplepack:slayer_badge",
        "conditions": [
          { "condition": "counter", "counter": "examplepack:undead_slain", "equals": 100 }
        ] }
    ]
  },
  "repeat": [
    { "every": 20, "actions": [
      { "action": "add_counter", "counter": "examplepack:mana", "amount": 1, "max": 100 }
    ] }
  ]
}
```

## Events

Each is an ordinary [action list](../Events.md), with `conditions`, `chance`, `delay` and `area`.

| Event | Fires when | The player | The target |
| --- | --- | --- | --- |
| `player_join` | A player joins the world. | the one who joined | — |
| `player_leave` | A player leaves. | the one leaving | — |
| `player_death` | A player dies. | the one who died | the killer, if a living thing did it |
| `player_respawn` | A player respawns after dying. | the respawned player | — |
| `player_hurt` | A player takes damage. | the one hurt | the attacker, if there was one |
| `attack_entity` | A player swings at a living entity. | the attacker | what was hit |
| `kill_entity` | A player kills a living entity. | the killer | the victim |
| `break_block` | A player breaks a block. | the breaker | — |
| `dimension_change` | A player arrives in another dimension. | the traveller | — |

Every event has a position, so the [positional actions](../Events.md#positional-actions) work on all of
them. It is where the player stands, with two exceptions: `kill_entity` happens where the victim fell,
which is where a drop belongs, and `break_block` at the block.

Notes on a few of them:

* `break_block` fires **before** the block goes, so `block_is` and `block_has_tag` can still ask what it
  was. It cannot stop the break.
* `player_respawn` does not fire for the trip back from the End, which is not a death.
* On `player_hurt`, a `damage` action hurts the attacker when there is one. With none — a fall, a fire —
  it lands on the player and the event answers itself; that is cut off after four rounds. Write
  `"apply_to": "target"` to hurt an attacker or nobody.
* Narrow `dimension_change` with the [`dimension`](../Events.md#the-world) condition.

## `repeat`

A list of action lists run on a beat, once for **each living, online player**.

| Key | Default | Meaning |
| --- | --- | --- |
| `every` | `20` | Ticks between runs. Twenty is once a second. |
| `actions` | — | The actions, with that player as the player and their position as the position. |

This is what refills a resource, applies an effect while a player stands somewhere, or checks a
condition that has no event of its own:

```json
{
  "repeat": [
    { "every": 40, "actions": [
      { "action": "apply_effect", "effect": "minecraft:regeneration", "duration": 60, "amplifier": 0,
        "conditions": [ { "condition": "standing_on", "block": "examplepack:healing_tile" } ] }
    ] }
  ]
}
```

Every action here runs for every player every time, so keep `every` as large as the effect allows. An
action that cannot run logs its warning each time too.

## See also

* [Events](../Events.md) — the actions and conditions.
* [Player State](./PlayerState.md) — the flags and counters triggers usually exist to maintain.
* [World Events](./WorldEvents.md) — staged encounters, which can also [start themselves](./WorldEvents.md#starting-itself).
