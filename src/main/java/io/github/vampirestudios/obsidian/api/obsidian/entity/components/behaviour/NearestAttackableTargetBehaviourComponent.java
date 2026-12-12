package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

public class NearestAttackableTargetBehaviourComponent extends Component {

	public int priority = 2;
	/** Entity ids, or {@code #tags}, this mob picks fights with. */
	public java.util.List<String> targets = new java.util.ArrayList<>(java.util.List.of("minecraft:player"));
	public boolean must_see = true;
	public boolean must_reach = false;
	/** Looks for a target roughly once every this many ticks. */
	public int scan_interval = 10;

}