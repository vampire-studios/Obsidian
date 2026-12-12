package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

public class LeapAtTargetBehaviourComponent extends Component {

	public int priority = 3;
	/** Upward speed of the jump. Vanilla's spider and wolf both use 0.4. */
	public float leap_height = 0.4F;

}