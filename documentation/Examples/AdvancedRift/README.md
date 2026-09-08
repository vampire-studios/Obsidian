# Advanced rift example

This example combines portal variants, a ritual altar, a processing station, a staged world event, and
a protected guard. It uses the Nether as the destination, so it does not need a custom dimension file.

Copy the directory into `obsidian_addons/`, then reload or relaunch the game. Build a frame from
`advanced_rift_example:rift_frame`, place the `ritual_altar` in the middle, and put a Rift Core in its
display slot. Click the altar with an ender eye to begin the ritual.

The `rift_refiner` turns an echo shard and an amethyst shard into a Rift Core. The ritual consumes the
core and starts `rift_breach`, which moves through unstable, critical, and collapsing portal variants.
The portal also loses stability over time, so leaving the event unattended eventually seals it. Each
stage sends a fresh wave and sets a matching stability value, giving the rift a readable progression
instead of an endless single phase.

A villager guard is spawned once and protected for the life of the rift. Breaking the portal cancels
the event and cleans up its state; killing the guard fails it. Finishing the final wave seals the rift
and rewards the participants.

All four portal variants send entities to the Nether at Nether scale and use the Overworld as the
return dimension. The same frame works for each variant, and the portal is still usable while the
event changes its visual state.
