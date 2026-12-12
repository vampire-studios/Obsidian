package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.ui.GUI;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * A pack-defined screen, sent to the client as its menu opens.
 *
 * <p>The definition travels rather than its id, for the same reason a station's look does: a player without
 * the pack still sees the screen the server opened. It rides as the JSON the pack authored, so the wire
 * format cannot drift out of step with the format as fields are added to it.
 */
public record JsonGuiPayload(String definition) {

	/** A screen definition is widgets and slots; generous for that, and far short of a novel. */
	private static final int MAX_LENGTH = 32768;

	public static final StreamCodec<RegistryFriendlyByteBuf, JsonGuiPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> buffer.writeUtf(payload.definition, MAX_LENGTH),
			buffer -> new JsonGuiPayload(buffer.readUtf(MAX_LENGTH))
	);

	public static JsonGuiPayload of(GUI gui) {
		return new JsonGuiPayload(BaseGson.GSON.toJsonTree(gui).toString());
	}

	/**
	 * The screen the server sent, or an empty one when it cannot be read — a menu is built either way, so a
	 * malformed screen costs the pack its widgets rather than leaving the player stuck.
	 */
	public GUI gui() {
		try {
			GUI gui = BaseGson.GSON.fromJson(definition, GUI.class);
			return gui != null ? gui : new GUI();
		} catch (RuntimeException ignored) {
			return new GUI();
		}
	}
}
