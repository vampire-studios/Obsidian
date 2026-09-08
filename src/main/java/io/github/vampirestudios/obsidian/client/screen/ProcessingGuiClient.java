package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.network.ProcessingGuiPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Holds the settings for the station menu that is about to open.
 *
 * <p>The server sends them immediately before the open-screen packet, and the play connection keeps
 * packets in order, so they are always here by the time the menu is built. A player has one menu open
 * at a time, so one pending value is enough; anything that arrives without a menu following it is
 * simply replaced by the next one.
 */
@Environment(EnvType.CLIENT)
public final class ProcessingGuiClient {

	private static ProcessingSettings.Gui pending;

	private ProcessingGuiClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ProcessingGuiPayload.TYPE,
				(payload, context) -> pending = payload.read());
	}

	/**
	 * Takes the settings meant for the menu being built now.
	 *
	 * @return the station's settings, or null when none arrived and the defaults should stand
	 */
	public static ProcessingSettings.Gui take() {
		ProcessingSettings.Gui gui = pending;
		pending = null;
		return gui;
	}
}
