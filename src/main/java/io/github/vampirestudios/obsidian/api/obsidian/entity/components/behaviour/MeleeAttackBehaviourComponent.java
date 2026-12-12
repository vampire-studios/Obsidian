package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

/**
 * Walks up to the mob's target and hits it. How hard is the {@code minecraft:attack_damage} attribute;
 * who the target is comes from a target behaviour such as {@code nearest_attackable_target}.
 */
public class MeleeAttackBehaviourComponent extends Component {
	public int priority = 3;
	public float speed_multiplier = 1.0F;
	/** Keeps chasing a target it can no longer see. */
	public boolean track_target = false;
	/** Ticks between swings. */
	public int cooldown_ticks = 20;
}
