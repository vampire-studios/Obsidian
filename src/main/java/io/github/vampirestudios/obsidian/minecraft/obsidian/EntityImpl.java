package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.EventActionHandler;
import io.github.vampirestudios.obsidian.api.InteractionContext;
import io.github.vampirestudios.obsidian.api.obsidian.entity.Component;
import io.github.vampirestudios.obsidian.api.obsidian.entity.Entity;
import io.github.vampirestudios.obsidian.api.obsidian.entity.Event;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.BossComponent;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.BreathableComponent;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.ExperienceRewardComponent;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.MovementComponent;
import io.github.vampirestudios.obsidian.api.obsidian.entity.components.behaviour.RangedAttackBehaviourComponent;
import io.github.vampirestudios.obsidian.registry.Registries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.*;

public class EntityImpl extends PathfinderMob implements RangedAttackMob {

	private static final Logger LOGGER = LogManager.getLogger();

	/**
	 * Properties the mob keeps up to date itself, so states and predicates can react to them without the
	 * pack having to mirror them by hand. {@code obsidian:health_percent} is 0–100.
	 */
	public static final String HEALTH_PERCENT = "obsidian:health_percent";
	public static final String HAS_TARGET = "obsidian:has_target";

	private final Entity entity;
	private final Map<String, Component> baseComponents;
	private Map<String, Component> activeComponents = new HashMap<>();
	private final Map<String, Object> properties = new HashMap<>();
	private final Map<String, Integer> activeTimers = new HashMap<>();
	private final Set<String> appliedGoals = new HashSet<>();
	private final BreathableComponent breathableComponent;
	private boolean goalsInitialized;
	private boolean rebuildingGoals;
	private boolean goalsDirty;
	private boolean deathEventFired;
	/** Who the event being run is about: the attacker, the victim, the player who clicked. */
	private @Nullable LivingEntity eventOther;
	private String eventName = "entity";
	private @Nullable ServerBossEvent bossBar;
	private int bossRange = 55;
	public final Map<AnimationState, Identifier> animationStates = new HashMap<>();

	public EntityImpl(EntityType<EntityImpl> type, Level world, Entity entity, float health, BreathableComponent breathableComponent) {
		super(type, world);
		this.entity = entity;
		this.baseComponents = entity.components != null ? entity.components : new HashMap<>();
		this.breathableComponent = breathableComponent;
		// A mob may start below its maximum; zero means the pack did not say, not "spawn dead".
		if (health > 0.0F) setHealth(Math.min(health, getMaxHealth()));

		this.properties.putAll(EntityStateResolver.createDefaultProperties(entity));
		refreshBuiltInProperties();
		this.activeComponents = resolveComponents();
		EntityRuntimeRegistries.bootstrap();
		if (!world.isClientSide()) {
			applyComponentState();
			ensureGoalsInitialized();
		}

		if (this.entity.animations != null)
			this.entity.animations.forEach(identifier -> animationStates.put(new AnimationState(), identifier));
	}

	public Entity getEntityDefinition() {
		return entity;
	}

	public Map<String, Object> getProperties() {
		return properties;
	}

	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader world) {
		return super.getWalkTargetValue(pos, world);
	}

	@Override
	public boolean hasCustomName() {
		return activeComponents.containsKey("minecraft:namable");
	}

	@Override
	public boolean isCustomNameVisible() {
		return activeComponents.containsKey("minecraft:namable");
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		ensureGoalsInitialized();
	}

	@Override
	public void tick() {
		// Before the AI runs, so the goals a state change asked for are in place for this tick.
		if (goalsDirty && !level().isClientSide()) {
			goalsDirty = false;
			rebuildGoals();
		}
		super.tick();
		if (level().isClientSide()) return;
		tickTimers();
		// Healing has no hook of its own, so the health property is caught up once a second.
		if (tickCount % 20 == 0) refreshBuiltInProperties();
	}

	// ---- Lifecycle events ------------------------------------------------------------------------

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
	                                              EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnReason, groupData);
		// World generation places mobs before the chunk is part of the level; actions must not run there.
		if (spawnReason != EntitySpawnReason.CHUNK_GENERATION && spawnReason != EntitySpawnReason.STRUCTURE) {
			triggerEvent("on_spawn", (LivingEntity) null);
		}
		return data;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		boolean hurt = super.hurtServer(level, source, damage);
		if (hurt && entity != null && isAlive()) {
			refreshBuiltInProperties();
			triggerEvent("on_hurt", attackerOf(source));
		}
		return hurt;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (entity == null || level().isClientSide() || deathEventFired) return;
		deathEventFired = true;
		triggerEvent("on_death", attackerOf(source));
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity living) triggerEvent("on_attack", living);
		return hit;
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		LivingEntity before = getTarget();
		super.setTarget(target);
		// A goal rebuild stops and restarts the target goals; that is bookkeeping, not a change of mind.
		if (rebuildingGoals || entity == null || level().isClientSide()) return;

		LivingEntity after = getTarget();
		if (before == after) return;
		refreshBuiltInProperties();
		if (after != null) {
			triggerEvent("on_target_acquired", after);
		} else {
			triggerEvent("on_target_lost", before);
		}
	}

	private static @Nullable LivingEntity attackerOf(DamageSource source) {
		return source.getEntity() instanceof LivingEntity living ? living : null;
	}

	/**
	 * Runs one of the entity's events on behalf of something that happened to it. {@code other} is who it
	 * happened with, and is what the shared actions inside a {@code run} act on.
	 */
	public void triggerEvent(String eventId, @Nullable LivingEntity other) {
		if (entity == null || entity.events == null || !entity.events.containsKey(eventId)) return;

		LivingEntity previousOther = eventOther;
		String previousName = eventName;
		eventOther = other;
		eventName = eventId;
		try {
			triggerEvent(eventId, 0);
		} finally {
			eventOther = previousOther;
			eventName = previousName;
		}
	}

	public void triggerEvent(String eventId, int depth) {
		if (eventId == null || eventId.isBlank()) return;
		if (depth > 24) return;
		if (entity.events == null) return;
		Event event = entity.events.get(eventId);
		if (event == null || event.actions == null) return;
		for (Event.Action action : event.actions) {
			executeAction(action, depth + 1);
		}
	}

	public void executeAction(Event.Action action, int depth) {
		if (action == null || action.type == null || action.type.isBlank()) return;
		var handler = EntityRuntimeRegistries.EVENT_ACTIONS.get(action.type);
		if (handler == null) {
			LOGGER.warn("Entity {} uses an unknown event action type \"{}\".", getType(), action.type);
			return;
		}
		handler.execute(this, action, depth);
	}

	/**
	 * Runs actions from the shared item and block set.
	 *
	 * <p>They happen at the mob's position, so every positional action works. The player actions apply to
	 * whoever the event is about when that is a player — the one who hit it, the one it hit, the one who
	 * clicked — and fall back to the mob's current target on events with nobody attached, such as a timer.
	 * When that other party is not a player it becomes the context's target instead, which is what
	 * {@code damage} and {@code ignite} aim at.
	 */
	public void runSharedActions(@Nullable List<Map<String, Object>> actions) {
		if (actions == null || actions.isEmpty() || level().isClientSide()) return;

		LivingEntity other = eventOther != null ? eventOther : getTarget();
		Player player = other instanceof Player found ? found : null;
		LivingEntity target = player == null ? other : null;
		InteractionContext ctx = new InteractionContext(level(), player, target, blockPosition(), null, null, position(), null, this);

		for (Map<String, Object> config : actions) {
			if (config == null) continue;
			EventActionHandler.dispatch(ctx, config.get("action") instanceof String name ? name : null, config, eventName);
		}
	}

	public InteractionResult handleInteraction(Player player, InteractionHand hand) {
		if (player == null || hand == null) return InteractionResult.PASS;
		if (entity.interactions == null || entity.interactions.isEmpty()) return InteractionResult.PASS;

		for (Entity.InteractionEntry interaction : entity.interactions) {
			if (interaction == null) continue;

			boolean predicateMatches = interaction.predicate == null || interaction.predicate.isBlank()
					|| EntityStateResolver.evaluatePredicate(entity, interaction.predicate, properties);
			if (!predicateMatches) continue;

			boolean conditionMatches = interaction.condition == null
					|| EntityStateResolver.evaluatePredicate(entity, interaction.condition, properties, new HashSet<>());
			if (!conditionMatches) continue;

			if (interaction.actions != null) {
				LivingEntity previousOther = eventOther;
				String previousName = eventName;
				eventOther = player;
				eventName = interaction.id != null ? interaction.id : "interaction";
				try {
					for (Event.Action action : interaction.actions) {
						executeAction(action, 0);
					}
				} finally {
					eventOther = previousOther;
					eventName = previousName;
				}
			}

			if (interaction.sound != null) {
				var soundEvent = BuiltInRegistries.SOUND_EVENT.getValue(interaction.sound);
				if (soundEvent != null) {
					level().playSound(
							null,
							blockPosition(),
							soundEvent,
							/*soundSource()*/SoundSource.AMBIENT,
							1.0F,
							1.0F
					);
				}
			}

			if (interaction.item_damage != null && interaction.item_damage > 0 && !player.getAbilities().instabuild) {
				ItemStack held = player.getItemInHand(hand);
				held.hurtAndBreak(interaction.item_damage, player, hand.asEquipmentSlot());
			}

			if (interaction.equipment_slot != null && interaction.equipment_item != null) {
				EquipmentSlot slot = parseEquipmentSlot(interaction.equipment_slot);
				if (slot != null) {
					var item = BuiltInRegistries.ITEM.getValue(interaction.equipment_item);
					if (item != null) {
						setItemSlot(slot, new ItemStack(item));
					}
				}
			}

			return InteractionResult.SUCCESS;
		}

		return InteractionResult.PASS;
	}

	// ---- State -----------------------------------------------------------------------------------

	public void applySetProperty(Event.Action action) {
		if (action.property == null || action.property.isBlank()) return;
		Entity.EntityProperty definition = entity.properties != null ? entity.properties.get(action.property) : null;
		Object value = EntityStateResolver.coercePropertyValue(definition, action.value);
		properties.put(action.property, value);
		resolveStateAndGoals();
	}

	public void startTimer(String timerName, Integer durationOverride) {
		if (timerName == null || timerName.isBlank()) return;
		Entity.TimerDefinition timerDefinition = entity.timers != null ? entity.timers.get(timerName) : null;
		int duration = durationOverride != null ? durationOverride : (timerDefinition != null ? timerDefinition.duration_ticks : 20);
		activeTimers.put(timerName, Math.max(1, duration));
	}

	public void stopTimer(String timerName) {
		if (timerName == null || timerName.isBlank()) return;
		activeTimers.remove(timerName);
	}

	/** Recomputes the built-in properties, and re-resolves the mob's state if one of them moved. */
	private void refreshBuiltInProperties() {
		float max = getMaxHealth();
		int percent = max <= 0.0F ? 0 : Math.clamp(Mth.ceil(getHealth() / max * 100.0F), 0, 100);
		boolean hasTarget = getTarget() != null;

		boolean changed = !Objects.equals(properties.put(HEALTH_PERCENT, percent), percent);
		changed |= !Objects.equals(properties.put(HAS_TARGET, hasTarget), hasTarget);
		if (changed && goalsInitialized) resolveStateAndGoals();
	}

	private Map<String, Component> resolveComponents() {
		Map<String, Component> resolved = EntityStateResolver.resolveActiveComponents(entity, properties);
		if (entity.ai != null) resolved.putIfAbsent("minecraft:ai", entity.ai);
		return resolved;
	}

	/**
	 * Works out which components apply now and, if that changed, swaps the mob over to them: its
	 * attributes, its boss bar and its goals. This is what makes a state rule a phase change.
	 */
	private void resolveStateAndGoals() {
		Map<String, Component> resolved = resolveComponents();
		if (resolved.equals(activeComponents)) return;
		activeComponents = resolved;
		if (level().isClientSide()) return;

		applyComponentState();
		// Not rebuilt here: the change usually comes from inside a running goal — an attack landing, a
		// target being picked — and the selector cannot have its goals replaced while it is walking them.
		goalsDirty = true;
	}

	/** Applies the components that are settings rather than goals. */
	private void applyComponentState() {
		if (activeComponents.get("minecraft:movement") instanceof MovementComponent movement && movement.value > 0.0F) {
			AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
			if (speed != null) speed.setBaseValue(movement.value);
		}

		this.xpReward = activeComponents.get("minecraft:experience_reward") instanceof ExperienceRewardComponent reward
				? Math.max(0, reward.amount)
				: 0;

		getNavigation().setCanOpenDoors(activeComponents.containsKey("minecraft:behavior.open_door"));

		if (activeComponents.get("minecraft:boss") instanceof BossComponent boss) {
			net.minecraft.network.chat.Component title = boss.name != null ? boss.name.getName() : getDisplayName();
			BossEvent.BossBarColor color = barColor(boss.color);
			BossEvent.BossBarOverlay overlay = barOverlay(boss.style);
			if (bossBar == null) {
				bossBar = new ServerBossEvent(UUID.randomUUID(), title, color, overlay);
			} else {
				bossBar.setName(title);
				bossBar.setColor(color);
				bossBar.setOverlay(overlay);
			}
			bossBar.setDarkenScreen(boss.should_darken_sky);
			bossRange = Math.max(1, boss.hud_range);
		} else if (bossBar != null) {
			bossBar.removeAllPlayers();
			bossBar = null;
		}
	}

	private static BossEvent.BossBarColor barColor(@Nullable String name) {
		for (BossEvent.BossBarColor color : BossEvent.BossBarColor.values()) {
			if (color.getSerializedName().equalsIgnoreCase(name)) return color;
		}
		return BossEvent.BossBarColor.PURPLE;
	}

	private static BossEvent.BossBarOverlay barOverlay(@Nullable String name) {
		for (BossEvent.BossBarOverlay overlay : BossEvent.BossBarOverlay.values()) {
			if (overlay.getSerializedName().equalsIgnoreCase(name)) return overlay;
		}
		return BossEvent.BossBarOverlay.PROGRESS;
	}

	private void tickTimers() {
		if (activeTimers.isEmpty()) return;
		List<String> completed = new ArrayList<>();

		for (Map.Entry<String, Integer> entry : activeTimers.entrySet()) {
			int ticksLeft = entry.getValue() - 1;
			if (ticksLeft <= 0) {
				completed.add(entry.getKey());
			} else {
				entry.setValue(ticksLeft);
			}
		}

		for (String timerName : completed) {
			activeTimers.remove(timerName);
			Entity.TimerDefinition timerDefinition = entity.timers != null ? entity.timers.get(timerName) : null;
			if (timerDefinition != null) {
				if (timerDefinition.loop) {
					activeTimers.put(timerName, Math.max(1, timerDefinition.duration_ticks));
				}
				if (timerDefinition.on_complete_event != null) {
					triggerEvent(timerDefinition.on_complete_event, (LivingEntity) null);
				}
			}
		}
	}

	// ---- Goals -----------------------------------------------------------------------------------

	public void addBehaviourGoal(int priority, Goal goal) {
		this.goalSelector.addGoal(priority, goal);
	}

	public void addTargetGoal(int priority, Goal goal) {
		this.targetSelector.addGoal(priority, goal);
	}

	/**
	 * Applies the goals an {@code ai.goal_selector} lists. An entry may name a behaviour the entity never
	 * declared as a component, in which case it runs with that behaviour's defaults.
	 */
	public void applyGoalSelector(Entity.GoalSelector selector, Map<String, Component> components) {
		if (selector == null) return;
		applyGoalEntries(selector.goals, components);
		applyGoalEntries(selector.targets, components);
	}

	private void applyGoalEntries(@Nullable List<Entity.GoalEntry> entries, Map<String, Component> components) {
		if (entries == null) return;
		for (Entity.GoalEntry entry : entries) {
			if (entry == null) continue;
			String componentId = entry.component != null ? entry.component : entry.id;
			if (componentId == null || componentId.isBlank()) continue;

			Component component = components.get(componentId);
			if (component == null) component = defaultComponent(componentId);
			EntityGoals.apply(this, componentId, component, entry.priority);
			appliedGoals.add(componentId);
		}
	}

	private static @Nullable Component defaultComponent(String componentId) {
		Identifier id = Identifier.tryParse(componentId);
		if (id == null) return null;
		Class<? extends Component> type = Registries.ENTITY_COMPONENTS.getOptional(id).orElse(null);
		if (type == null) return null;
		try {
			return type.getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException failed) {
			return null;
		}
	}

	/**
	 * Throws the mob's goals away and builds them again from the components active right now. The target
	 * survives the swap, so a boss changing phase does not forget who it was fighting.
	 */
	private void rebuildGoals() {
		if (entity == null) return;

		LivingEntity keptTarget = getTarget();
		rebuildingGoals = true;
		try {
			this.goalSelector.removeAllGoals(goal -> true);
			this.targetSelector.removeAllGoals(goal -> true);
			appliedGoals.clear();

			Map<String, Component> resolved = new HashMap<>(baseComponents);
			resolved.putAll(activeComponents);

			if (resolved.get("minecraft:ai") instanceof Entity.StructuredAI structuredAI) {
				if (structuredAI.goal_selector != null) {
					var goalBackend = EntityRuntimeRegistries.AI_BACKENDS.get(structuredAI.goal_selector.backend);
					if (goalBackend != null) goalBackend.apply(this, structuredAI, resolved);
				}
				if (structuredAI.brain != null) {
					var brainBackend = EntityRuntimeRegistries.AI_BACKENDS.get(structuredAI.brain.backend);
					if (brainBackend != null) brainBackend.apply(this, structuredAI, resolved);
				}
			}

			// Every other behaviour the mob has becomes a goal at its own priority, so a component is
			// enough on its own and the goal selector is only needed to reorder things.
			for (Map.Entry<String, Component> component : resolved.entrySet()) {
				if (appliedGoals.contains(component.getKey()) || !EntityGoals.isBehaviour(component.getKey())) continue;
				EntityGoals.apply(this, component.getKey(), component.getValue(), null);
			}

			// With no target goal left nothing would ever let go of the target again, so it is dropped.
			super.setTarget(this.targetSelector.getAvailableGoals().isEmpty() ? null : keptTarget);
		} finally {
			rebuildingGoals = false;
		}
		refreshBuiltInProperties();
	}

	private void ensureGoalsInitialized() {
		if (goalsInitialized) return;
		if (entity == null) return;
		goalsInitialized = true;
		rebuildGoals();
	}

	// ---- Combat ----------------------------------------------------------------------------------

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		if (!(level() instanceof ServerLevel level)) return;
		if (!(activeComponents.get("minecraft:behavior.ranged_attack") instanceof RangedAttackBehaviourComponent ranged)) return;

		Identifier projectileId = ranged.projectile == null ? null : Identifier.tryParse(ranged.projectile);
		EntityType<?> projectileType = projectileId == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(projectileId).orElse(null);
		if (projectileType == null) {
			LOGGER.warn("Entity {} names an unknown projectile \"{}\".", getType(), ranged.projectile);
			return;
		}

		net.minecraft.world.entity.Entity created = projectileType.create(level, EntitySpawnReason.MOB_SUMMONED);
		if (!(created instanceof Projectile projectile)) {
			LOGGER.warn("Entity {} cannot shoot \"{}\": it is not a projectile.", getType(), ranged.projectile);
			if (created != null) created.discard();
			return;
		}

		projectile.setOwner(this);
		projectile.setPos(getX(), getEyeY() - 0.1D, getZ());
		double xd = target.getX() - getX();
		double yd = target.getY(0.3333333333333333D) - projectile.getY();
		double zd = target.getZ() - getZ();
		double distance = Math.sqrt(xd * xd + zd * zd);
		Projectile.spawnProjectileUsingShoot(projectile, level, ItemStack.EMPTY,
				xd, yd + distance * ranged.arc, zd, ranged.power, ranged.inaccuracy);

		Identifier soundId = ranged.sound == null ? null : Identifier.tryParse(ranged.sound);
		SoundEvent sound = soundId == null ? null : BuiltInRegistries.SOUND_EVENT.getOptional(soundId).orElse(null);
		if (sound != null) playSound(sound, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));

		triggerEvent("on_shoot", target);
	}

	// ---- Boss bar --------------------------------------------------------------------------------

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (bossBar == null) return;

		bossBar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0.0F, 1.0F));
		if (tickCount % 10 != 0) return;

		double range = (double) bossRange * bossRange;
		for (ServerPlayer viewer : List.copyOf(bossBar.getPlayers())) {
			if (viewer.level() != level || viewer.distanceToSqr(this) > range) bossBar.removePlayer(viewer);
		}
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(this) <= range) bossBar.addPlayer(player);
		}
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		if (bossBar != null) bossBar.removePlayer(player);
	}

	@Override
	public void remove(RemovalReason reason) {
		if (bossBar != null) bossBar.removeAllPlayers();
		super.remove(reason);
	}

	// ---- Saving ----------------------------------------------------------------------------------

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (entity == null) return;

		// Only what the pack declared: the built-in properties are recomputed, not remembered.
		if (entity.properties != null && !entity.properties.isEmpty()) {
			ValueOutput saved = output.child("ObsidianProperties");
			for (String name : entity.properties.keySet()) {
				Object value = properties.get(name);
				if (value instanceof Boolean flag) saved.putBoolean(name, flag);
				else if (value instanceof Integer whole) saved.putInt(name, whole);
				else if (value instanceof Number number) saved.putDouble(name, number.doubleValue());
				else if (value != null) saved.putString(name, String.valueOf(value));
			}
		}

		if (!activeTimers.isEmpty()) {
			ValueOutput timers = output.child("ObsidianTimers");
			activeTimers.forEach(timers::putInt);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		if (entity == null) return;

		ValueInput saved = input.child("ObsidianProperties").orElse(null);
		if (saved != null && entity.properties != null) {
			for (Map.Entry<String, Entity.EntityProperty> declared : entity.properties.entrySet()) {
				String name = declared.getKey();
				Object current = properties.get(name);
				Object read;
				if (current instanceof Boolean flag) read = saved.getBooleanOr(name, flag);
				else if (current instanceof Integer whole) read = saved.getIntOr(name, whole);
				else if (current instanceof Number number) read = saved.getDoubleOr(name, number.doubleValue());
				else read = saved.getString(name).orElse(null);
				if (read != null) properties.put(name, EntityStateResolver.coercePropertyValue(declared.getValue(), read));
			}
		}

		ValueInput timers = input.child("ObsidianTimers").orElse(null);
		if (timers != null && entity.timers != null) {
			for (String name : entity.timers.keySet()) {
				timers.getInt(name).ifPresent(ticks -> activeTimers.put(name, Math.max(1, ticks)));
			}
		}

		refreshBuiltInProperties();
		resolveStateAndGoals();
	}

	private EquipmentSlot parseEquipmentSlot(String slotName) {
		if (slotName == null || slotName.isBlank()) return null;
		try {
			return EquipmentSlot.valueOf(slotName.toUpperCase(java.util.Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

}
