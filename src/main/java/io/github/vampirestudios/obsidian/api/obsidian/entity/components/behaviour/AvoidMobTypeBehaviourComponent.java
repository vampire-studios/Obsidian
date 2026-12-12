package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

import java.util.ArrayList;
import java.util.List;

/** Runs from the listed entities when one comes close. */
public class AvoidMobTypeBehaviourComponent extends Component {
	public int priority = 1;
	/** Entity ids, or {@code #tags}, to keep away from. With none listed the behaviour does nothing. */
	public List<String> targets = new ArrayList<>();
	public float max_dist = 6.0F;
	public float walk_speed_multiplier = 1.0F;
	public float sprint_speed_multiplier = 1.2F;
}
