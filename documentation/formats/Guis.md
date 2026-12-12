# Screens

A pack can define a screen of its own — slots, buttons and labels — and open it for a player. Screens live
in `content/<namespace>/gui/<name>.json` and are opened by the [`open_screen`](./Events.md) event action.

```
obsidian_addons/ExamplePack/content/examplepack/gui/quest_board.json
```

```json
{
  "title": "<gold>Quest Board",
  "style": { "preset": "obsidian:dark", "animation": { "open": "GROW" } },
  "widgets": [
    { "id": "accept", "type": "button", "button_type": "basic", "text": "Accept",
      "position": { "x": 34, "y": 40, "width": 108, "height": 20 } }
  ],
  "events": {
    "accept": [
      { "action": "send_message", "message": "<green>Quest accepted." },
      { "action": "give_item", "item": "minecraft:map" }
    ]
  }
}
```

Opening it:

```json
{ "action": "open_screen", "gui": "examplepack:quest_board" }
```

| Field | Default | Meaning |
| --- | --- | --- |
| `title` | — | The heading, as a [name](./Names.md) — `<gold>` and friends work. |
| `style` | `obsidian:vanilla` | The [screen style](./ScreenStyle.md) it is drawn in. Also accepted spelled `gui`. |
| `texture` | — | A panel sprite drawn as it always was, for a screen that has its own artwork. A style that sets `textures.panel` takes over. |
| `texture_width` / `texture_height` | `176` / `166` | The panel's size, unless the style names a `size` of its own. |
| `slots` | none | The screen's own slots, which also decide how many stacks it holds. Each is `{ "type", "x", "y" }`, with `type` either `standard` or `filtered`. |
| `widgets` | none | The buttons and labels. See below. |
| `events` | none | What each widget does, keyed by its `id`. Same action lists as an item's or block's `events`. |
| `storage` | none | Keeps what the slots hold after the screen closes. See [Keeping what the slots hold](#keeping-what-the-slots-hold). |

## Widgets

| Field | Meaning |
| --- | --- |
| `id` | What the widget is called. A click names it, and `events.<id>` is what it runs. A widget with no `id` does nothing. |
| `type` | `button` or `string` (a plain label). |
| `position` | `{ "x", "y", "width", "height" }`, in panel pixels. |
| `text` | The label on a button, or the text of a `string`. Takes tags, so `"<gold>Accept"` colours it — a button's colour comes from its text, not from a colour field. |
| `button_type` | `basic` (default), `image` or `text`. |
| `widget_sprites` | The sprites an `image` button uses. |
| `has_text` | Whether an `image` button also draws its `text`. |

Static text and pictures that are not clickable are better written as the style's
[decorations](./ScreenStyle.md#decorations), which take colours, centring and tooltips.

## How a click is handled

Clicking a button sends the server **only** the menu and the widget's name. The server finds that widget
in the screen it opened, and runs the actions that screen lists for it — so a client cannot ask for an
action the screen does not have, and a screen's actions are always the pack's own.

Actions run with the player as their context, which is what the player actions need; a positional action
such as `place_block` has no block to act on and is skipped with a warning.

## Filtered slots

A slot of type `filtered` takes only the item its `filter` names:

```json
{ "type": "filtered", "x": 80, "y": 20, "filter": "minecraft:diamond" }
```

Both halves of the menu enforce it, so the client does not offer a placement the server will undo.

## Keeping what the slots hold

Without `storage`, a screen's slots live as long as the screen is open, the way a crafting grid's do, and
whatever is left in them goes back to the player when it closes — or drops at their feet if there is no room.

With `storage`, what the slots hold is saved with the world and is there the next time the screen opens:

```json
{
  "title": "Backpack",
  "storage": "player",
  "slots": [
    { "type": "standard", "x": 62, "y": 20 },
    { "type": "standard", "x": 80, "y": 20 },
    { "type": "standard", "x": 98, "y": 20 }
  ]
}
```

`storage` is either just the scope, as above, or an object:

```json
"storage": { "scope": "shared", "key": "examplepack:guild_bank" }
```

| Field | Default | Meaning |
| --- | --- | --- |
| `scope` | `player` | `player` gives every player a store of their own. `shared` is one store for the whole world, and everyone who has it open sees the others' changes at once, as at a chest. |
| `key` | the screen's id | Which store this is. Screens — and [menus](./CustomMenu.md#keeping-what-it-holds) — naming the same key and scope open the same store, so one stash can be reached from several screens. |

A store only ever grows. Opening it on a screen with fewer slots shows just those slots and leaves the rest
saved, so cutting slots from a screen never deletes what players put there. An item that cannot be read when
the world loads — one from a mod that has since been removed — is dropped from its store and logged.

A store belongs to the world, not to a block: a screen opened from a block shows the same store wherever that
block is. For a block that holds its own items in the world, use the block's
[`container` behaviour](./Blocks.md#containers) instead.

## Opening one to test

`/obsidian screen <id> [player]` opens a screen the proper way, through the server, so its slots hold
items and its buttons run their actions. It needs the same permission as Obsidian's other authoring
commands.

`/opengui <id>` draws one locally instead, to look at a layout without a server menu behind it. **Nothing
in a preview can be clicked** — its slots stay empty and its buttons do nothing — because the menu id is
not one the server handed out, and clicking would reach whatever menu really holds that id.

## See also

* [Screen styles](./ScreenStyle.md) — the look, shared with stations, containers and crates.
* [Menu Config](./CustomMenu.md) — chest-shaped menus and crates, which need no widgets.
* [Events](./Events.md) — the actions a button can run.
