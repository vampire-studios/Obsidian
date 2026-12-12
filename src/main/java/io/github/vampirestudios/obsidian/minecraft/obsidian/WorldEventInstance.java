package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.EventActionHandler;
import io.github.vampirestudios.obsidian.api.InteractionContext;
import io.github.vampirestudios.obsidian.api.obsidian.world.WorldEvent;
import io.github.vampirestudios.obsidian.api.obsidian.world.EventObjective;
import io.github.vampirestudios.obsidian.network.ObjectiveTrackerPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One running {@link WorldEvent}: where it is, how far through it is, and the bar showing that. */
public class WorldEventInstance {

	private final WorldEvent definition;
	private final ServerLevel level;
	private final BlockPos origin;
	private final ServerBossEvent bar;

	private int stageIndex = -1;

	/** How many times the current stage has been run, for {@code repeat}. */
	private int runsOfStage;
	private int ticksInStage;
	private int ticksTotal;
	private int killsInStage;
	private final Map<String, Integer> objectiveProgress = new HashMap<>();
	private final Set<String> notifiedObjectives = new HashSet<>();
	private final Map<String, List<BlockPos>> activated = new HashMap<>();
	private boolean finished;

	/**
	 * The mobs the current stage's wave spawned, held directly rather than by id: the level has no
	 * lookup by UUID, and a reference tells us about despawns and {@code /kill} as readily as deaths.
	 */
	private final List<Entity> waveMobs = new ArrayList<>();
	private int waveSize;

	/** Total health the wave was spawned with, for a bar that follows health rather than headcount. */
	private float waveHealth;

	/** Mobs still waiting to arrive, when the wave trickles in. */
	private final List<WorldEvent.Wave.Spawn> pending = new ArrayList<>();
	private int ticksSinceSpawn;

	/**
	 * Everyone who has been in range while this ran, whether or not they are still here.
	 *
	 * <p>Held by id rather than by reference so a player who logs out and back in is still the same
	 * participant, and so a finished event holds nothing alive.
	 */
	private final Set<UUID> participants = new LinkedHashSet<>();

	/** Shared reward score from kills, accepted deliveries and distinct ritual activations. */
	private final Map<UUID, Integer> contribution = new HashMap<>();

	/** Mobs the wave marked {@code guard}: protected rather than fought, and not part of clearing it. */
	private final List<Entity> guards = new ArrayList<>();

	/** Whether any guard has ever been spawned, so an event with none is not instantly lost. */
	private boolean guardsSpawned;

	/** What the sky was doing before an arena forced it, so the event can hand it back. */
	private boolean weatherForced;
	private boolean previousRaining;
	private boolean previousThundering;

	/** The block the event started on, so {@code fail_when.block_broken} can tell it has gone. */
	private final BlockState originBlock;

	public WorldEventInstance(WorldEvent definition, ServerLevel level, BlockPos origin) {
		this.definition = definition;
		this.level = level;
		this.origin = origin;
		this.originBlock = level.getBlockState(origin);

		this.bar = new ServerBossEvent(UUID.randomUUID(), title(null),
				definition.bar.color(), definition.bar.overlay());
		applyBar(definition.bar);
	}

	/** Puts a bar's look on the event's bar, for the event's own and for a stage that overrides it. */
	private void applyBar(WorldEvent.Bar look) {
		bar.setColor(look.color());
		bar.setOverlay(look.overlay());
		bar.setDarkenScreen(look.darkenSky);
		bar.setPlayBossMusic(look.bossMusic);
		bar.setCreateWorldFog(look.fog);
	}

	public WorldEvent definition() {
		return definition;
	}

	public ServerLevel level() {
		return level;
	}

	public BlockPos origin() {
		return origin;
	}

	public boolean finished() {
		return finished;
	}

	/** Runs {@code on_start} and enters the first stage. */
	public void start() {
		// Register nearby players before the first action list runs, so an on_start announcement and
		// other player-scoped setup actions reach the people who triggered the event immediately.
		updateViewers();
		applyArena();
		run(definition.getEventActions("on_start"));
		enterStage(0);
	}

	/**
	 * Picks a saved run back up. The current stage begins again from its start: its mobs were discarded
	 * when the server stopped, and respawning them is the only honest way to continue.
	 */
	public void resume(int stage, int runs, int ticks, List<UUID> people, Map<UUID, Integer> credit) {
		participants.addAll(people);
		contribution.putAll(credit);
		ticksTotal = Math.max(0, ticks);
		stageIndex = Math.max(0, stage);
		runsOfStage = Math.max(1, runs);
		updateViewers();
		applyArena();
		restartStage();
	}

	/**
	 * Puts the event away without ending it: no {@code on_cancel}, no rewards, no cooldown. Its mobs go
	 * with it, because the stage that spawned them will spawn them again when the run is picked up.
	 */
	public void suspend() {
		if (finished) return;
		finished = true;
		releaseArena();
		waveMobs.forEach(Entity::discard);
		waveMobs.clear();
		guards.forEach(Entity::discard);
		guards.clear();
		bar.removeAllPlayers();
		bar.setVisible(false);
	}

	/** The state a saved run needs to be picked back up. */
	public WorldEventData.Entry snapshot() {
		return new WorldEventData.Entry(definition.id, origin, stageIndex, runsOfStage, ticksTotal,
				List.copyOf(participants), Map.copyOf(contribution), Map.copyOf(objectiveProgress),
				activated.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
						Map.Entry::getKey, entry -> List.copyOf(entry.getValue()))));
	}

	public void restoreObjectives(Map<String, Integer> progress, Map<String, List<BlockPos>> positions) {
		for (EventObjective objective : objectives()) {
			objectiveProgress.put(objective.id, Math.clamp(progress.getOrDefault(objective.id, 0), 0, objective.target()));
			if (!incomplete(objective)) notifiedObjectives.add(objective.id);
			if (objective.type == EventObjective.Type.ACTIVATE_PATTERN) {
				activated.put(objective.id, new ArrayList<>(positions.getOrDefault(objective.id, List.of())
						.stream().distinct().limit(objective.count).toList()));
			}
		}
	}

	private List<EventObjective> objectives() {
		WorldEvent.Stage stage = currentStage();
		return stage == null || stage.advanceWhen == null ? List.of() : stage.advanceWhen.objectives;
	}

	public boolean hasObjectives() { return !objectives().isEmpty(); }

	private Component objectiveLabel(EventObjective objective) {
		if (objective.name != null) return objective.name.getName();
		return switch (objective.type) {
			case DELIVERY -> Component.translatable("gui.obsidian.objective.delivery", objective.item == null
					? Component.literal("#" + objective.tag) : new ItemStack(BuiltInRegistries.ITEM.getValue(objective.item)).getHoverName());
			case HOLD_AREA -> Component.translatable("gui.obsidian.objective.hold", objective.minPlayers);
			case ACTIVATE_PATTERN -> Component.translatable("gui.obsidian.objective.pattern", objective.pattern.toString());
			case PROCESSING -> Component.translatable("gui.obsidian.objective.processing", objective.recipe);
		};
	}

	public ObjectiveTrackerPayload trackerSnapshot() {
		var rows = objectives().stream().map(objective -> new ObjectiveTrackerPayload.Row(
				objective.id, objectiveLabel(objective), Math.min(objective.target(), objectiveProgress.getOrDefault(objective.id, 0)),
				objective.target(), objective.type == EventObjective.Type.HOLD_AREA,
				objective.marker ? java.util.Optional.of(objective.at(origin)) : java.util.Optional.empty())
		).toList();
		return new ObjectiveTrackerPayload(
				// Built from what the run saves, so the same run keeps the same key across a restart. Only one copy of an
				// event runs per dimension at a time, and the dimension travels alongside. Hashed into a UUID because
				// the packet caps the key at 128 characters and an event's id has no such cap.
				UUID.nameUUIDFromBytes((definition.id + "@" + origin.asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8))
						+ "/" + stageIndex + "/" + runsOfStage,
				level.dimension().identifier(), title(currentStage()), rows);
	}

	private void notifyCompletedObjectives() {
		for (EventObjective objective : objectives()) {
			if (incomplete(objective) || !notifiedObjectives.add(objective.id)) continue;
			Component message = Component.translatable("message.obsidian.objective.complete", objectiveLabel(objective));
			for (ServerPlayer player : bar.getPlayers()) player.sendOverlayMessage(message);
		}
	}

	private boolean near(EventObjective objective, BlockPos position) {
		return position.distSqr(objective.at(origin)) <= (double) objective.radius * objective.radius;
	}

	private boolean incomplete(EventObjective objective) {
		return objectiveProgress.getOrDefault(objective.id, 0) < objective.target();
	}

	/** Explicit sneak-click delivery; one stack is credited to at most one objective. */
	public boolean deliver(Player player, BlockPos clicked, ItemStack held) {
		if (finished || player.level() != level || player.isSpectator() || !player.isAlive()) return false;
		for (EventObjective objective : objectives()) {
			if (objective.type != EventObjective.Type.DELIVERY || !objective.at(origin).equals(clicked)
					|| !incomplete(objective) || !objective.matches(held)) continue;
			int amount = Math.min(held.getCount(), objective.count - objectiveProgress.getOrDefault(objective.id, 0));
			held.shrink(amount);
			objectiveProgress.merge(objective.id, amount, Integer::sum);
			participants.add(player.getUUID());
			credit(player, (long) amount * objective.contributionPoints());
			player.sendOverlayMessage(Component.translatable("message.obsidian.objective.delivery",
					objectiveProgress.get(objective.id), objective.count));
			return true;
		}
		return false;
	}

	/** Reusing one altar never satisfies an objective asking for several structures. */
	public boolean onPattern(BlockPos position, Identifier pattern, Player player) {
		if (finished || player.level() != level || player.isSpectator() || !player.isAlive()) return false;
		boolean changed = false;
		for (EventObjective objective : objectives()) {
			if (objective.type != EventObjective.Type.ACTIVATE_PATTERN || !pattern.equals(objective.pattern)
					|| !near(objective, position) || !incomplete(objective)) continue;
			List<BlockPos> seen = activated.computeIfAbsent(objective.id, _ -> new ArrayList<>());
			if (seen.contains(position)) continue;
			seen.add(position.immutable());
			objectiveProgress.put(objective.id, seen.size());
			participants.add(player.getUUID());
			credit(player, objective.contributionPoints());
			player.sendOverlayMessage(Component.translatable("message.obsidian.objective.activation",
					seen.size(), objective.count));
			changed = true;
		}
		return changed;
	}

	public boolean onProcessing(BlockPos position, Identifier station, String recipe) {
		if (finished) return false;
		boolean changed = false;
		for (EventObjective objective : objectives()) {
			if (objective.type == EventObjective.Type.PROCESSING && station.equals(objective.station)
					&& recipe.equals(objective.recipe) && near(objective, position) && incomplete(objective)) {
				objectiveProgress.merge(objective.id, 1, Integer::sum);
				changed = true;
			}
		}
		return changed;
	}

	private void tickObjectives() {
		for (EventObjective objective : objectives()) {
			if (objective.type != EventObjective.Type.HOLD_AREA || !incomplete(objective)) continue;
			Vec3 centre = Vec3.atCenterOf(objective.at(origin));
			List<ServerPlayer> present = level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()
					&& player.position().distanceToSqr(centre) <= (double) objective.radius * objective.radius).toList();
			if (present.size() >= objective.minPlayers) {
				objectiveProgress.merge(objective.id, 1, Integer::sum);
				present.forEach(player -> participants.add(player.getUUID()));
			} else if (objective.continuous) objectiveProgress.put(objective.id, 0);
		}
	}

	/**
	 * Imposes the arena's weather, remembering what the sky was doing first.
	 *
	 * <p>Weather is server-wide in this version, so this is deliberately the only thing an arena forces:
	 * a fight can ask for a storm, and everyone gets the storm.
	 */
	private void applyArena() {
		WorldEvent.Arena arena = definition.arena;
		if (arena == null || arena.weather == null || arena.weather == WorldEvent.Weather.ANY) return;

		previousRaining = level.isRaining();
		previousThundering = level.isThundering();
		weatherForced = true;
		setWeather(arena.weather == WorldEvent.Weather.RAIN || arena.weather == WorldEvent.Weather.THUNDER,
				arena.weather == WorldEvent.Weather.THUNDER);
	}

	/** Puts the sky back the way the event found it. */
	private void releaseArena() {
		if (!weatherForced) return;
		weatherForced = false;
		setWeather(previousRaining, previousThundering);
	}

	private void setWeather(boolean raining, boolean thundering) {
		// The same call /weather makes, so the change reaches every client the way it normally would.
		level.getServer().setWeatherParameters(raining ? 0 : 6000, raining || thundering ? 6000 : 0,
				raining || thundering, thundering);
	}

	/**
	 * Puts participants who wandered out of the arena back inside it.
	 *
	 * <p>Only participants: someone who was never in the fight is not trapped by walking past it.
	 */
	private void holdInside() {
		WorldEvent.Arena arena = definition.arena;
		if (arena == null || !arena.sealed) return;

		double limit = definition.radius + arena.leewayValue();
		Vec3 centre = Vec3.atCenterOf(origin);
		for (ServerPlayer player : onlineParticipants()) {
			if (player.isSpectator() || player.level() != level) continue;
			Vec3 position = player.position();
			double distance = position.distanceTo(centre);
			if (distance <= limit) continue;

			// Set down just inside the boundary, facing the way they came from.
			Vec3 inside = centre.add(position.subtract(centre).normalize().scale(limit - 1));
			player.teleportTo(inside.x, position.y, inside.z);
		}
	}

	/**
	 * One tick of the event.
	 *
	 * @return whether the event is still running
	 */
	public boolean tick() {
		if (finished) return false;

		updateViewers();
		if (definition.cancelWhenEmpty && bar.getPlayers().isEmpty()) {
			cancel();
			return false;
		}

		ticksInStage++;
		ticksTotal++;
		pruneWave();
		holdInside();

		WorldEvent.Stage stage = currentStage();
		releasePending(stage);
		tickObjectives();
		notifyCompletedObjectives();

		if (definition.timeLimit > 0 && ticksTotal >= definition.timeLimit) {
			fail();
			return false;
		}

		if (hasLost()) {
			fail();
			return false;
		}

		// A trickling wave is not cleared just because the first mob died and the rest have not arrived.
		if (stage != null && stage.advanceWhen != null && !stage.advanceWhen.isManual() && pending.isEmpty()) {
			if (progressOfStage(stage) >= 1.0F) advance();
		}
		bar.setProgress(progress());
		return !finished;
	}

	/** Counts a death towards the current stage, when it is the kind the stage is waiting for. */
	public void onDeath(LivingEntity dead, @Nullable Entity killer) {
		if (finished) return;

		creditKill(dead, killer);

		WorldEvent.Stage stage = currentStage();
		if (stage == null || stage.advanceWhen == null || stage.advanceWhen.kills == null) return;
		if (stage.advanceWhen.kills.entity == null) return;

		if (!stage.advanceWhen.kills.entity.equals(BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()))) return;
		if (dead.level() != level) return;
		if (dead.blockPosition().distSqr(origin) > (long) definition.radius * definition.radius) return;

		killsInStage++;
	}

	/** Ends the current stage and begins the next, completing the event after the last one. */
	public void advance() {
		WorldEvent.Stage stage = currentStage();
		if (stage != null) run(stage.onExit);

		// A repeating stage runs again rather than moving on: the same wave, freshly spawned.
		if (stage != null && (stage.endless() || runsOfStage < stage.repeat)) {
			runsOfStage++;
			restartStage();
			return;
		}

		if (stageIndex + 1 >= definition.stages.size()) {
			complete();
			return;
		}
		enterStage(stageIndex + 1);
	}

	public void complete() {
		if (finished) return;
		finished = true;
		run(definition.getEventActions("on_complete"));
		giveRewards();
		close();
	}

	/**
	 * Hands out the reward tiers. Only on completion — losing a fight pays nothing beyond whatever
	 * {@code on_fail} chooses to give.
	 */
	private void giveRewards() {
		WorldEvent.Rewards rewards = definition.rewards;
		if (rewards == null) return;

		for (ServerPlayer player : onlineParticipants()) {
			runFor(player, rewards.participation);

			if (contribution.getOrDefault(player.getUUID(), 0) >= rewards.threshold()) {
				runFor(player, rewards.contribution);
			}
		}

		ServerPlayer best = topContributor();
		if (best != null) runFor(best, rewards.top);
	}

	/** Highest positive score; ties go to the first participant, consistently across saved runs. */
	private @Nullable ServerPlayer topContributor() {
		UUID best = null;
		int most = 0;

		for (UUID participant : participants) {
			int score = contribution.getOrDefault(participant, 0);
			if (score <= most) continue;
			most = score;
			best = participant;
		}
		return best == null ? null : level.getServer().getPlayerList().getPlayer(best);
	}

	/** Runs an action list for one player. World actions in a reward list still run at the origin. */
	private void runFor(ServerPlayer player, List<Map<String, Object>> actions) {
		if (actions == null || actions.isEmpty()) return;

		InteractionContext ctx = InteractionContext.ofBlock(level, origin, player, null);
		for (Map<String, Object> actionConfig : actions) {
			EventActionHandler.dispatch(ctx, (String) actionConfig.get("action"), actionConfig, "world_event");
		}
	}

	public void cancel() {
		if (finished) return;
		finished = true;
		run(definition.getEventActions("on_cancel"));
		close();
	}

	/**
	 * Credits a participant for killing one of this event's own mobs.
	 *
	 * <p>Only the killing blow counts, which is all the death hook can see. Someone healing, tanking or
	 * building barricades contributes nothing measurable here — which is exactly why the participation
	 * tier exists and why contribution is a bonus on top of it rather than the whole reward.
	 */
	private void creditKill(LivingEntity dead, @Nullable Entity killer) {
		if (!(killer instanceof Player player)) return;
		if (!waveMobs.contains(dead)) return;
		if (!participants.contains(player.getUUID())) return;

		credit(player, definition.rewards == null ? 1 : definition.rewards.killPoints);
	}

	/** Long arithmetic and saturation keep large or repeating events from wrapping into negative scores. */
	private void credit(Player player, long points) {
		if (points <= 0) return;
		contribution.compute(player.getUUID(), (id, previous) ->
				(int) Math.min(Integer.MAX_VALUE, Math.max(0, previous == null ? 0 : previous) + points));
	}

	/**
	 * Whether a {@code fail_when} condition has been met.
	 *
	 * <p>Guards are only checked once some have been spawned: a stage with none has not lost them.
	 */
	private boolean hasLost() {
		WorldEvent.FailWhen failWhen = definition.failWhen;
		if (failWhen == null) return false;

		if (failWhen.guardDies && guardsSpawned && guards.isEmpty()) return true;

		// Compared by block rather than by exact state, so a door opening or a block being waterlogged
		// is not "broken" while breaking or replacing it is.
		return failWhen.blockBroken && !level.getBlockState(origin).is(originBlock.getBlock());
	}

	/** Ran out of time, or lost what it was protecting. Distinct from {@link #cancel()}. */
	public void fail() {
		if (finished) return;
		finished = true;
		run(definition.getEventActions("on_fail"));
		close();
	}

	private void enterStage(int index) {
		stageIndex = index;
		runsOfStage = 1;
		restartStage();
	}

	/** Begins the current stage, or begins it again for a repeat. */
	private void restartStage() {
		ticksInStage = 0;
		killsInStage = 0;
		objectiveProgress.clear();
		notifiedObjectives.clear();
		activated.clear();

		if (stageIndex >= definition.stages.size()) {
			complete();
			return;
		}

		WorldEvent.Stage stage = definition.stages.get(stageIndex);
		bar.setName(title(stage));
		bar.setProgress(0.0F);
		applyBar(stage.bar != null ? stage.bar : definition.bar);
		run(stage.onEnter);
		spawnWave(stage.wave);
	}

	private WorldEvent.Stage currentStage() {
		if (stageIndex < 0 || stageIndex >= definition.stages.size()) return null;
		return definition.stages.get(stageIndex);
	}

	/** How far through the current stage the event is, 0–1. A manual stage sits at zero. */
	private float progress() {
		WorldEvent.Stage stage = currentStage();
		return stage == null ? 1.0F : progressOfStage(stage);
	}

	private float progressOfStage(WorldEvent.Stage stage) {
		float progress = legacyProgress(stage);
		for (EventObjective objective : stage.advanceWhen == null ? List.<EventObjective>of() : stage.advanceWhen.objectives) {
			progress = Math.min(progress, Math.clamp((float) objectiveProgress.getOrDefault(objective.id, 0)
					/ objective.target(), 0.0F, 1.0F));
		}
		return progress;
	}

	private float legacyProgress(WorldEvent.Stage stage) {
		WorldEvent.Advance advance = stage.advanceWhen;
		if (advance == null || advance.isManual()) return 0.0F;

		if (advance.waveCleared) {
			// A wave that spawned nothing is already cleared, or the stage would never end.
			if (waveSize <= 0) return 1.0F;

			if (stage.wave != null && stage.wave.trackHealth && waveHealth > 0.0F) {
				return Math.clamp(1.0F - remainingHealth() / waveHealth, 0.0F, 1.0F);
			}
			return Math.clamp((float) (waveSize - waveMobs.size()) / waveSize, 0.0F, 1.0F);
		}

		if (advance.kills != null && advance.kills.entity != null) {
			return Math.clamp((float) killsInStage / advance.kills.count(), 0.0F, 1.0F);
		}
		return advance.duration <= 0 ? 1.0F : Math.clamp((float) ticksInStage / advance.duration, 0.0F, 1.0F);
	}

	private Component title(WorldEvent.Stage stage) {
		if (stage != null && stage.name != null) return stage.name.getName();
		if (definition.name != null) return definition.name.getName();
		return Component.literal(definition.id == null ? "" : definition.id.getPath());
	}

	/** Adds players who have come into range and drops those who have left. */
	private void updateViewers() {
		double radiusSq = (double) definition.radius * definition.radius;
		Vec3 centre = Vec3.atCenterOf(origin);

		// Walked over a copy: removing from the bar while iterating its own view would fail, and a
		// player who logged out or changed dimension is no longer in level.players() to be caught below.
		for (ServerPlayer viewer : List.copyOf(bar.getPlayers())) {
			if (viewer.level() != level || viewer.position().distanceToSqr(centre) > radiusSq) {
				bar.removePlayer(viewer);
			}
		}

		for (ServerPlayer player : level.players()) {
			if (player.position().distanceToSqr(centre) > radiusSq) continue;

			bar.addPlayer(player);
			// Once a participant, always a participant: someone who fought the first wave and died is
			// still owed the reward at the end.
			participants.add(player.getUUID());
		}
	}

	/**
	 * Spawns a wave, scattered around the origin and scaled for how many players are taking part.
	 */
	private void spawnWave(WorldEvent.@Nullable Wave wave) {
		waveMobs.clear();
		pending.clear();
		waveSize = 0;
		waveHealth = 0.0F;
		ticksSinceSpawn = 0;
		if (wave == null || wave.spawns.isEmpty()) return;

		int players = Math.max(1, bar.getPlayers().size());

		// Built as a list first: the wave's size is known up front even when it arrives over time, so
		// the bar has something to measure against from the first tick.
		for (WorldEvent.Wave.Spawn spawn : wave.spawns) {
			if (spawn.entity == null) continue;

			if (BuiltInRegistries.ENTITY_TYPE.getValue(spawn.entity) == null) {
				Obsidian.LOGGER.warn("World event {} spawns unknown entity {}.", definition.id, spawn.entity);
				continue;
			}

			// Guards arrive at once and are never part of the wave's size: the stage is not waiting for
			// them to die, and scaling the villager you are protecting with the party size is nonsense.
			// They are spawned once for the whole event, so a repeating stage does not stack up villagers.
			if (spawn.guard) {
				if (guardsSpawned) continue;

				for (int i = 0; i < spawn.count(); i++) {
					Entity guard = spawnOne(spawn, wave);
					if (guard != null) guards.add(guard);
				}
				guardsSpawned = !guards.isEmpty();
				continue;
			}

			int count = wave.scaledCount(spawn.count(), players);
			for (int i = 0; i < count; i++) pending.add(spawn);
		}
		waveSize = pending.size();

		if (wave.intervalTicks() == 0) {
			// Spawned in one go: releasePending would otherwise take a tick each.
			while (!pending.isEmpty()) release(wave);
		}
	}

	/** Lets the next mob of a trickling wave arrive, when it is due. */
	private void releasePending(WorldEvent.@Nullable Stage stage) {
		if (pending.isEmpty() || stage == null || stage.wave == null) return;

		int interval = stage.wave.intervalTicks();
		if (interval == 0) return;

		if (++ticksSinceSpawn < interval) return;
		ticksSinceSpawn = 0;
		release(stage.wave);
	}

	private void release(WorldEvent.Wave wave) {
		WorldEvent.Wave.Spawn spawn = pending.removeFirst();

		Entity mob = spawnOne(spawn, wave);
		if (mob == null) {
			// Nowhere to put it. It still counted towards the wave's size, so drop that too or the
			// stage could never finish.
			waveSize = Math.max(0, waveSize - 1);
			return;
		}

		waveMobs.add(mob);
		if (mob instanceof LivingEntity living) waveHealth += living.getMaxHealth();
	}

	/** The health left across the wave, for a bar that follows it. */
	private float remainingHealth() {
		float total = 0.0F;
		for (Entity mob : waveMobs) {
			if (mob instanceof LivingEntity living) total += Math.max(0.0F, living.getHealth());
		}
		return total;
	}

	private @Nullable Entity spawnOne(WorldEvent.Wave.Spawn spawn, WorldEvent.Wave wave) {
		for (int attempt = 0; attempt < wave.attempts(); attempt++) {
			BlockPos at = scatter(wave.spreadBlocks());
			if (!isFree(at)) continue;

			Entity mob = MobSpawner.spawn(level, at, spawn);
			if (mob != null) return mob;
		}
		return null;
	}

	/** A ground position within {@code spread} blocks of the origin. */
	private BlockPos scatter(int spread) {
		if (spread <= 0) return origin;

		int x = origin.getX() + level.getRandom().nextInt(spread * 2 + 1) - spread;
		int z = origin.getZ() + level.getRandom().nextInt(spread * 2 + 1) - spread;
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		return new BlockPos(x, y, z);
	}

	/** Two blocks of clear space, which is enough for the mobs a wave is usually made of. */
	private boolean isFree(BlockPos at) {
		return level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir();
	}

	/** Drops mobs that have died, despawned or been removed some other way. */
	private void pruneWave() {
		waveMobs.removeIf(mob -> mob.isRemoved() || !mob.isAlive());
		guards.removeIf(guard -> guard.isRemoved() || !guard.isAlive());
	}

	private void close() {
		releaseArena();
		WorldEvent.Stage stage = currentStage();
		if (stage != null && stage.wave != null && stage.wave.despawnOnEnd) {
			waveMobs.forEach(Entity::discard);
		}
		waveMobs.clear();

		bar.removeAllPlayers();
		bar.setVisible(false);
	}

	/**
	 * Runs an action list.
	 *
	 * <p>Actions that act on the world run once, at the event's origin. Actions that act on a player run
	 * once **per participant** — which is what makes {@code send_message} an announcement and
	 * {@code give_item} a reward, rather than something with nobody to apply it to.
	 */
	private void run(List<Map<String, Object>> actions) {
		if (actions == null || actions.isEmpty()) return;

		InteractionContext worldCtx = InteractionContext.ofBlock(level, origin, null, null);

		for (Map<String, Object> actionConfig : actions) {
			String action = (String) actionConfig.get("action");

			if (!EventActionHandler.needsPlayer(action)) {
				EventActionHandler.dispatch(worldCtx, action, actionConfig, "world_event");
				continue;
			}

			for (ServerPlayer player : onlineParticipants()) {
				EventActionHandler.dispatch(InteractionContext.ofBlock(level, origin, player, null),
						action, actionConfig, "world_event");
			}
		}
	}

	/** The participants who are still connected. Someone who logged out simply misses out. */
	private List<ServerPlayer> onlineParticipants() {
		List<ServerPlayer> online = new ArrayList<>();
		for (UUID id : participants) {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
			if (player != null) online.add(player);
		}
		return online;
	}
}
