package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.Const;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.HashMap;
import java.util.Map;

/**
 * A player's own flags and counters, sent to that player only so a HUD can draw them.
 *
 * <p>With {@code reset} the values are everything the player has, replacing what the client knew; without
 * it they are changes to apply on top. A value of zero means the entry is gone.
 */
public record PlayerStatePayload(boolean reset, Map<String, Double> values) implements CustomPacketPayload {
	public static final int MAX_KEY_LENGTH = 128;
	public static final int MAX_ENTRIES = 4096;

	public static final Type<PlayerStatePayload> TYPE = new Type<>(Const.id("player_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PlayerStatePayload> CODEC = StreamCodec.of((buffer, payload) -> {
		buffer.writeBoolean(payload.reset);
		int size = Math.min(payload.values.size(), MAX_ENTRIES);
		buffer.writeVarInt(size);
		int written = 0;
		for (Map.Entry<String, Double> entry : payload.values.entrySet()) {
			if (written++ >= size) break;
			buffer.writeUtf(entry.getKey(), MAX_KEY_LENGTH);
			buffer.writeDouble(entry.getValue());
		}
	}, buffer -> {
		boolean reset = buffer.readBoolean();
		int size = buffer.readVarInt();
		if (size < 0 || size > MAX_ENTRIES) throw new IllegalArgumentException("Too many player state entries");
		Map<String, Double> values = new HashMap<>(size);
		for (int i = 0; i < size; i++) {
			String key = buffer.readUtf(MAX_KEY_LENGTH);
			values.put(key, buffer.readDouble());
		}
		return new PlayerStatePayload(reset, Map.copyOf(values));
	});

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
