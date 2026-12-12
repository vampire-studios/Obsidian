package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.network.ObjectiveTrackerPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Nearest event wins; unchanged rows do not produce repeat packets. */
public final class ObjectiveTracker {
	private static final Map<UUID, ObjectiveTrackerPayload> SENT = new HashMap<>();

	private ObjectiveTracker() {
	}

	public static void register() {
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SENT.remove(handler.player.getUUID()));
	}

	public static void clear() {
		SENT.clear();
	}

	public static void update(MinecraftServer server, List<WorldEventInstance> events) {
		for (var player : server.getPlayerList().getPlayers()) {
			var nearest = events.stream().filter(event -> !event.finished() && event.definition().tracker
							&& event.hasObjectives() && event.level() == player.level() && player.isAlive() && !player.isSpectator()
							&& player.position().distanceToSqr(Vec3.atCenterOf(event.origin())) <= (double) event.definition().radius * event.definition().radius)
					.min(Comparator.comparingDouble(event -> player.position().distanceToSqr(Vec3.atCenterOf(event.origin()))));
			ObjectiveTrackerPayload payload = nearest.map(WorldEventInstance::trackerSnapshot).orElse(ObjectiveTrackerPayload.EMPTY);
			if (!payload.equals(SENT.get(player.getUUID()))) {
				ServerPlayNetworking.send(player, payload);
				SENT.put(player.getUUID(), payload);
			}
		}
	}
}
