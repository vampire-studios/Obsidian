# Example packs

Choose a small pack to learn one format, or a larger pack to follow a complete gameplay loop.

| Pack | Size | What to try |
| --- | --- | --- |
| [Stoneworks](./Stoneworks/README.md) | Small: 6 definitions | Crush materials and press two decorative blocks. |
| [Offering Garden](./OfferingGarden/README.md) | Small: 6 definitions | Three filtered pedestals and a rotating offering pattern. |
| [Workshop Objectives](./WorkshopObjectives/README.md) | Small: 4 definitions | Four cooperative objectives, ritual previews and a hopper-fed mixer with redstone control. |
| [Ember Foundry](./EmberFoundry/README.md) | Large: 21 definitions | Seven stations, nine materials/trophies, and a commissioning offering. |
| [Watchtower Defense](./WatchtowerDefense/README.md) | Large: 17 definitions | Three encounters, a protected villager, a named captain, rewards, and supplies. |
| [Processing Stations](./ProcessingStations/README.md) | Focused reference | Individual station types, a player-picked carving bench, and a display altar. |
| [World Events](./WorldEvents/README.md) | Focused reference | A basic staged wave event. |
| [Advanced Rift](./AdvancedRift/README.md) | Combined reference | Processing, offerings, staged combat, and portal stability. |
| [Portal Variants](./PortalVariants/README.md) | Focused reference | Different destinations and travel settings. |
| [Arcane Trials](./ArcaneTrials/README.md) | Medium: 16 definitions | A mana bar, two key-bound abilities, a ranged mob, a two-phase boss and an NPC. Not yet run in game. |

## Install the five new packs

Copy the entire selected directory, including its `addon.info.json`, into the game's
`obsidian_addons/` directory. Fully restart the game or server after installing or changing
definitions. These examples target this checkout's Minecraft 26.3 implementation.

The five new packs have distinct namespaces and can be installed together. Each supplies its own
creative tab. They use vanilla models and textures, with authored definitions under `content/`;
there are no generated asset files to maintain. They do not require one another.

They are creative-first teaching packs: obtain the stations, pedestals, and encounter markers from
their creative tabs or the supplied commands, then test the processing and offering loops in
Survival. Station crafting recipes, structure generation, and a balanced survival unlock path are
not included. A named block using a vanilla model does not inherit that vanilla block's behavior.

## Explore and customize

Each README includes a quick start, exact input quantities or encounter rules, and checks to perform
in game. Files can be copied into another pack after updating their namespace and references.
Creative tabs use vanilla icons and empty `items` lists; each item/block joins through
`information.item_properties.item_group`, avoiding references to custom items before registration.

Start with [Processing Stations](../formats/ProcessingStations.md),
[Patterns](../formats/Patterns.md), and [World Events](../formats/WorldEvents.md) for field details.

The five new packs have been checked at the source and JSON level. Loading, visuals, interactions,
combat balance, and multiplayer behavior still need in-game verification.
