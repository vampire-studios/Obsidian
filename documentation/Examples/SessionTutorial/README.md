# Session tutorial

This is hand-authored example content, not datagen output.

Install matching Obsidian and the updated local RRE build on the server and client. Copy this directory
into the server's `obsidian_addons/SessionTutorial/`. A remote client does not need this pack installed.
For singleplayer, install it in the client's `obsidian_addons/` and open a world.

The example references vanilla models, so no texture files are needed. Obsidian supplies the blockstate,
item definitions, and the simple block's self-drop loot table in memory.

After joining, try `/give @s session_example:gem` and `/give @s session_example:gem_block`.
Check placement, breaking, pick-block, the stack limit of 16 on the gem, and the block's light level.
Disconnect, then join a server without this pack: neither id should remain registered.

Compilation and in-game verification are still pending. See [Server packs](../../ServerPacks.md) for
the supported subset, dependency requirements, and remaining runtime checks.
