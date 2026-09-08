# Portal variants example

This small pack shows two independent portal definitions using the same runtime format. Each variant
has its own frame, portal block, destination, travel delay, coordinate scale, and sound.

Copy the directory into `obsidian_addons/`, then reload or relaunch the game.

## Ember gate

Build a frame from `portal_variants:ember_frame` and light it with flint and steel. It leads to the
Nether at Nether scale and carries entities after two seconds.

## Moon gate

Build a frame from `portal_variants:moon_frame` and light it with flint and steel. It leads to the End,
keeps coordinates aligned, and takes seven seconds to activate. It does not apply portal confusion.

Both portals use their own custom block, so a pack can give each destination a different model, light
level, sound, or event behavior while keeping the travel rules independent.
