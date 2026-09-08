# Portals

A portal linking two dimensions: the frame that holds it, the item that lights it, and where it goes.

Obsidian does **not** create the dimension. That is a vanilla worldgen file in the pack's
[`data` directory](../PackStructure.md#assets-and-data). What a portal definition adds is the runtime
half — recognising a frame, lighting it, carrying entities through, and building the portal on the far
side so they can get back.

## Where it goes

```
obsidian_addons/ExamplePack/content/examplepack/world/portal/cheese.json
```

The file name is the portal id. It registers no block of its own — the block that fills the frame is one
the pack declares in [`block/`](./Blocks.md) and names here.

For a small copyable comparison of independent portal variants, see
[Examples/PortalVariants](../Examples/PortalVariants/README.md). For a portal tied to a staged event
and ritual altar, see [Examples/AdvancedRift](../Examples/AdvancedRift/README.md).

## Example

```json
{
  "block": "examplepack:cheese_portal_block",
  "frame": "examplepack:cheese_block",
  "ignition": "minecraft:flint_and_steel",
  "dimension": "examplepack:cheese_dimension",
  "return_dimension": "minecraft:overworld",
  "scale": 1.0,
  "delay": 80
}
```

Build a frame out of cheese blocks, light it with flint and steel, stand in it for four seconds, and
arrive in the cheese dimension.

## Fields

| Field | Default | Meaning |
| --- | --- | --- |
| `block` | required | The block that fills the lit frame. Also accepted as `portal_block`. See [The portal block](#the-portal-block). |
| `frame` | required | The block the frame is built from. |
| `ignition` | — | The item that lights the frame. Without one, nothing can light it. |
| `dimension` | required | The dimension the portal leads to. |
| `return_dimension` | `minecraft:overworld` | Where a portal in `dimension` leads back to. |
| `scale` | `1.0` | Coordinate scaling on the way out, inverted coming back. The Nether's is `0.125`. |
| `delay` | `80` | Ticks an entity must stand in the portal before it travels. |
| `confusion` | `true` | Whether standing in it applies vanilla's nausea-and-wobble. |
| `sound` | — | Played when a frame is lit. |
| `min_width`, `max_width` | `2`, `21` | Allowed width of the opening. |
| `min_height`, `max_height` | `3`, `21` | Allowed height of the opening. |
| `stability` | — | Optional server-side lifecycle that decays and swaps portal variants. See [Stability](#stability). |
| `one_way` | `false` | Whether it only carries travellers out. See [One-way portals](#one-way-portals). |
| `uses` | `0` | Travellers it carries before closing itself. `0` leaves it open. |
| `free_standing` | — | Lets it exist with no frame, as a flat surface. See [Free-standing portals](#free-standing-portals). |

## One-way portals

`one_way` makes a portal a door that only opens outwards. A portal of that kind standing in its own
`dimension` does nothing at all — it is scenery — and travelling through one builds nothing on the far
side, because there is no way back to build. The traveller simply arrives at the mapped position.

That is the shape for a banishment, a one-shot escape, or a place a pack wants people to leave by some
other route than the one they arrived through.

## Closing after use

`uses` closes a portal once it has carried that many travellers. It works on both forms and on its own
— a portal needs no `stability` to use it — and it leaves behind whatever `stability.collapse_block`
names, or air when there is no `stability` block to name one.

```json
{ "uses": 1 }
```

A portal with `uses: 1` is a single journey: the first traveller through closes it behind them. Each
traveller counts once, when they actually arrive; a portal that refused to carry someone (a one-way
portal on its far side, or one whose dimension is missing) has not been used.

## Free-standing portals

`free_standing` lets a portal exist with no frame, no blocks and no ground: an entity drawing one flat
surface, which can be put anywhere — mid-air, over water, inside a room. Walking into it works exactly
as walking into a framed one does, with the same `delay`, `confusion` and sound.

```json
{
  "free_standing": {
    "width": 2.0,
    "height": 3.0,
    "texture": "examplepack:block/rift",
    "billboard": "CENTER",
    "full_bright": true,
    "link_back": true
  }
}
```

| Field | Default | Meaning |
| --- | --- | --- |
| `width`, `height` | `1.0`, `2.0` | The size of the surface, and of the space that carries travellers. 0.25–16. |
| `texture` | — | The texture drawn on it. Without one the portal is invisible but still works. |
| `billboard` | `CENTER` | How it turns. See below. |
| `full_bright` | `true` | Whether it is drawn glowing, the way a lit portal looks. |
| `link_back` | `true` | Whether travelling through it puts a matching one on the far side. |
| `open_ticks` | `20` | How long it takes to tear open. `0` opens it instantly. |
| `close_ticks` | `20` | How long it takes to close once its job is done. |
| `break_ticks` | `10` | How long a collapse takes. |
| `particle` | — | Emitted across the surface while it stands open. |
| `open_particle`, `close_particle`, `break_particle` | — | A burst at each of those moments. |
| `open_sound`, `close_sound`, `break_sound` | — | Played once at each of those moments. |
| `ambient_sound` | — | Looped while it stands open, following it and fading with distance. |

`billboard` chooses how the surface faces:

| Mode | Behaviour |
| --- | --- |
| `CENTER` | Always faces whoever is looking at it, tipping with their view. |
| `VERTICAL` | Turns to face the viewer but stays upright. |
| `FIXED` | Never turns. A flat pane facing the way it was placed, which you can walk around and see edge-on. |

A free-standing portal is an ordinary entity, so it is saved with its chunk: unlike the block form it
needs nothing written to the level to survive a restart. `stability` still applies to it as a countdown
— when it runs out the portal collapses — but `variants` do not, since there is no block to swap.

### Opening, closing and collapsing

A portal is in one of four states, and the surface is drawn from whichever it is in:

| State | What it looks like | What it does |
| --- | --- | --- |
| Opening | Tears open: a slit that grows tall, then widens | Carries nobody yet |
| Open | The full surface | Carries travellers |
| Closing | Shrinks back to a slit and fades | Carries nobody |
| Collapsing | Flares outward and fades | Carries nobody |

The distinction between closing and collapsing is what happened to it: a portal that has spent its last
[use](#closing-after-use) *closes*, and one whose `stability` ran out *collapses*. Each has its own
duration, sound and particle burst, so a rift that runs its course and one that fails can look and
sound completely different.

**A portal that is shutting carries nobody.** It goes on existing until its animation finishes, so
walking into one that is visibly closing does nothing at all rather than teleporting you at the last
moment.

A portal reloaded from a save comes back open, whatever it was in the middle of: the moment it was
caught in has passed, and resuming half an animation across a restart would be stranger than not.

```json
{
  "free_standing": {
    "texture": "examplepack:block/rift",
    "open_ticks": 30,
    "break_ticks": 8,
    "particle": "minecraft:portal",
    "open_sound": "examplepack:rift_open",
    "break_sound": "examplepack:rift_collapse",
    "ambient_sound": "examplepack:rift_hum"
  }
}
```

`ambient_sound` is a real loop that follows the portal, fades with distance and stops the moment it
starts to close — not a sound replayed on a timer. Pack-supplied sound ids work for all four; they are
registered as the portal loads, so a pack ships them in its own `sounds.json` like any other sound.

An event can tear one open where it stands:

```json
{ "action": "place_portal", "portal": "examplepack:rift", "y": 1, "yaw": 90 }
```

`x`, `y` and `z` offset it from the event's position, and `yaw` is the direction a `FIXED` surface
faces. That, a world event and `uses` are all a rift needs: something opens, people go through, it
closes behind them.

## Stability

A portal can own a stability value. It starts when the frame is lit, loses `decay` points every
`interval` ticks, changes to the highest matching variant threshold, and collapses when it reaches
zero.

```json
{
  "stability": {
    "max": 100,
    "decay": 1,
    "interval": 40,
    "collapse_block": "minecraft:air",
    "variants": [
      {
        "threshold": 75,
        "block": "examplepack:unstable_portal"
      },
      {
        "threshold": 40,
        "block": "examplepack:critical_portal"
      },
      {
        "threshold": 1,
        "block": "examplepack:collapsing_portal"
      }
    ]
  }
}
```

`initial` may start a portal below `max`; when it is omitted, a new portal starts full. A variant only
changes the block filling the frame — destination, travel delay, and confusion remain those of the
parent portal definition. The variant blocks are bound to that same portal definition, so travel keeps
working while the appearance changes.

### Loading and restarts

Stability is saved with the level, so a portal that was halfway through decaying carries on where it
left off after a restart rather than standing open for ever.

A portal decays only while its chunks are loaded. A rift left behind in an unvisited corner of the
world is not counting down, and it is not judged to be broken either — the blocks are only read where
somebody could actually have changed them. In practice this means a timer measures the time players
spend near the portal, which is usually what a pack wants.

Events can open a framed portal with `{ "action": "open_portal", "portal": "examplepack:rift" }` and
set its current value with `{ "action": "set_portal_stability", "value": 40 }`. These actions use the
event's position, which makes a ritual pattern a natural portal anchor.

## The portal block

The block that fills a lit frame is an ordinary [block](./Blocks.md) the pack declares:

```json
{
  "information": {
    "name": "Cheese Portal",
    "block_properties": {
      "collidable": false,
      "luminance": 11,
      "hardness": -1.0,
      "resistance": 3600000.0
    }
  },
  "rendering": { "model": "examplepack:block/cheese_portal" }
}
```

Everything about how it looks and behaves is declared there, not in the portal file — model, texture,
light, sounds, collision, particles. The portal definition only says what it *does*.

Give it the `horizontal_axis` vanilla property if the model should turn with the frame:

```json
{ "information": { "vanilla_properties": ["horizontal_axis"] } }
```

Obsidian sets `axis` when it fills a frame if the block has that property, and leaves it alone if it
does not — a symmetrical model looks the same either way and needs no property.

Make it unbreakable and non-collidable, as vanilla's portals are, or players will walk into a wall and
be able to mine the portal out.

## The frame

The frame works like a nether portal's: a rectangular hole walled in on both sides, along the top and
along the bottom, standing on either horizontal axis. The corners are not checked, so a frame can be
built with or without them.

Lighting is a right-click with `ignition` on a **frame block**; the search starts from the face that was
clicked. Air and fire both count as an empty opening, so flint and steel works even though it drops fire
on the way in.

Both axes are tried, X first. A frame that would be valid on both is registered on X.

## Travel

Standing in the portal for `delay` ticks moves the entity. Which way depends on where it already is: a
portal standing in `dimension` leads back to `return_dimension`, and one anywhere else leads out to
`dimension`. The same definition, and the same block, serve both directions.

The destination is the entity's position with X and Z multiplied by `scale` going out, and divided by it
coming back. Y is kept. Because the mapping is deterministic, going back through the far portal lands
near where you left.

### The far side

On arrival, Obsidian looks for a portal block of the same kind within 16 blocks vertically of the mapped
position. If it finds none, it **builds one**: a minimum-size frame out of `frame`, standing on the
surface at that column, filled with portal blocks.

That is deliberately simpler than vanilla's nether linking, which searches a wide area and can drop you
somewhere surprising. The trade-off is that two portals built close together in one dimension can map to
the same spot in the other and end up sharing a far-side portal.

## Dimension files

`dimension` names a dimension the pack ships as ordinary worldgen data:

```
obsidian_addons/ExamplePack/data/examplepack/dimension/cheese_dimension.json
```

```json
{
  "type": "examplepack:cheese_dimension_type",
  "generator": {
    "type": "minecraft:noise",
    "settings": "minecraft:overworld",
    "biome_source": {
      "type": "minecraft:fixed",
      "biome": "minecraft:plains"
    }
  }
}
```

with the dimension type beside it in `data/examplepack/dimension_type/`. Those are vanilla formats and
vanilla's rules apply — in particular, **a dimension has to exist when the world is created**; adding one
to an existing world does not generate it.

A portal naming a dimension that does not exist logs a warning and refuses to travel; the block still
stands.

## See also

* [Blocks](./Blocks.md) — the portal block and the frame block.
* [World Events](./WorldEvents.md#rifts) — combining a portal with an event to make a rift.
* [Pack Structure](../PackStructure.md#assets-and-data) — where the dimension files go.
* [Biome Modifications](./BiomeModifications.md) — changing what generates in a dimension.
