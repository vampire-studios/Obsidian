# Menu Config

A chest-style menu, and optionally a weighted loot pool rolled when it opens — which is how you build
crates and lootboxes.

The same format is read from three places:

* An [item](./Items.md) with `"type": "CUSTOM_MENU"`, as its `menu_config`. Opens when the item is used.
* A [block](./Blocks.md), as its `menu_config`. Opens when an [`open_crate`](../Events.md#open_crate)
  action fires on it.
* An `open_crate` action, as an inline `menu` object.

## Minimal form

An empty menu, nine slots wide and three rows tall:

```json
{
  "type": "CUSTOM_MENU",
  "menu_config": {
    "title": "Storage",
    "rows": 3
  }
}
```

| Field | Required | Meaning |
| --- | --- | --- |
| `title` | no | Menu title. Parsed with the usual text tags, so `<gold>` and friends work. Defaults to `Custom Menu`. |
| `rows` | no | 1–9. Defaults to 3. Rows 7–9 use menu types this mod registers; everything below is vanilla. |
| `loot_pool` | no | Turns the menu into a crate. See below. |
| `gui` | no | Draws the menu in a [screen style](./ScreenStyle.md) instead of vanilla's chest screen. `slot_styles.contents` styles the menu's own slots. |
| `storage` | no | Keeps what the menu holds after it closes. See [Keeping what it holds](#keeping-what-it-holds). |

A value outside 1–9 is **clamped rather than rejected**, so a typo opens a smaller menu instead of
throwing while the player is holding the item.

Without a `loot_pool` the menu is an ordinary, fully interactive chest menu. Without `storage` it keeps
nothing: it is backed by fresh slots each time, and whatever is left in them goes back to the player when the
menu closes — or drops at their feet if there is no room.

## Keeping what it holds

Give a menu `storage` and what it holds is saved with the world — a backpack item, a bank, a shared stash:

```json
{
  "type": "CUSTOM_MENU",
  "menu_config": {
    "title": "Backpack",
    "rows": 2,
    "storage": "player"
  }
}
```

`storage` is either just the scope, as above, or an object:

```json
"storage": { "scope": "shared", "key": "examplepack:guild_bank" }
```

| Field | Default | Meaning |
| --- | --- | --- |
| `scope` | `player` | `player` gives every player a store of their own. `shared` is one store for the whole world, and everyone who has it open sees the others' changes at once, as at a chest. |
| `key` | the owner's id | Which store this is. Left out, it is the id of the item or block whose `menu_config` this is. An `open_crate` action's inline `menu` has no owner, so it must name a `key` — without one it keeps nothing, and a warning is logged. |

Menus and [screens](./Guis.md#keeping-what-the-slots-hold) naming the same key and scope open the same store,
so a block in town and a backpack item can both reach one bank.

* A store belongs to the world, not to a block. Every block with this `menu_config` opens the same store; for a
  block that holds its own items where it stands, use the block's [`container` behaviour](./Blocks.md#containers).
* A store only ever grows. A menu with fewer rows shows just its own slots and leaves the rest saved, so
  cutting rows never deletes what players put there.
* A crate — a menu with a `loot_pool` — never keeps anything, and its `storage` is ignored.

## Crates

Add a `loot_pool` and the item becomes a crate: using it rolls the pool once, consumes the item, and
either shows the results or hands them straight over.

```json
{
  "type": "CUSTOM_MENU",
  "menu_config": {
    "title": "<gold>Treasure Crate",
    "rows": 1,
    "loot_pool": {
      "mode": "PREVIEW",
      "rolls": 3,
      "unique": true,
      "consume": true,
      "entries": [
        { "item": "minecraft:diamond", "weight": 1, "min_count": 1, "max_count": 3 },
        { "item": "minecraft:gold_ingot", "weight": 5, "min_count": 4, "max_count": 12 },
        { "item": "minecraft:iron_ingot", "weight": 20, "min_count": 8, "max_count": 16 },
        {
          "item": {
            "id": "minecraft:netherite_sword",
            "components": { "minecraft:enchantments": { "minecraft:sharpness": 5 } }
          },
          "weight": 1,
          "chance": 0.25
        }
      ]
    }
  }
}
```

| Field | Required | Meaning |
| --- | --- | --- |
| `mode` | no | `PREVIEW` (default), `INSTANT` or `CLAIM`. Uppercase, matched exactly — an unrecognised value falls back to `PREVIEW`. |
| `rolls` | no | How many times to draw from the pool. Defaults to 1. |
| `unique` | no | Default `true`. A roll cannot pick an entry an earlier roll already picked. |
| `consume` | no | Default `true`. Shrinks the used stack by one, unless the player is in creative. |
| `entries` | yes | The pool. An empty or missing list leaves the menu as a plain chest menu. |
| `reveal_ticks` | no | Ticks between rewards appearing in a `PREVIEW` menu, so they are revealed one at a time. Default `0`: all at once. Capped at `100`. |
| `reveal_sound` | no | A sound played as each reward appears, its pitch rising through the roll. |
| `reward_slots` | no | Which slots the rewards land in, in reveal order, counted from 0. Default: the menu's first slots. |
| `reveal_order` | no | `IN_ORDER` (default) fills those slots in order; `RANDOM` scatters the rewards across them. |
| `open_sound` | no | Played once as the menu opens. |
| `finish_sound` | no | Played once as the last reward lands. |
| `loot_table` | no | A vanilla loot table to roll instead of `entries`. See [Rolling a loot table](#rolling-a-loot-table). |
| `preview_items` | no | What the screen cycles through while rewards are on their way, for a `loot_table` crate whose contents cannot be listed. |

An entry may also carry its own `reveal_sound`, which replaces the pool's for that reward — so a rare drop
can announce itself.

### Modes

* **`PREVIEW`** — opens a read-only menu holding the rolled rewards, and gives them to the player when
  the menu closes. **Every click is rejected**, including clicks in the player's own inventory, because
  a shift-click or drag could otherwise push items into the reward slots. Rewards that do not fit in the
  inventory are dropped at the player's feet. If the player disconnects with the menu open the rewards
  are still granted.
* **`INSTANT`** — no menu at all. The rewards go straight to the inventory, and overflow is dropped.
* **`CLAIM`** — a menu the player takes the rewards out of themselves. The reward slots refuse anything being
  put back in, and whatever is left is handed over when the menu closes, so nothing is lost either way. It
  always opens Obsidian's own screen, because vanilla's chest menu cannot refuse items being placed in it.

In `PREVIEW` mode the menu needs enough slots to show the rewards: more rolls than `rows * 9` logs a
warning and the extras are discarded.

### Revealing the rewards

By default a `PREVIEW` menu opens with everything already in it. `reveal_ticks` paces it instead, so the
rewards drop in one at a time while the player watches:

```json
"loot_pool": {
  "mode": "PREVIEW",
  "rolls": 3,
  "reveal_ticks": 8,
  "reveal_sound": "minecraft:block.note_block.bell",
  "entries": [...]
}
```

Each reward appears `reveal_ticks` ticks after the last — 20 ticks to the second — and `reveal_sound`
chimes as it lands, a little higher each time. The server decides and places every reward, so the pacing
looks the same to every client and needs nothing of the pack on the player's side.

`reward_slots` says where they land, in reveal order, so three rewards can sit in the middle of a row
instead of filling it from the left:

```json
"loot_pool": { "rolls": 3, "reveal_ticks": 10, "reward_slots": [3, 4, 5], "entries": [...] }
```

Slots are counted from 0, left to right and top to bottom. A slot outside the menu, or named twice, falls
back to the next free one, so a careless list costs the player nothing. The screen is told the same plan,
so the slots that wait are exactly the ones the server is going to fill.

On a crate with its own [`gui`](./ScreenStyle.md) the screen animates the wait as well:
by default a waiting slot **cycles through the items the pool might give**, dimmed, and the real reward
**lands with a bounce and a ring**. Both halves are configurable — `CYCLE`, `PULSE` or `HIDDEN` while
waiting, and `BOUNCE`, `DROP`, `SPIN`, `FLASH` or `NONE` on arrival — under
[`gui.animation`](./ScreenStyle.md#reveal-animations):

```json
"gui": { "preset": "obsidian:dark", "animation": { "landing": "SPIN", "landing_millis": 400 } }
```

The cycling is a flourish over the pool's item list, which the server sends when the menu opens — it
never decides or previews what the player will get.

A crate without a `gui` opens on vanilla's chest screen, which Obsidian cannot animate; its rewards still
appear one at a time with the sound.

Closing the menu part-way through still hands over **everything** the crate rolled, revealed or not, so
a slow reveal never costs the player rewards. The pacing is only worth setting on `PREVIEW`; `INSTANT`
opens no menu to reveal anything in.

### Rolling a loot table

A crate can hand its rolling to vanilla instead of listing entries:

```json
"loot_pool": {
  "mode": "PREVIEW",
  "loot_table": "minecraft:chests/simple_dungeon",
  "reveal_ticks": 8,
  "preview_items": ["minecraft:gold_ingot", "minecraft:iron_ingot", "minecraft:bread"],
  "entries": []
}
```

The table decides how much it gives, so `rolls`, `unique` and each entry's `chance` no longer apply —
`consume`, the pacing, the sounds and `reward_slots` still do. It is rolled with the player's own luck and
their position as the loot context, the way a chest is. A table that does not exist is reported in the log
and gives nothing.

A loot table's contents cannot be listed ahead of time, so a waiting slot has nothing to cycle through
unless the pack names some items in `preview_items`; otherwise use `"waiting": "PULSE"` for that crate.

### Entries

| Field | Required | Meaning |
| --- | --- | --- |
| `item` | yes | An [item stack](./ItemStack.md) — a bare id string, or the object form with `count` and `components`. Read when the crate is rolled, so components can name a data pack's enchantments. |
| `weight` | no | Relative chance of being drawn. Defaults to 1. Entries with a weight of 0 or less are ignored. |
| `chance` | no | 0.0–1.0, applied *after* the entry is drawn. Defaults to 1.0. |
| `min_count` / `max_count` | no | Random stack size. Without either one, the stack's own `count` is used. Clamped to the item's max stack size. |

Weights are relative to the other entries in the pool, not out of 100 — in the example above iron is
drawn 20 times as often as diamond.

`chance` and `weight` do different jobs and stack: `weight` decides *which* entry a roll draws, `chance`
decides whether that draw actually produces anything. A drawn entry that fails its `chance` roll yields
nothing for that roll — it does not re-draw. That is the way to make a rare entry that sometimes leaves
a slot empty, rather than one that simply comes up less often.

## Crate blocks and keys

Put the pool on the **block**, not on the key. One key then opens many crates, and re-tuning a crate's
rewards is one file rather than every key that can open it.

The block carries the crate; the key carries only the permission to open it:

```json
// block/vault.json
{
  "menu_config": {
    "title": "Vault",
    "rows": 1,
    "loot_pool": { "rolls": 2, "consume": false, "entries": [ ... ] }
  }
}
```

```json
// item/keycard.json
{
  "events": {
    "use_on": [
      {
        "action": "open_crate",
        "conditions": [
          { "condition": "block_is", "block": "examplepack:vault" },
          { "condition": "has_item", "item": "examplepack:keycard", "consume": true,
            "message": "Access denied" }
        ]
      }
    ]
  }
}
```

Note `"consume": false` on the block's pool. **A crate read off a block never touches what the player is
holding** — consuming the key is the `has_item` condition's job, which is why it can also say why it
failed. `consume` on a pool only means anything for a crate item eating itself, or an inline `menu` on
the action.

Reading the crate from the block also means the key needs no knowledge of the rewards, so the same
keycard works on a wooden crate and a netherite one.

## Gotchas

* An entry whose `item` fails to parse decodes to an **empty stack** and is silently skipped, per the
  usual [item stack](./ItemStack.md) behaviour.
* `unique: true` with more `rolls` than entries stops early — a roll cannot draw from an empty pool.
* If the item also sets `use_actions.right_click_actions` to `open_gui` or `open_url`, that screen wins
  and `menu_config` is skipped; the two do not both open.
* A crate opened from a block ignores its pool's `consume`. Only an item crate, or an inline `menu` on an
  `open_crate` action, can consume the held stack.

## See also

* [Items](./Items.md) — the item format itself.
* [Item Types](./ItemTypes.md) — where `CUSTOM_MENU` is listed.
* [Item Stacks](./ItemStack.md) — the `item` field of an entry.
