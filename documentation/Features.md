# Feature List

Where each part of Obsidian stands. Documented features link to their page.

## Working

* [Blocks](./formats/Blocks.md) — types, variants, [shapes](./formats/VoxelShapes.md) (cached per state),
  [settings](./formats/BlockSettings.md), block state, conversions,
  [templates](./formats/Blocks.md#templates), custom block sound sets, and automatic vanilla functional tags
  (`climbable`, `stairs`, `slabs`, `walls`, `fences`, `doors`, `trapdoors`, `leaves`, `logs`, etc.)
* [Items](./formats/Items.md) — [settings](./formats/ItemSettings.md), `RegistryOps`-backed data components,
  templates, per-state models, and customizable Bedrock-style bundles (`storage_item`, `bundle_interaction`,
  `bundle_bar_colors`)
* [Item tiers](./formats/ItemTiers.md) and [armor materials](./formats/ArmorMaterials.md)
* [Ranged weapons](./formats/RangedWeapons.md) — bows, shortbows, crossbows, heavy crossbows, tridents
* [Projectiles](./formats/Projectiles.md) — thrown items and custom arrows, with their own flight,
  trails, impact events and 3D models; bows and crossbows can name their own ammunition
* [Portals](./formats/Portals.md) — frames linking two dimensions, with the far side built on arrival,
  optional stability decay, threshold-based portal variants, one-way and single-use portals, and
  free-standing rifts that need no frame at all
* [Patterns](./formats/Patterns.md) — block shapes that summon, transform or trigger when built and activated,
  with optional display offerings
* [Processing stations](./formats/ProcessingStations.md) — typed one- or two-input stations and benches with
  presets, recipe book UI, optional fuel, custom pacing, and inline or shared recipes
* [Screen styles](./formats/ScreenStyle.md) and [pack screens](./formats/Guis.md) — styled containers,
  custom slot/button GUIs, and crate reveal menus
* [World events](./formats/WorldEvents.md) — staged fights and sieges with a boss bar, mob waves with
  equipment and stats, guards to protect, tiered rewards, failure conditions, and
  [rifts](./formats/WorldEvents.md#rifts) built from an event, a portal and a block
* [Tools](./formats/Tools.md) — the vanilla four plus paxels, hammers, chisels, brushes, fishing rods
* [Palettes](./formats/Palettes.md) — one item, many colour schemes, without registering a variant
  per colour
* [Food](./formats/Food.md) components and food items, including effects, eating speed and sounds
* [Creative tabs](./formats/ItemGroups.md), in both the current and legacy formats
* [Events](./Events.md) on items and blocks
* [Status effects](./formats/StatusEffects.md) and [potions](./formats/Potions.md)
* [Particles](./formats/Particles.md) — custom particle types, drawn from the pack's own textures
* [Chisel mappings](./formats/ChiselMappings.md) and block [convertibles](./formats/Blocks.md#convertible)
* JSON entity models and animations
* Pack [`assets` and `data`](./PackStructure.md#assets-and-data) directories, so a pack can ship tags,
  recipes, loot tables and advancements alongside its content
* Content pack syncing from server to client

## Written, not yet run in game

These are implemented and documented, but have not been launched and tested. Expect to find things.

* [Entity combat and events](./formats/Entities.md#fighting) — melee and ranged attacks, target
  selection, events fired on spawn, hurt, death and attack, the shared actions through `run`, boss bars,
  and state rules that swap a mob's goals as a phase change
* [Player state](./formats/PlayerState.md) — per-player flags and counters, with a counter usable as a
  price
* [`delay`, `area` and `apply_to`](./Events.md#delay) on any action, the `on_neighbor_update` block
  event and the `redstone_power` condition
* [Triggers](./formats/Triggers.md) — events with no item or block behind them, and repeating timers
* [Key bindings](./formats/KeyBindings.md) — pack keys that run actions, on their own or through worn
  gear
* [HUDs](./formats/Huds.md) — bars, text and icons bound to counters, attributes, effects and cooldowns

## Working, with gaps

* [Entities](./formats/Entities.md) — components, states, timers, interactions, goal and brain AI
* Ores, worldgen additions, villager professions
* [Cosmetics](./formats/Cosmetics.md) — the item works; the `cosmetics` layer block is read by nothing
* [Cauldron types](./formats/CauldronTypes.md) — apply to every cauldron state; no way to restrict one

## Half-built

* Scripting (`.obs` scripts and the script manager)
* Block `behaviour` — `seat`, `placement`, `power_source`, `repeater`,
  [`container`](./formats/Blocks.md#containers), [`processing`](./formats/ProcessingStations.md),
  display slots, and [`lock`](./formats/Blocks.md#locks) are implemented; `glowing` and `rotate`
  still need runtime behaviour

## Ideas

* Structures and jigsaw pieces
* Worldgen modification through biome loading
* More vanilla station and redstone block types — `lectern`, `grindstone`, `composter`, `jukebox`,
  `cartography_table`, `fletching_table`, `noteblock`, `piston`, `rails`
