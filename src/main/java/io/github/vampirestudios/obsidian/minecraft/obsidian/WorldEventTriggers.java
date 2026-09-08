package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.world.WorldEvent;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.List;

/**
 * Starts events that declare {@code start_when}, so a pack can have things happen to players rather
 * than only things players set off.
 *
 * <p>A candidate is a player: conditions are asked about where that player is standing, and the event
 * begins there. At most one copy of an event starts per level per check, so a crowd standing together
 * cannot roll the dice once each and start five sieges on the same spot.
 */
public final class WorldEventTriggers {

	private WorldEventTriggers() {
	}

	static void scan(MinecraftServer server, long ticks) {
		for (WorldEvent definition : ContentRegistries.WORLD_EVENTS) {
			WorldEvent.StartWhen when = definition.startWhen;
			if (when == null || definition.id == null) continue;
			if (ticks % when.checkIntervalTicks() != 0) continue;

			for (ServerLevel level : server.getAllLevels()) {
				tryLevel(level, definition, when);
			}
		}
	}

	private static void tryLevel(ServerLevel level, WorldEvent definition, WorldEvent.StartWhen when) {
		if (!dimensionAllowed(when, level)) return;
		// Asked before the per-player work: a unique event already running cannot start again anyway.
		if (definition.unique && WorldEventManager.isRunning(level, definition.id)) return;
		if (!weatherMatches(when.weather, level)) return;
		if (when.timeOfDay != null && !when.timeOfDay.contains(level.getDefaultClockTime())) return;

		List<ServerPlayer> candidates = new ArrayList<>();
		for (ServerPlayer player : level.players()) {
			// A spectator is not somewhere in the sense the conditions mean.
			if (!player.isSpectator()) candidates.add(player);
		}
		if (candidates.isEmpty()) return;

		for (ServerPlayer player : candidates) {
			BlockPos origin = player.blockPosition();
			if (!biomeMatches(when, level, origin)) continue;
			if (nearby(candidates, player, definition.radius) < when.minPlayersValue()) continue;
			if (level.getRandom().nextDouble() >= when.chanceValue()) continue;

			if (WorldEventManager.start(level, origin, definition.id) != null) return;
		}
	}

	private static boolean dimensionAllowed(WorldEvent.StartWhen when, ServerLevel level) {
		if (when.dimensions == null || when.dimensions.isEmpty()) return true;
		Identifier here = level.dimension().identifier();
		return when.dimensions.contains(here);
	}

	private static boolean weatherMatches(WorldEvent.Weather weather, ServerLevel level) {
		return switch (weather == null ? WorldEvent.Weather.ANY : weather) {
			case CLEAR -> !level.isRaining() && !level.isThundering();
			case RAIN -> level.isRaining() && !level.isThundering();
			case THUNDER -> level.isThundering();
			default -> true;
		};
	}

	private static boolean biomeMatches(WorldEvent.StartWhen when, ServerLevel level, BlockPos pos) {
		if (when.biomes == null || when.biomes.isEmpty()) return true;

		var biome = level.getBiome(pos);
		for (String entry : when.biomes) {
			if (entry == null || entry.isBlank()) continue;
			boolean tag = entry.startsWith("#");
			Identifier id = Identifier.tryParse(tag ? entry.substring(1) : entry);
			if (id == null) continue;
			if (tag ? biome.is(TagKey.create(Registries.BIOME, id)) : biome.is(id)) return true;
		}
		return false;
	}

	private static int nearby(List<ServerPlayer> candidates, ServerPlayer player, int radius) {
		double range = (double) radius * radius;
		int count = 0;
		for (ServerPlayer other : candidates) {
			if (other.distanceToSqr(player) <= range) count++;
		}
		return count;
	}
}
