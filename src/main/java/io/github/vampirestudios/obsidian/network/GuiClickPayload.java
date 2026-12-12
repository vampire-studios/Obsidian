package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.Const;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A widget on a pack-defined screen was clicked.
 *
 * <p>Carries only which menu and which widget, so nothing a client sends decides what happens: the server
 * looks the widget up in the screen it actually opened and runs that screen's own actions.
 */
public record GuiClickPayload(int containerId, String widget) implements CustomPacketPayload {

	/** Long enough for a widget id, short enough that a hostile client cannot send a story. */
	private static final int MAX_LENGTH = 128;

	public static final Type<GuiClickPayload> TYPE = new Type<>(Const.id("gui_click"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GuiClickPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> {
				buffer.writeVarInt(payload.containerId);
				buffer.writeUtf(payload.widget, MAX_LENGTH);
			},
			buffer -> new GuiClickPayload(buffer.readVarInt(), buffer.readUtf(MAX_LENGTH))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
