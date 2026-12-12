package io.github.vampirestudios.obsidian.minecraft.menu;

import net.minecraft.world.SimpleContainer;

/**
 * Slots that last only as long as the menu showing them, like a crafting grid's. A menu backed by one hands whatever
 * is left in it back to the player when it closes, rather than letting it vanish with the menu.
 *
 * <p>Only ever made on the server: the client's half of a menu holds a plain copy that the server keeps in step.
 */
public final class ScratchContainer extends SimpleContainer {

	public ScratchContainer(int size) {
		super(Math.max(size, 1));
	}
}
