package io.github.vampirestudios.obsidian.minecraft.obsidian;

import com.mojang.serialization.Codec;
import io.github.vampirestudios.obsidian.Const;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What packs have chosen to remember about each player: named numbers, kept with the world.
 *
 * <p>A flag is a value of one, a counter is whatever it was last set to, and zero is the same as never
 * having been set — so nothing is stored for it and "is this flag set" needs no notion of "missing".
 * Keyed by player id rather than held on the player, which is what lets it outlive death and be read
 * for someone who is offline.
 */
public class PlayerStateData extends SavedData {

	public static final SavedDataType<PlayerStateData> TYPE = new SavedDataType<>(
			Const.id("player_state"), PlayerStateData::new, codec(), DataFixTypes.LEVEL);

	private final Map<UUID, Map<String, Double>> players = new HashMap<>();

	public PlayerStateData() {
	}

	private PlayerStateData(Map<UUID, Map<String, Double>> saved) {
		saved.forEach((player, values) -> players.put(player, new HashMap<>(values)));
	}

	private static Codec<PlayerStateData> codec() {
		return Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(Codec.STRING, Codec.DOUBLE))
				.optionalFieldOf("players", Map.of()).codec()
				.xmap(PlayerStateData::new, data -> data.players);
	}

	public double get(UUID player, String key) {
		Map<String, Double> values = players.get(player);
		return values == null ? 0.0D : values.getOrDefault(key, 0.0D);
	}

	/** Stores a value. Returns whether anything changed, so the caller knows whether to tell the client. */
	public boolean set(UUID player, String key, double value) {
		if (get(player, key) == value) return false;

		if (value == 0.0D) {
			Map<String, Double> values = players.get(player);
			values.remove(key);
			if (values.isEmpty()) players.remove(player);
		} else {
			players.computeIfAbsent(player, id -> new HashMap<>()).put(key, value);
		}
		setDirty();
		return true;
	}

	/** Forgets everything about one player. Returns whether there was anything to forget. */
	public boolean clear(UUID player) {
		if (players.remove(player) == null) return false;
		setDirty();
		return true;
	}

	public Map<String, Double> all(UUID player) {
		return Map.copyOf(players.getOrDefault(player, Map.of()));
	}
}
