# World Events

A staged event with a boss bar: a fight, a siege, a countdown, a ritual that takes a while.

Usually something fires the `start_event` action — a [pattern](./Patterns.md) being activated, a block
being clicked, an item being used — so most events need no trigger of their own. An event that should
happen *to* players rather than be set off by them declares [`start_when`](#starting-itself) instead.

## Where it goes

```
obsidian_addons/ExamplePack/content/examplepack/world/event/cheese_siege.json
```

The file name is the event id.

For a complete copyable pack, see [Examples/WorldEvents](../Examples/WorldEvents/README.md). It uses
vanilla mobs and items, so it needs no custom assets. [Examples/AdvancedRift](../Examples/AdvancedRift/README.md)
shows the portal and repeating-event form of a rift.

## Example

```json
{
  "name": "The Cheese Siege",
  "radius": 64,
  "bar": { "color": "yellow", "overlay": "notched_10", "boss_music": true },
  "stages": [
    {
      "name": "First Wave",
      "wave": {
        "spawns": [{ "entity": "examplepack:cheese_zombie", "count": 5 }],
        "spread": 12,
        "per_player": 0.5
      },
      "advance_when": { "wave_cleared": true }
    },
    {
      "name": "Calm Before",
      "advance_when": { "duration": 200 }
    },
    {
      "name": "The Wyrm",
      "wave": {
        "spawns": [{ "entity": "examplepack:cheese_wyrm", "count": 1 }],
        "spread": 4
      },
      "advance_when": { "wave_cleared": true }
    }
  ],
  "events": {
    "on_complete": [
      { "action": "spawn_loot", "loot_table": "examplepack:siege_reward" }
    ]
  }
}
```

Starting it from a [pattern](./Patterns.md):

```json
{ "events": { "on_activate": [{ "action": "start_event", "event": "examplepack:cheese_siege" }] } }
```

## Fields

| Field | Default | Meaning |
| --- | --- | --- |
| `name` | file name | The bar's title. Stages may override it. See [Names](./Names.md). |
| `bar` | — | How the bar looks. See [The bar](#the-bar). |
| `radius` | `64` | How close a player must be to see the bar and count towards the event, in blocks. |
| `stages` | — | The stages, run in order. See [Stages](#stages). |
| `cancel_when_empty` | `true` | Whether the event ends when the last player leaves the radius. |
| `time_limit` | `0` | Ticks the whole event may run before it is lost. `0` lets it run forever. |
| `fail_when` | — | What else loses it. See [Failing](#failing). |
| `rewards` | — | What the participants get for finishing. See [Rewards](#rewards). |
| `unique` | `false` | Whether only one copy may run per dimension. |
| `cooldown` | `0` | Ticks after it ends before the same event may start again in that dimension. |
| `start_when` | — | Conditions under which it starts itself. See [Starting itself](#starting-itself). |
| `arena` | — | What it imposes on the world while it runs. See [The arena](#the-arena). |
| `persist` | `false` | Whether a running copy survives a restart. See [Surviving a restart](#surviving-a-restart). |
| `events` | — | `on_start`, `on_complete`, `on_cancel`, `on_fail`. See [Participants](#participants). |

### The bar

| Field | Default | Meaning |
| --- | --- | --- |
| `color` | `white` | `pink`, `blue`, `red`, `green`, `yellow`, `purple` or `white`. |
| `overlay` | `progress` | `progress`, `notched_6`, `notched_10`, `notched_12` or `notched_20`. |
| `darken_sky` | `false` | Dims the sky, as the Wither does. |
| `boss_music` | `false` | Plays the boss music. |
| `fog` | `false` | Adds the boss fog. |

An unrecognised colour or overlay falls back to the default rather than failing the event.

## Stages

Each stage may run actions as it begins and as it ends, and says what advances it:

| Field | Meaning |
| --- | --- |
| `name` | Overrides the bar's title while this stage runs. |
| `wave` | Mobs spawned as the stage begins. See [Waves](#waves). |
| `repeat` | How many times the stage runs before moving on. `0` or less runs it forever. |
| `bar` | Overrides the event's bar while this stage runs — same fields as [the bar](#the-bar). |
| `on_enter` | Actions run as the stage begins. |
| `on_exit` | Actions run as the stage ends, however it ended. |
| `advance_when` | What ends the stage. Also accepted as `until`. |

### advance_when

| Field | Meaning |
| --- | --- |
| `duration` | Ticks the stage lasts. |
| `wave_cleared` | `true` ends the stage once this stage's own wave is gone. |
| `kills` | `{ "entity": "<id>", "count": n }` — entities of that kind that must die inside the radius. |

Declaring **none of them** makes the stage manual: it runs until something fires `advance_event`. That is
how a stage waits on something the format cannot express — a lever pulled, a block placed, a
[pattern](./Patterns.md) completed.

`kills` only counts deaths inside the event's `radius`, so a player farming that mob elsewhere does not
advance the fight. For a wave the stage spawned itself, prefer `wave_cleared` — see below.

## Waves

A stage can spawn its own mobs, scattered around the origin:

```json
{
  "name": "First Wave",
  "wave": {
    "spawns": [
      { "entity": "examplepack:cheese_zombie", "count": 5 },
      { "entity": "examplepack:cheese_husk", "count": 2 }
    ],
    "spread": 12,
    "per_player": 0.5
  },
  "advance_when": { "wave_cleared": true }
}
```

| Field | Default | Meaning |
| --- | --- | --- |
| `spawns` | — | What the wave is made of. See [Shaping the mobs](#shaping-the-mobs). |
| `spread` | `8` | How far from the origin mobs scatter, in blocks. `0` puts them all on it. |
| `per_player` | `0.0` | Extra mobs per player beyond the first, as a fraction. |
| `spawn_attempts` | `16` | Placements tried per mob before giving up on that one. |
| `interval` | `0` | Ticks between mobs arriving. `0` spawns the wave at once. |
| `track_health` | `false` | Whether the bar follows the wave's health instead of its headcount. |
| `despawn_on_end` | `true` | Whether mobs still alive when the event ends are removed with it. |

Each mob is placed at a random spot within `spread`, on the surface, needing two blocks of clear space.
A mob that finds nowhere in `spawn_attempts` tries is simply not spawned — a wave in a cramped place is
smaller, not stuck.

### Shaping the mobs

A spawn entry is more than an id and a count — armour, stats, effects and a name all belong to it, which
is what makes wave three different from wave one:

```json
{
  "spawns": [
    {
      "entity": "minecraft:zombie",
      "count": 6,
      "name": "Siege Ghoul",
      "name_visible": false,
      "equipment": {
        "head": "minecraft:iron_helmet",
        "mainhand": {
          "id": "examplepack:cheese_cleaver",
          "components": { "minecraft:enchantments": { "minecraft:sharpness": 2 } }
        }
      },
      "attributes": {
        "minecraft:max_health": 40,
        "minecraft:movement_speed": 0.3
      },
      "effects": [
        { "effect": "minecraft:fire_resistance", "duration": 12000 }
      ]
    }
  ]
}
```

| Field | Default | Meaning |
| --- | --- | --- |
| `entity` | required | The entity to spawn. |
| `count` | `1` | How many, before `per_player` scaling. |
| `name` | — | A name shown above the mob. See [Names](./Names.md). |
| `name_visible` | `false` | Whether the name always shows rather than only when looked at. |
| `equipment` | — | Slot → [item stack](./ItemStack.md), so gear can be enchanted or named. `head`, `chest`, `legs`, `feet`, `mainhand`, `offhand`, `body`. |
| `attributes` | — | Attribute id → base value. |
| `effects` | — | [Effects](./EffectInstances.md) applied on spawn. |
| `persistent` | `true` | Whether the mob refuses to despawn. |
| `finalize_spawn` | `true` | Whether vanilla gives it the usual random gear and variant for the difficulty. |
| `guard` | `false` | Whether the mob is being **protected** rather than fought. See [Guards](#guards). |

Slot names are forgiving — `helmet`, `chestplate`, `leggings`, `boots`, `main_hand` and `off_hand` all
land where you would expect.

Raising `minecraft:max_health` also heals the mob to it, so a 40-health zombie spawns at 40 rather than
looking half-dead. `finalize_spawn` runs **before** the rest, so anything declared here wins over
vanilla's randomisation; turn it off for a mob that should have exactly what you gave it and nothing
else.

`persistent` defaults on for a reason: a wave mob that wanders off and despawns would otherwise leave a
`wave_cleared` stage that can never finish.

The same block of fields works on the `spawn_entity` [action](../Events.md), so a mob described for a
wave can be summoned anywhere without being described twice.

### wave_cleared vs kills

These look similar and are not:

* `wave_cleared` tracks **the mobs this wave actually spawned**. It ends when they are gone — killed,
  despawned, or removed by a command.
* `kills` counts **deaths of a type** inside the radius, whoever spawned them.

For a wave the stage spawned, `wave_cleared` is almost always what you want. With `kills`, a player
killing naturally-spawned mobs of the same kind nearby advances your siege, which is rarely intended.
`kills` is for the other case: "kill 10 of something that was already there".

### Scaling with players

`per_player` multiplies the declared count by `1 + per_player × (players − 1)`, counting players in
range when the wave spawns. At `0.5`, three players get double the mobs. It never scales below the
declared count.

Players who join after the wave has spawned do not make it bigger — the count is fixed at spawn.

### Trickling them in

`interval` spaces the arrivals out instead of dropping the whole wave at once:

```json
{ "wave": { "spawns": [{ "entity": "minecraft:zombie", "count": 20 }], "interval": 10 } }
```

Twenty zombies, one every half second. The wave's size is fixed when the stage begins, so the bar
measures against the full twenty from the first tick, and the stage cannot finish early just because
the first few died before the rest arrived.

A mob that finds nowhere to stand is dropped from the wave's size too, so a wave that cannot fully
spawn still finishes.

### Repeating a stage

`repeat` runs the same stage again instead of moving on — three escalating waves need three stages, but
three *identical* waves need one:

```json
{ "wave": { "spawns": [{ "entity": "minecraft:zombie", "count": 4 }] },
  "advance_when": { "wave_cleared": true },
  "repeat": 3 }
```

`repeat: 0` (or any negative number) repeats **forever**, until something ends the event. That is the
piece that makes a rift possible — see [Rifts](#rifts).

Each repeat is a fresh run: `on_enter` fires again, the wave spawns again, and the bar resets.

## Rifts

A rift — a tear that opens somewhere, leaks mobs until it is closed, and can be stepped through — needs
no format of its own. It is a [portal](./Portals.md) block, a world event with an endless stage, and the
block's own `on_remove` event tying the two together.

**The rift block** is an ordinary [block](./Blocks.md) that a [portal](./Portals.md) names, so stepping
into it travels. Its `on_remove` closes the event when a player breaks it:

```json
{
  "information": { "name": "Rift", "block_properties": { "collidable": false, "luminance": 10 } },
  "events": {
    "on_remove": [{ "action": "stop_event", "event": "examplepack:rift_breach" }]
  }
}
```

If the event changes the rift into another portal block as its stability falls, keep the `on_remove`
action guarded with a `none_of` condition for every live variant. Replacing one variant with another
fires the old block's removal event too; the guard lets a stage transition continue while still
stopping the event when the portal is actually replaced with air or another block.

**The event** places the block when it starts, leaks mobs forever, and clears the block when it ends:

```json
{
  "name": "Rift Breach",
  "radius": 32,
  "unique": true,
  "bar": { "color": "purple", "fog": true },
  "stages": [
    {
      "wave": {
        "spawns": [{ "entity": "examplepack:rift_spawn", "count": 3, "persistent": false }],
        "spread": 6,
        "interval": 60
      },
      "advance_when": { "wave_cleared": true },
      "repeat": 0
    }
  ],
  "events": {
    "on_start":  [{ "action": "set_block", "block": "examplepack:rift" }],
    "on_cancel": [{ "action": "set_block", "block": "minecraft:air" }],
    "on_complete": [{ "action": "set_block", "block": "minecraft:air" }]
  }
}
```

**Opening one** is anything that fires `start_event` — a [pattern](./Patterns.md) built by a player, an
item used, or a block's random tick with a `chance` condition for rifts that open on their own.

For a portal definition with stability settings, an event can clear its anchor and open the framed
portal directly:

```json
{
  "events": {
    "on_start": [
      {
        "action": "set_block",
        "block": "minecraft:air"
      },
      {
        "action": "open_portal",
        "portal": "examplepack:rift"
      }
    ]
  }
}
```

A stage can then call `set_portal_stability` from its own `on_enter` list to move the portal to a
specific threshold as the event progresses.

A rift needs no frame at all if its portal declares a
[free-standing form](./Portals.md#free-standing-portals). `place_portal` tears one open where the event
is, mid-air if that is where the event is:

```json
{ "action": "place_portal", "portal": "examplepack:rift", "y": 1 }
```

Pair it with [`uses`](./Portals.md#closing-after-use) and the rift closes itself behind the people who
went through, with nothing to clean up afterwards.

The pieces each do one thing: the portal handles travel, the event handles the fight, the pattern handles
the summoning, and `on_remove` closes the loop. Note `persistent: false` on the wave — rift spawn should
despawn naturally, unlike the wave mobs a cleared stage depends on.

## Participants

Anyone who has been inside the radius while the event ran is a **participant**, whether or not they are
still there — someone who fought the first wave and died is still owed the reward.

Action lists split by what the action acts on:

* Actions on the **world** — `summon_entity`, `set_block`, `spawn_loot`, `play_sound_at` — run **once**,
  at the event's origin.
* Actions on a **player** — `send_message`, `give_item`, `apply_effect`, `give_experience`,
  `give_experience_levels`, `open_gui` — run **once per participant**.

So the same mechanism gives you announcements and rewards:

```json
{
  "events": {
    "on_start":    [{ "action": "send_message", "message": "The siege begins!" }],
    "on_complete": [
      { "action": "send_message", "message": "The siege is broken." },
      { "action": "give_item", "id": "examplepack:siege_medal" },
      { "action": "spawn_loot", "loot_table": "examplepack:siege_hoard" }
    ]
  }
}
```

Everyone gets the message and the medal; the hoard drops once at the origin.

A participant who has logged out simply misses that action — nothing is held for them.

## Guards

A wave spawn marked `guard: true` is the thing being **protected**, not fought:

```json
{
  "wave": {
    "spawns": [
      { "entity": "minecraft:villager", "guard": true, "name": "Village Elder", "attributes": { "minecraft:max_health": 40 } },
      { "entity": "examplepack:raider", "count": 8 }
    ]
  },
  "advance_when": { "wave_cleared": true }
}
```

Guards differ from ordinary wave mobs in three ways:

* They are **not** part of `wave_cleared` — you do not kill the elder to finish the stage.
* They are **not** scaled by `per_player` — the villager you are protecting does not multiply.
* They are spawned **once for the whole event**, so a `repeat` stage does not stack up villagers.

On their own, guards are just mobs that come along. Pair them with `fail_when.guard_dies` to make
losing them lose the event.

## Failing

`time_limit` gives the event a deadline, and `fail_when` gives it ways to be lost outright:

```json
{
  "time_limit": 6000,
  "fail_when": { "guard_dies": true, "block_broken": true },
  "events": { "on_fail": [{ "action": "send_message", "message": "The elder is dead." }] }
}
```

| Field | Meaning |
| --- | --- |
| `guard_dies` | Every mob marked `guard` has died. An event that spawned none is never lost this way. |
| `block_broken` | The block the event started on has been broken or replaced. |

`block_broken` compares the **block**, not the exact state, so a door opening or a block being
waterlogged is not "broken" — only replacing it is. It pairs with `on_start` placing something: an
altar, a crystal, a beacon that has to survive.

Running out or losing a guard fires **`on_fail`**, which is deliberately not `on_cancel`: being beaten
is a different outcome from everyone walking away, and a pack usually wants to say so differently.

| Ending | Fires | Rewards? |
| --- | --- | --- |
| Last stage finished | `on_complete` | yes |
| `time_limit` ran out, or `fail_when` was met | `on_fail` | no |
| Last player left, or `stop_event` | `on_cancel` | no |

## Rewards

Everyone who was there gets something; the people who did the work get more:

```json
{
  "rewards": {
    "threshold": 3,
    "participation": [
      { "action": "give_item", "id": "minecraft:emerald", "count": 2 },
      { "action": "send_message", "message": "Thanks for standing with us." }
    ],
    "contribution": [{ "action": "give_item", "id": "examplepack:siege_medal" }],
    "top": [{ "action": "give_item", "id": "examplepack:hero_banner" }]
  }
}
```

| Field | Default | Meaning |
| --- | --- | --- |
| `participation` | — | Actions for **every** participant, however little they did. |
| `contribution` | — | Actions for participants who reached `threshold`. |
| `top` | — | Actions for the single highest contributor. Nothing if nobody contributed. |
| `threshold` | `1` | Total contribution points needed to earn the contribution tier. |
| `kill_points` | `1` | Points per killing blow on an event-owned mob; `0` disables kill credit. Range `0–1000`. |

Rewards are given on completion only — a lost event pays nothing beyond whatever `on_fail` chooses.

### What counts as contribution

Contribution is a per-player score for the whole event:

| Activity | Default points | Credited to |
| --- | ---: | --- |
| Kill one of this event's own mobs | `1` | The participant who landed the killing blow. Controlled by `rewards.kill_points`. |
| Deliver an item to a `DELIVERY` objective | `1` per accepted item | The player making the delivery. Excess items and rejected deliveries earn nothing. |
| Progress an `ACTIVATE_PATTERN` objective | `1` per new qualifying position | The player activating the structure. Reusing a credited position earns nothing. |

For delivery and activation objectives, set `contribution_points` to a value from `0` to `1000` to
change the weight; `0` disables that objective's credit. For example, a delivery of four items with
`contribution_points: 2` earns eight points, and a beacon with `contribution_points: 4` earns four.
If one activation progresses several objectives or nearby events, each credits its own accepted progress.

`HOLD_AREA` and `PROCESSING` objectives award no individual points: area progress is shared and
processing may be automated. They accept an omitted or zero `contribution_points` only. Healing,
building and other support still qualify through participation rather than an individual score.

Scores accumulate across stages and repeats. Persisted events save the score with objective progress;
loading a save does not award the saved deliveries or activations again. Existing saved kill counts
remain points, without retroactive credit for older objectives. Totals cap at `2,147,483,647` points.

Ties for `top` go to whichever tied player first became a participant. That order survives saves.
Rewards go to online players at completion; an offline top contributor's prize is not reassigned.
The tiers stack: the top contributor gets participation and top rewards, plus contribution rewards
if their score reaches the threshold.

## Progress

The bar shows the **current stage's** progress, not the whole event's: ticks elapsed against `duration`,
mobs cleared against the wave's size, or kills against `count`. A manual stage sits at zero, since there
is nothing to measure.

`track_health` changes what a wave stage measures — the health left across the wave rather than how many
of it are left. That is what a bar for a single boss wants: a one-mob wave otherwise sits at zero until
the mob dies and then jumps to full.

```json
{
  "wave": { "spawns": [{ "entity": "examplepack:cheese_wyrm" }], "track_health": true },
  "advance_when": { "wave_cleared": true }
}
```

For a whole-event bar instead of a per-stage one, use one long stage and drive it with `advance_event`.

## Actions

Three [event actions](../Events.md) drive events, usable from anywhere that has a position:

| Action | Meaning |
| --- | --- |
| `start_event` | Starts the event at this position. |
| `advance_event` | Ends the current stage of the nearest running copy, beginning the next. |
| `stop_event` | Cancels the nearest running copy, running `on_cancel`. |

All three take an `event` id:

```json
{ "action": "start_event", "event": "examplepack:cheese_siege" }
```

`advance_event` and `stop_event` act on the **nearest** running copy in the same dimension, so two
sieges at two villages do not interfere.

## Several at once

The same event can run in several places at the same time — each `start_event` makes its own instance,
with its own stage, its own progress and its own bar. That is what you want for a siege that can happen
at two villages.

It is not what you want for a world boss. `"unique": true` allows only one copy per dimension: a second
`start_event` while one is running is ignored rather than stacking a second bar on the first.

Two instances started close together still overlap, `unique` or not, since it is a per-dimension rule
rather than a per-position one.

`cooldown` covers the other half of that problem — `unique` stops two running at once, but nothing stops
a player re-triggering the moment one ends. A cooldown in ticks, counted per dimension, makes the event
unavailable for a while after it finishes however it finished.

Both are forgotten when the server stops, along with the running events themselves.

## Starting itself

An event with `start_when` does not wait to be triggered. Every `check_interval` ticks each online
player is considered where they stand; if every condition holds and `chance` comes up, the event starts
there. At most one copy starts per dimension per check, so a party standing together cannot roll the
dice once each and start five sieges on one spot.

```json
{
  "start_when": {
    "dimensions": ["minecraft:overworld"],
    "biomes": ["#minecraft:is_forest"],
    "time_of_day": { "min": 13000, "max": 23000 },
    "weather": "THUNDER",
    "min_players": 2,
    "check_interval": 200,
    "chance": 0.05
  }
}
```

| Field | Default | Meaning |
| --- | --- | --- |
| `dimensions` | any | Dimensions it may start in. |
| `biomes` | any | Biomes the player must be standing in, as ids or `#tags`. |
| `time_of_day` | any | `min` and `max` in clock ticks. A window may wrap midnight: `13000`–`1000` is night. |
| `weather` | `ANY` | `ANY`, `CLEAR`, `RAIN` or `THUNDER`. |
| `min_players` | `1` | Players within `radius` of the candidate, counting the candidate. |
| `check_interval` | `200` | Ticks between checks. |
| `chance` | `0.05` | Chance per check that a candidate who passed everything else starts it. |

The event begins at the candidate's feet. `unique` and `cooldown` still apply, and are the usual way to
stop an ambient event from firing repeatedly; without either, an event with a high `chance` will start
again as soon as the last copy ends. Spectators are never candidates.

## The arena

`arena` is what the event does to the world around it, undone when it ends however it ends.

```json
{ "arena": { "weather": "THUNDER", "sealed": true, "leeway": 4 } }
```

| Field | Default | Meaning |
| --- | --- | --- |
| `weather` | `ANY` | Weather forced while it runs. `ANY` leaves the sky alone. |
| `sealed` | `false` | Whether participants who leave the radius are put back inside it. |
| `leeway` | `4` | How far past the radius someone may stray first, in blocks. |

Two things worth knowing. **Weather is server-wide in this version**, so a fight that asks for a storm
gives everyone a storm, in every dimension, and hands back whatever the sky was doing when it ends.
And `sealed` only holds *participants* — someone who was never in the fight can walk past it.

There is no time control: this version of the game has no settable day-time clock, so an event cannot
hold the sky at midnight. `start_when.time_of_day` can still wait for the right hour.

## Surviving a restart

By default a running event lives only as long as the server does. A fight interrupted by a restart is
simply over — nothing is written to the save, and nothing resumes. That is what a pack wants far more
often than a half-finished siege waking up in an empty world.

`persist: true` changes that for events long enough that losing one to a restart would be worse.
What comes back is the shape of the run: which stage it was on, how long it had been going, who took
part and what they had contributed. What does not come back is the fight itself — **the current stage
begins again from its start**, and its mobs are spawned fresh, because the old ones were discarded when
the server stopped.

So a persisted event is best thought of as resuming at the last stage boundary rather than at the exact
moment of the shutdown. Two consequences worth designing around: a guard spawned by an earlier stage is
not there any more, and a stage's `on_enter` actions run again when the run is picked up.

A persisted event that is shut down is never cancelled, so `on_cancel` does not fire and its cooldown
does not start.

Either way, an event should not be the only way to reach something important.

## Objectives beyond combat

Put `objectives` inside a stage's `advance_when`. Every objective must finish. If the stage also has
a duration, kills or wave-cleared condition, its existing completion condition must finish too. The
boss bar follows the least-complete condition. Several players can contribute to the same objective.

```json
{
  "name": { "text": "Prepare the workshop" },
  "advance_when": {
    "objectives": [
      { "id": "supplies", "type": "DELIVERY", "item": "minecraft:cobblestone", "count": 16 },
      { "id": "hold", "type": "HOLD_AREA", "radius": 5, "ticks": 200, "min_players": 1 }
    ]
  }
}
```

To deliver, sneak-right-click the event origin with the required item in your main hand. Only the
remaining amount is taken, including in creative mode. One click pays one objective in the nearest
matching event. The area objective requires ten seconds with at least one living, non-spectating
player inside its radius. Leaving before it completes resets the timer; `continuous: false` pauses
instead. Completed objectives stay complete for the rest of that stage.

| Type | Required fields | Progress |
| --- | --- | --- |
| `DELIVERY` | `item` OR `tag` | Number of items explicitly handed in, up to `count`. |
| `HOLD_AREA` | none | Occupied ticks up to `ticks`, while at least `min_players` are present. |
| `ACTIVATE_PATTERN` | `pattern` | Successful activations at `count` distinct structure positions within `radius`. Reusing one structure counts once. |
| `PROCESSING` | `station`, `recipe` | Completed batches of the recipe at the named station block within `radius`, up to `count`. Hopper extraction does not count again. |

All objectives need a stable, unique `id` within their stage. Optional `x`, `y`, `z` offsets move the
delivery point or area center from the event origin in world axes. `radius` defaults to 4, `count` to 1,
`ticks` to 200, `min_players` to 1, and `continuous` to true. `station` is the block identifier;
`recipe` is the recipe's `id`, such as `cobblestone_to_gravel` — or, for a data-pack recipe written without
one, its file's id.

An event started by a pattern uses the first occupied cell in its matched shape as its origin, as
existing pattern actions do. Use an offset for delivery at another cell, and describe that spot in
your event's `on_enter` message. Objective centers do not move the event's boss-bar viewing radius.
Nearby matching events can each observe the same processing batch or structure activation; deliveries
are credited only once. Deliveries and activations also award individual contribution points as
described under [rewards](#what-counts-as-contribution); other support receives participation rewards.

With `persist: true`, objective counters and distinct structure positions are saved. The wave and
stage-enter actions still restart according to the existing persistence policy, but handed-in items
remain credited. Stage advances and repeats reset objective progress. Bounds are 32 objectives per
stage, counts up to 1,000,000, timers up to 1,200,000 ticks, radius/offsets up to 128 blocks, and up to
100 required players.

## Objective tracker

Nearby players see the nearest active event's objectives in a compact HUD, alongside the existing
boss bar. Counts are shared; area timers display seconds. Incomplete objectives appear first, with
up to six visible rows depending on the screen size. `/obsidian objectives` prints the full list.
The tracker clears when the event ends or the player leaves its viewing radius, changes dimension,
dies, becomes a spectator or disconnects. Set `tracker: false` on an event to hide its tracker.

Each objective can supply a `name` using the normal name format and `marker: true` to show distance
and coordinates for its centre. For delivery this is the exact block to sneak-right-click; for area,
activation and processing objectives it is the centre of the allowed area. These are HUD markers,
not markers attached to individual structures or machines. Both fields are optional:

```json
{
  "id": "supplies",
  "name": { "text": "Supply the workshop" },
  "marker": true,
  "type": "DELIVERY",
  "item": "minecraft:cobblestone",
  "count": 16
}
```

Players viewing the event receive one chat message when an objective completes. Completed objectives
restored from a save do not announce themselves again. Repeating a stage starts fresh notifications.

## See also

* [Patterns](./Patterns.md) — the natural way to start an event.
* [Portals](./Portals.md) — the travel half of a [rift](#rifts).
* [Events](../Events.md) — the action list format, and the three event actions.
* [Entities](./Entities.md) — what a fight is made of.
* [Names](./Names.md) — the bar's title.
