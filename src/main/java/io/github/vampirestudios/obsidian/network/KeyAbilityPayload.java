package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.Const;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A pack key binding was pressed or let go.
 *
 * <p>Carries only which binding, so nothing a client sends decides what happens: the server looks the
 * binding up and runs that binding's own actions, after its own cooldown check.
 */
public record KeyAbilityPayload(Identifier key, boolean pressed) implements CustomPacketPayload {

	public static final Type<KeyAbilityPayload> TYPE = new Type<>(Const.id("key_ability"));

	public static final StreamCodec<RegistryFriendlyByteBuf, KeyAbilityPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> {
				Identifier.STREAM_CODEC.encode(buffer, payload.key);
				buffer.writeBoolean(payload.pressed);
			},
			buffer -> new KeyAbilityPayload(Identifier.STREAM_CODEC.decode(buffer), buffer.readBoolean())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
