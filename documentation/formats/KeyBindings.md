# Key Bindings

A key a pack adds to the controls screen, and what pressing it does.

## Where it goes

```
obsidian_addons/ExamplePack/content/examplepack/key_binding/dash.json
```

The file name is the binding's id: `examplepack:dash`.

## Example

```json
{
  "name": "Dash",
  "key": "r",
  "cooldown": 40,
  "events": {
    "press": [
      { "action": "apply_effect", "effect": "minecraft:speed", "duration": 15, "amplifier": 4,
        "conditions": [
          { "condition": "counter", "counter": "examplepack:mana", "spend": 20, "message": "Not enough mana" }
        ] },
      { "action": "play_sound", "sound": "minecraft:entity.breeze.jump" }
    ]
  }
}
```

## Fields

| Field | Default | Meaning |
| --- | --- | --- |
| `name` | the id | What the controls screen calls it, as a [name](./Names.md). |
| `key` | unbound | The default key. See below. |
| `category` | Pack Abilities | The heading it sits under: `movement`, `gameplay`, `inventory`, `misc`, `multiplayer`, `creative` or `spectator`. |
| `cooldown` | `0` | Ticks that must pass between presses. |
| `events` | — | `press` and `release`, each an [action list](../Events.md). |

### Key names

A letter or digit is itself — `r`, `7`. Longer names are written with underscores: `left_shift`,
`right_control`, `space`, `f6`, `keypad_1`, `page_up`. These are vanilla's own names with the
`key.keyboard.` prefix left off, and a full vanilla name works too, which is how a mouse button is
written: `key.mouse.4`.

A name Obsidian cannot read leaves the binding unbound, with a warning in the log. The player can rebind
any of them in Options → Controls, where they sit like every other key.

## What a press does

The key lives on the client; everything it does happens on the server. A press sends **only** the
binding's id, so a client can ask for an ability the pack defined and for nothing else.

The server then runs two things:

1. The binding's own `press` actions — abilities every player has.
2. For each item the player is wearing or holding, that item's `key_press:<binding id>` event.

The second is how an ability is tied to a piece of gear:

```json
{
  "events": {
    "key_press:examplepack:dash": [
      { "action": "apply_effect", "effect": "minecraft:speed", "duration": 15, "amplifier": 4 },
      { "action": "damage_item", "amount": 1 }
    ]
  }
}
```

On an item that event's stack is the item itself, as on an [equipment event](../Events.md#equipment-events),
so `damage_item` wears down the boots that granted the dash. A binding with no `events` of its own, used
only by items, is fine.

`release` and `key_release:<binding id>` fire when the key is let go — for a charge, or an effect that
lasts as long as the key is held. A release is only honoured for a press that was accepted.

Both the binding's actions and an item's have the player and the block the player stands in, so
[positional actions](../Events.md#positional-actions) and [`area`](../Events.md#area) work.

## The cooldown

`cooldown` is checked on the server, so it cannot be skipped by a modified client. A press during the
cooldown is ignored outright: nothing runs and no condition is charged. Whatever a binding declares, none
fires more than once every two ticks.

For a cooldown the player can *see*, use [`set_cooldown`](../Events.md#player-actions) on the item, or a
[HUD](./Huds.md) element.

Spectators and dead players cannot use key bindings.

## See also

* [Events](../Events.md) — the actions a press runs.
* [Player State](./PlayerState.md) — counters to spend on an ability.
* [HUDs](./Huds.md) — showing the resource an ability uses.
