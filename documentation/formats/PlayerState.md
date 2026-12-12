# Player State

Flags and counters a pack keeps on each player. They are the memory an action list otherwise lacks: "has
this player done that", "how many of those do they have".

There is no file for these. A flag or counter exists from the moment an action first writes to it.

## Flags and counters

Both are named numbers. A **flag** is on or off; a **counter** holds an amount. Underneath they are the
same thing — a set flag is a counter at `1` — and a value of zero is the same as never having been set.

Names are plain strings. Prefix them with the pack's namespace, `examplepack:met_elder`, so two packs do
not end up sharing one by accident. Nothing enforces this.

Values are saved with the world, keyed by player, so they survive death, logging out and a restart.

## Writing

These are [player actions](../Events.md#player-actions), available wherever an event has a player.

| `action` | Keys | Does |
| --- | --- | --- |
| `set_flag` | `flag`, `value` | Sets the flag. `"value": false` clears it instead. |
| `clear_flag` | `flag` | |
| `set_counter` | `counter`, `value` | |
| `add_counter` | `counter`, `amount`, `min`, `max` | Adds `amount`, default `1`; a negative one subtracts. The result is clamped to `min` and `max` when given. |

## Reading

These are [conditions](../Events.md#conditions), on any action.

| `condition` | Keys | Passes when |
| --- | --- | --- |
| `flag` | `flag` | The flag is set. Add `"invert": true` for "not set". |
| `counter` | `counter`, `min`, `max`, `equals`, `spend` | The counter is in range. |

### A reward that is given once

```json
{
  "events": {
    "on_interact": [
      { "action": "give_item", "id": "minecraft:diamond",
        "conditions": [ { "condition": "flag", "flag": "examplepack:shrine_claimed", "invert": true,
                          "message": "The shrine has nothing more for you." } ] },
      { "action": "set_flag", "flag": "examplepack:shrine_claimed" }
    ]
  }
}
```

Actions run in order, so the diamond is handed over before the flag is set.

### A counter as a price

`spend` turns a `counter` condition into a cost. The counter has to hold at least that much, and that
much is taken — but only once every condition on the action has passed, the same rule a
[`has_item`](../Events.md#conditions) key follows. Creative players are never charged.

```json
{
  "action": "apply_effect", "effect": "minecraft:speed", "duration": 60, "amplifier": 2,
  "conditions": [
    { "condition": "counter", "counter": "examplepack:mana", "spend": 20, "message": "Not enough mana" }
  ]
}
```

That is a resource. Fill it back up with a [trigger](./Triggers.md)'s `repeat`, show it with a
[HUD](./Huds.md), and spend it from a [key binding](./KeyBindings.md).

## The command

`/obsidian state <player> ...` reads and edits a player's state while authoring. It needs the same
permission as Obsidian's other authoring commands.

| Command | Does |
| --- | --- |
| `list` | Everything the player has set. |
| `get <key>` | One value. |
| `set <key> <value>` | |
| `clear [key]` | One value, or all of them. |

A key with a colon in it has to be quoted: `/obsidian state Steve get "examplepack:mana"`.

## Limits

* A name is at most 128 characters.
* Each player's own values are sent to that player, so a HUD can draw them. Nobody else's are.
* Values belong to players only. A block remembers things with its
  [state properties](./Blocks.md#block-state), and a mob with its [properties](./Entities.md#properties).

## See also

* [Events](../Events.md) — the actions and conditions these plug into.
* [HUDs](./Huds.md) — drawing a counter on screen.
