package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour.*;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.movement.BasicMovementComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Turns behaviour components into the goals that carry them out.
 *
 * <p>One entry per component id. Adding a behaviour is a component class, a line in the component registry
 * and an entry here — nothing in {@link EntityImpl} has to know about it.
 */
public final class EntityGoals {

	private static final Logger LOGGER = LogManager.getLogger();

	public interface Factory<C extends Component> {
		void apply(EntityImpl mob, C component, @Nullable Integer priority);
	}

	private record Entry<C extends Component>(Class<C> type, Factory<C> factory) {
		void apply(EntityImpl mob, Component component, @Nullable Integer priority) {
			if (type.isInstance(component)) factory.apply(mob, type.cast(component), priority);
		}
	}

	private static final Map<String, Entry<?>> FACTORIES = new HashMap<>();

	static {
		register("minecraft:movement.basic", BasicMovementComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, 1), new WaterAvoidingRandomStrollGoal(mob, 1.0D)));

		register("minecraft:behavior.float", FloatBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new FloatGoal(mob)));

		register("minecraft:behavior.panic", PanicBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new PanicGoal(mob, speed(c.speed_multiplier, 1.25D))));

		register("minecraft:behavior.random_stroll", RandomStrollBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new WaterAvoidingRandomStrollGoal(mob, speed(c.speed_multiplier, 1.0D))));

		register("minecraft:behavior.tempt", TemptBehaviourComponent.class, (mob, c, priority) -> {
			List<Item> items = new ArrayList<>();
			if (c.items != null) {
				for (String raw : c.items) {
					Identifier id = raw == null ? null : Identifier.tryParse(raw);
					if (id != null) BuiltInRegistries.ITEM.getOptional(id).ifPresent(items::add);
				}
			}
			if (items.isEmpty()) {
				LOGGER.warn("Entity {} has a tempt behaviour naming no known item, so nothing tempts it.", mob.getType());
				return;
			}
			mob.addBehaviourGoal(or(priority, c.priority),
					new TemptGoal(mob, speed(c.speed_multiplier, 1.0D), Ingredient.of(items.stream()), c.can_be_scared));
		});

		register("minecraft:behavior.random_look_around", RandomLookAroundBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new RandomLookAroundGoal(mob)));

		register("minecraft:behavior.look_at_player", LookAtPlayerBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new LookAtPlayerGoal(mob, Player.class, c.look_distance, c.probability)));

		register("minecraft:behavior.look_at_entity", LookAtEntityBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new LookAtPlayerGoal(mob, Mob.class, c.look_distance, c.probability)));

		register("minecraft:behavior.melee_attack", MeleeAttackBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority),
						new PacedMeleeAttackGoal(mob, speed(c.speed_multiplier, 1.0D), c.track_target, c.cooldown_ticks)));

		register("minecraft:behavior.ranged_attack", RangedAttackBehaviourComponent.class, (mob, c, priority) -> {
			int shortest = Math.max(1, c.attack_interval_min);
			int longest = Math.max(shortest, c.attack_interval_max);
			mob.addBehaviourGoal(or(priority, c.priority), new RangedAttackGoal(mob, speed(c.speed_multiplier, 1.0D),
					() -> shortest, () -> longest, Math.max(1.0F, c.attack_radius)));
		});

		register("minecraft:behavior.leap_at_target", LeapAtTargetBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new LeapAtTargetGoal(mob, c.leap_height)));

		register("minecraft:behavior.move_towards_target", MoveTowardsTargetBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new MoveTowardsTargetGoal(mob, speed(c.speed_multiplier, 1.0D), c.within)));

		register("minecraft:behavior.flee_sun", FleeSunBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new FleeSunGoal(mob, speed(c.speed_multiplier, 1.0D))));

		register("minecraft:behavior.open_door", OpenDoorBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority), new OpenDoorGoal(mob, c.close_door_after)));

		register("minecraft:behavior.follow_mob", FollowMobBehaviourComponent.class, (mob, c, priority) ->
				mob.addBehaviourGoal(or(priority, c.priority),
						new FollowMobGoal(mob, speed(c.speed_multiplier, 1.0D), c.stop_distance, c.search_range)));

		register("minecraft:behavior.avoid_mob_type", AvoidMobTypeBehaviourComponent.class, (mob, c, priority) -> {
			if (c.targets == null || c.targets.isEmpty()) return;
			Predicate<LivingEntity> avoided = matcher(c.targets);
			mob.addBehaviourGoal(or(priority, c.priority), new AvoidEntityGoal<>(mob, LivingEntity.class, avoided,
					c.max_dist, speed(c.walk_speed_multiplier, 1.0D), speed(c.sprint_speed_multiplier, 1.2D),
					EntitySelector.NO_CREATIVE_OR_SPECTATOR));
		});

		register("minecraft:behavior.nearest_attackable_target", NearestAttackableTargetBehaviourComponent.class, (mob, c, priority) -> {
			if (c.targets == null || c.targets.isEmpty()) return;
			Predicate<LivingEntity> wanted = matcher(c.targets);
			mob.addTargetGoal(or(priority, c.priority), new NearestAttackableTargetGoal<>(mob, LivingEntity.class,
					Math.max(1, c.scan_interval), c.must_see, c.must_reach, (target, level) -> wanted.test(target)));
		});

		register("minecraft:behavior.hurt_by_target", HurtByTargetBehaviourComponent.class, (mob, c, priority) -> {
			HurtByTargetGoal goal = new SameTypeHurtByTargetGoal(mob);
			if (c.alert_same_type) goal.setAlertOthers();
			mob.addTargetGoal(or(priority, c.priority), goal);
		});
	}

	private EntityGoals() {
	}

	public static <C extends Component> void register(String id, Class<C> type, Factory<C> factory) {
		FACTORIES.put(id, new Entry<>(type, factory));
	}

	/** Whether a component id is one that becomes a goal, as opposed to a plain capability. */
	public static boolean isBehaviour(String id) {
		return FACTORIES.containsKey(id);
	}

	/**
	 * Adds the goal a component stands for. One that fails to build is logged and left out, so a single
	 * bad behaviour cannot leave the mob with no AI at all.
	 */
	public static void apply(EntityImpl mob, String id, @Nullable Component component, @Nullable Integer priority) {
		Entry<?> entry = FACTORIES.get(id);
		if (entry == null || component == null) return;
		try {
			entry.apply(mob, component, priority);
		} catch (RuntimeException failed) {
			LOGGER.warn("Entity {} could not set up behaviour {}: {}", mob.getType(), id, failed.getMessage());
		}
	}

	/**
	 * A test for "is one of these": each entry an entity id, or a {@code #tag} of entity types. An entry
	 * that is not a valid id is skipped with a warning.
	 */
	public static Predicate<LivingEntity> matcher(List<String> targets) {
		List<Predicate<LivingEntity>> tests = new ArrayList<>();
		for (String raw : targets) {
			if (raw == null || raw.isBlank()) continue;
			boolean tag = raw.startsWith("#");
			Identifier id = Identifier.tryParse(tag ? raw.substring(1) : raw);
			if (id == null) {
				LOGGER.warn("\"{}\" is not a valid entity id or tag.", raw);
				continue;
			}
			if (tag) {
				TagKey<EntityType<?>> key = TagKey.create(Registries.ENTITY_TYPE, id);
				tests.add(candidate -> candidate.is(key));
			} else {
				tests.add(candidate -> id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(candidate.getType())));
			}
		}
		return candidate -> {
			for (Predicate<LivingEntity> test : tests) {
				if (test.test(candidate)) return true;
			}
			return false;
		};
	}

	private static int or(@Nullable Integer override, int own) {
		return override != null ? override : own;
	}

	private static double speed(float declared, double fallback) {
		return declared > 0.0F ? declared : fallback;
	}

	/** Vanilla's melee goal swings every 20 ticks and keeps the timer to itself; this one takes its own. */
	private static final class PacedMeleeAttackGoal extends MeleeAttackGoal {
		private final int cooldown;
		private int wait;

		PacedMeleeAttackGoal(PathfinderMob mob, double speedModifier, boolean trackTarget, int cooldown) {
			super(mob, speedModifier, trackTarget);
			this.cooldown = Math.max(1, cooldown);
		}

		@Override
		public void start() {
			super.start();
			this.wait = 0;
		}

		@Override
		public void tick() {
			if (this.wait > 0) this.wait--;
			super.tick();
		}

		@Override
		protected void resetAttackCooldown() {
			super.resetAttackCooldown();
			this.wait = this.adjustedTickDelay(this.cooldown);
		}

		@Override
		protected boolean isTimeToAttack() {
			return this.wait <= 0;
		}
	}

	/**
	 * Every Obsidian mob is the same Java class, so vanilla's "alert others of my class" would rally every
	 * pack entity nearby. This narrows it back down to the same entity type.
	 */
	private static final class SameTypeHurtByTargetGoal extends HurtByTargetGoal {
		SameTypeHurtByTargetGoal(PathfinderMob mob) {
			super(mob);
		}

		@Override
		protected void alertOther(Mob other, LivingEntity hurtByMob) {
			if (other.getType() == this.mob.getType()) super.alertOther(other, hurtByMob);
		}
	}
}
