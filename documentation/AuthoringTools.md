# Finding and fixing pack problems

Use `/obsidian validate` to check local pack files before trying them in the world. Search the report
by filename or message, switch to errors only, and click a finding to open its source. The editor's
file list accepts JSON, YAML, TOML, HJSON and HOCON.

Validation checks include pattern keys and anchors, offering display slots, station automation ports,
and event objective types, counts, pattern references and processing recipe references. An inherited
recipe may need checking in its block template. These checks do not simulate a running world.

## Inspect something already loaded

Look at a block and run `/obsidian inspect`. To inspect the item in your main hand instead, run
`/obsidian inspect held`. The screen shows its identifier, owning pack and source file when recorded,
plus block state, template, event names and behavior fields where available. Stations also list their
recipe IDs, redstone policy and comparator mode. Hover a shortened row to read it in full.

**Open source** opens the local definition in your associated editor. Restart after changing startup
content; opening the file does not reload its registrations. A block item points to its block definition.
For ZIP packs the file is in the extracted cache: make lasting changes in the original pack and rebuild
the ZIP. Vanilla, other mods, unsupported loaders and remote-only content may have no local source.

## Diagnose a ritual in the world

Sneak-right-click its anchor with an empty main hand. This previews the nearest matching rotation
without consuming items, removing offerings or firing actions. It reports incorrect blocks first,
then the activator, display offerings and inventory/experience payment. With several patterns sharing
an anchor, the closest shape wins; ties use registry order.

Named anchors also allow incomplete-shape hints when using the correct activator normally. Patterns
without an anchor give feedback only after the whole shape matches, avoiding hints from ordinary
building blocks. Set `feedback_particles: true` in a pattern to mark problem cells briefly. These
markers are visible to nearby players. See [Patterns](./formats/Patterns.md).
