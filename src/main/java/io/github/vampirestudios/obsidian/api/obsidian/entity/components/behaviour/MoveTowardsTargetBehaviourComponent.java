package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

public class MoveTowardsTargetBehaviourComponent extends Component {

	public int priority = 2;
	public float speed_multiplier = 1.0F;
	/** Gives up on a target further away than this. */
	public float within = 32.0F;

}