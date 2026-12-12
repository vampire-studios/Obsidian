package io.github.vampirestudios.obsidian.client;

import io.github.vampirestudios.obsidian.network.PlayerStatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.util.HashMap;
import java.util.Map;

/** The client's copy of this player's flags and counters. Read-only here; the server owns them. */
public final class ClientPlayerState {

	private static final Map<String, Double> VALUES = new HashMap<>();

	private ClientPlayerState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(PlayerStatePayload.TYPE, (payload, context) -> {
			if (payload.reset()) VALUES.clear();
			payload.values().forEach((key, value) -> {
				if (value == 0.0D) VALUES.remove(key);
				else VALUES.put(key, value);
			});
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> VALUES.clear());
	}

	/** A value, or zero when it was never set. */
	public static double get(String key) {
		return VALUES.getOrDefault(key, 0.0D);
	}
}
