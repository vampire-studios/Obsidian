package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

public class HurtByTargetBehaviourComponent extends Component {

	public int priority = 1;
	/** Calls nearby mobs of the same entity type onto whoever hurt this one. */
	public boolean alert_same_type = false;

}