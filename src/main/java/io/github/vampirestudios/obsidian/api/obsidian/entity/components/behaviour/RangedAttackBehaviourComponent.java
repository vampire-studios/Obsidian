package io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;

/**
 * Keeps its distance and shoots. The projectile is any projectile entity — a vanilla arrow or fireball, or
 * one a pack defined.
 */
public class RangedAttackBehaviourComponent extends Component {
	public int priority = 3;
	public float speed_multiplier = 1.0F;
	/** The shortest and longest wait between shots, in ticks. Closer targets get the shorter one. */
	public int attack_interval_min = 20;
	public int attack_interval_max = 40;
	public float attack_radius = 15.0F;
	public String projectile = "minecraft:arrow";
	public float power = 1.6F;
	/** Spread, in the units vanilla uses: a skeleton on hard is 2, on easy 10. */
	public float inaccuracy = 6.0F;
	/** How much the aim is lifted per block of distance. 0 for a projectile gravity does not pull on. */
	public float arc = 0.2F;
	public String sound;
}
