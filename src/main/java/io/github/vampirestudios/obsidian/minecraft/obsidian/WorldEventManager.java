package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.obsidian.world.WorldEvent;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The running {@link WorldEvent}s.
 *
 * <p>An event lives only as long as the server does unless it asks for {@code persist}: a fight that is
 * interrupted by a restart is simply over, which is the behaviour a pack wants far more often than a
 * half-finished siege resuming into an empty world. A persisted run is written to its level and picked
 * back up at the start of the stage it was on.
 */
public final class WorldEventManager {

	private static final List<WorldEventInstance> RUNNING = new ArrayList<>();

	/** When each event last ended, per dimension, for {@code cooldown}. Cleared with the server. */
	private static final Map<String, Long> ENDED = new HashMap<>();

	/** Levels whose saved runs have been read back. A dimension can first appear long after startup. */
	private static final Set<ResourceKey<Level>> RESTORED = new HashSet<>();

	/**
	 * Ticks since the server started, counted here rather than read from the level: cooldowns want
	 * elapsed real ticks, and a level's clock can be set, slowed or frozen by a pack or a command.
	 */
	private static long ticks;

	private WorldEventManager() {
	}

	public static void registerInteractions() {
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(level instanceof ServerLevel server) || player.isSpectator() || !player.isShiftKeyDown()
					|| hand != net.minecraft.world.InteractionHand.MAIN_HAND) return net.minecraft.world.InteractionResult.PASS;
			var held = player.getItemInHand(hand);
			if (held.isEmpty()) return net.minecraft.world.InteractionResult.PASS;
			for (WorldEventInstance instance : RUNNING.stream().filter(run -> run.level() == server && !run.finished())
					.sorted(java.util.Comparator.comparingDouble(run -> run.origin().distSqr(hit.getBlockPos()))).toList()) {
				if (instance.deliver(player, hit.getBlockPos(), held)) {
					if (instance.definition().persist) save(server);
					return net.minecraft.world.InteractionResult.SUCCESS;
				}
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
	}

	public static void onPattern(ServerLevel level, BlockPos at, Identifier pattern, net.minecraft.world.entity.player.Player player) {
		boolean changed = false;
		for (WorldEventInstance instance : List.copyOf(RUNNING)) {
			if (instance.level() == level && instance.onPattern(at, pattern, player) && instance.definition().persist) changed = true;
		}
		if (changed) save(level);
	}

	public static void onProcessing(ServerLevel level, BlockPos at, Identifier station, String recipe) {
		boolean changed = false;
		for (WorldEventInstance instance : List.copyOf(RUNNING)) {
			if (instance.level() == level && instance.onProcessing(at, station, recipe) && instance.definition().persist) changed = true;
		}
		if (changed) save(level);
	}

	/**
	 * Starts an event at a position. Several copies of the same event can run at once, in different
	 * places — a siege at two villages is two instances.
	 *
	 * @return the instance, or null when the event is not registered
	 */
	public static @Nullable WorldEventInstance start(ServerLevel level, BlockPos origin, Identifier id) {
		WorldEvent definition = ContentRegistries.WORLD_EVENTS.getValue(id);
		if (definition == null) {
			Obsidian.LOGGER.warn("Tried to start unknown world event {}.", id);
			return null;
		}

		if (definition.unique && isRunning(level, id)) {
			Obsidian.LOGGER.debug("World event {} is unique and already running in {}.", id, level.dimension().identifier());
			return null;
		}

		if (onCooldown(level, id, definition)) {
			Obsidian.LOGGER.debug("World event {} is still on cooldown.", id);
			return null;
		}

		WorldEventInstance instance = new WorldEventInstance(definition, level, origin);
		RUNNING.add(instance);
		instance.start();
		if (definition.persist) save(level);
		return instance;
	}

	/** Advances the nearest running copy of an event, for a manual stage. */
	public static boolean advance(ServerLevel level, BlockPos near, Identifier id) {
		WorldEventInstance instance = nearest(level, near, id);
		if (instance == null) return false;

		instance.advance();
		return true;
	}

	/** Cancels the nearest running copy of an event. */
	public static boolean stop(ServerLevel level, BlockPos near, Identifier id) {
		WorldEventInstance instance = nearest(level, near, id);
		if (instance == null) return false;

		instance.cancel();
		return true;
	}

	/** How often saved runs are rewritten. A few seconds of drift in an elapsed counter costs nothing. */
	private static final int SAVE_INTERVAL = 200;

	/** Ticks every running event and drops the ones that ended. */
	public static void tick(MinecraftServer server) {
		ticks++;
		for (ServerLevel level : server.getAllLevels()) {
			if (RESTORED.add(level.dimension())) restore(level);
		}
		WorldEventTriggers.scan(server, ticks);

		Set<ServerLevel> changed = new HashSet<>();
		// Stage actions may start another event; walk a snapshot instead of invalidating an iterator.
		for (WorldEventInstance instance : List.copyOf(RUNNING)) {
			if (instance.tick()) continue;

			noteEnded(instance);
			RUNNING.remove(instance);
			if (instance.definition().persist) changed.add(instance.level());
		}
		if (ticks % SAVE_INTERVAL == 0) {
			for (WorldEventInstance instance : RUNNING) {
				if (instance.definition().persist) changed.add(instance.level());
			}
		}
		changed.forEach(WorldEventManager::save);
		if (ticks % 5 == 0) ObjectiveTracker.update(server, RUNNING);
	}

	/** Reads one level's saved runs back after a restart. */
	private static void restore(ServerLevel level) {
		for (WorldEventData.Entry entry : level.getDataStorage().computeIfAbsent(WorldEventData.TYPE).entries()) {
			WorldEvent definition = ContentRegistries.WORLD_EVENTS.getValue(entry.event());
			if (definition == null || !definition.persist) {
				// The pack is gone, or no longer asks to be remembered: let the run go rather than guess.
				continue;
			}
			WorldEventInstance instance = new WorldEventInstance(definition, level, entry.origin());
			RUNNING.add(instance);
			instance.resume(entry.stage(), entry.runs(), entry.ticks(), entry.participants(), entry.contribution());
			instance.restoreObjectives(entry.objectives(), entry.activated());
			if (instance.finished()) RUNNING.remove(instance);
		}
	}

	/** Writes one level's saved runs; the running list is the source of truth. */
	private static void save(ServerLevel level) {
		List<WorldEventData.Entry> entries = new ArrayList<>();
		for (WorldEventInstance instance : RUNNING) {
			if (instance.level() != level || instance.finished()) continue;
			if (!instance.definition().persist || instance.definition().id == null) continue;
			entries.add(instance.snapshot());
		}
		level.getDataStorage().computeIfAbsent(WorldEventData.TYPE).replace(entries);
	}

	/**
	 * Offers a death to every running event; each decides whether it was waiting for one, and whether
	 * the killer earns credit for it.
	 */
	public static void onDeath(LivingEntity dead, @Nullable Entity killer) {
		if (RUNNING.isEmpty()) return;
		// Copied: an event completing on this death removes itself from the list.
		for (WorldEventInstance instance : List.copyOf(RUNNING)) {
			instance.onDeath(dead, killer);
		}
	}

	/** Starts the cooldown for an event that has just ended. */
	private static void noteEnded(WorldEventInstance instance) {
		WorldEvent definition = instance.definition();
		if (definition.cooldown <= 0 || definition.id == null) return;

		ENDED.put(cooldownKey(instance.level(), definition.id), ticks);
	}

	private static boolean onCooldown(ServerLevel level, Identifier id, WorldEvent definition) {
		if (definition.cooldown <= 0) return false;

		Long ended = ENDED.get(cooldownKey(level, id));
		return ended != null && ticks - ended < definition.cooldown;
	}

	private static String cooldownKey(ServerLevel level, Identifier id) {
		return level.dimension().identifier() + "|" + id;
	}

	/**
	 * Drops everything, for a server stopping or a world unloading.
	 *
	 * <p>A run that asked to be remembered is put away rather than cancelled: cancelling it would fire
	 * {@code on_cancel} and start its cooldown, which is exactly what persisting is meant to avoid. Its
	 * final counters are saved before the instances are suspended.
	 */
	public static void clear() {
		RUNNING.stream().filter(instance -> instance.definition().persist).map(WorldEventInstance::level)
				.distinct().toList().forEach(WorldEventManager::save);
		for (WorldEventInstance instance : List.copyOf(RUNNING)) {
			if (instance.definition().persist) instance.suspend();
			else instance.cancel();
		}
		RUNNING.clear();
		ENDED.clear();
		RESTORED.clear();
		ObjectiveTracker.clear();
	}

	/** Whether a copy of this event is already running in that dimension. */
	public static boolean isRunning(ServerLevel level, Identifier id) {
		for (WorldEventInstance instance : RUNNING) {
			if (instance.finished() || instance.level() != level) continue;
			if (id.equals(instance.definition().id)) return true;
		}
		return false;
	}

	/** The closest running copy of an event in the same level, or null when none is running. */
	private static @Nullable WorldEventInstance nearest(ServerLevel level, BlockPos near, Identifier id) {
		WorldEventInstance best = null;
		double bestDistance = Double.MAX_VALUE;

		for (WorldEventInstance instance : RUNNING) {
			if (instance.finished()) continue;
			if (instance.level() != level) continue;
			if (!id.equals(instance.definition().id)) continue;

			double distance = instance.origin().distSqr(near);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = instance;
			}
		}
		return best;
	}
}
