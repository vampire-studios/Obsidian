package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The look and layout of the station whose menu is about to open.
 *
 * <p>The client builds its half of a menu from the menu type alone, which knows the station's shape but
 * not which station it is. Sending the resolved settings just before the screen opens is what lets a
 * pack decide where the slots sit and what the screen looks like — and it works for a station the
 * client has no definition for, because the numbers travel rather than a reference to them.
 *
 * <p>The settings ride as JSON: it is the same object the pack authored, so the wire format cannot
 * drift out of step with the format as fields are added to it.
 */
public record ProcessingGuiPayload(String gui) implements CustomPacketPayload {

	/** Generous for a handful of numbers, small enough that a hostile server cannot send a novel. */
	private static final int MAX_LENGTH = 8192;

	public static final CustomPacketPayload.Type<ProcessingGuiPayload> TYPE =
			new CustomPacketPayload.Type<>(Const.id("processing_gui"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ProcessingGuiPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> buffer.writeUtf(payload.gui(), MAX_LENGTH),
			buffer -> new ProcessingGuiPayload(buffer.readUtf(MAX_LENGTH)));

	/** Serialises a station's settings with its slot positions filled in. */
	public static ProcessingGuiPayload of(ProcessingSettings settings) {
		ProcessingSettings.Gui gui = settings.gui == null ? new ProcessingSettings.Gui() : settings.gui;
		ProcessingSettings.Gui resolved = new ProcessingSettings.Gui();
		resolved.title = gui.title;
		resolved.showLabels = gui.showLabels;
		resolved.colors = gui.colors;
		resolved.progress = gui.progress;
		resolved.fuelGauge = gui.fuelGauge;
		// Always sent, so the client never has to work out a default that the server already knows.
		resolved.slots = settings.slotPositions();
		return new ProcessingGuiPayload(BaseGson.GSON.toJson(resolved));
	}

	/** @return the settings this payload carries, or null when they cannot be read */
	public ProcessingSettings.Gui read() {
		try {
			return BaseGson.GSON.fromJson(gui, ProcessingSettings.Gui.class);
		} catch (RuntimeException ignored) {
			return null;
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
