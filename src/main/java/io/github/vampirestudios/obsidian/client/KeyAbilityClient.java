package io.github.vampirestudios.obsidian.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.obsidian.KeyBinding;
import io.github.vampirestudios.obsidian.network.KeyAbilityPayload;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The client's half of a pack key binding: an entry on the controls screen, and a message to the server
 * when it is pressed or let go. What the key does is not known here.
 */
public final class KeyAbilityClient {

	private record Bound(Identifier id, KeyMapping mapping) {
	}

	private static final List<Bound> BOUND = new ArrayList<>();
	/** Bindings the server was told are down, so each gets exactly one release. */
	private static final Set<Identifier> DOWN = new HashSet<>();
	private static KeyMapping.Category packCategory;

	private KeyAbilityClient() {
	}

	/** Has to run during client start-up: key mappings registered after the options load are not saved. */
	public static void register() {
		ContentRegistries.KEY_ABILITIES.entrySet().forEach(entry -> {
			Identifier id = entry.getKey().identifier();
			KeyBinding definition = entry.getValue();
			try {
				InputConstants.Key key = parse(definition.key, id);
				KeyMapping mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
						definition.translationKey(), key.getType(), key.getValue(), category(definition.category)));
				BOUND.add(new Bound(id, mapping));

				if (definition.name != null && definition.name.translations != null && !definition.name.translations.isEmpty()) {
					definition.name.translations.forEach((language, text) ->
							ClientInit.addTranslation(id.getNamespace(), language, definition.translationKey(), text));
				} else {
					String text = definition.name != null && definition.name.text != null && !definition.name.text.isEmpty()
							? definition.name.text
							: id.getPath();
					ClientInit.addTranslation(id.getNamespace(), "en_us", definition.translationKey(), text);
				}
			} catch (RuntimeException failed) {
				Obsidian.LOGGER.warn("Could not register key binding {}: {}", id, failed.getMessage());
			}
		});

		if (!BOUND.isEmpty()) ClientTickEvents.END_CLIENT_TICK.register(KeyAbilityClient::tick);
	}

	private static void tick(Minecraft client) {
		if (client.player == null) {
			DOWN.clear();
			return;
		}

		for (Bound bound : BOUND) {
			boolean pressed = false;
			while (bound.mapping().consumeClick()) pressed = true;

			if (pressed && DOWN.add(bound.id())) send(bound.id(), true);
			if (!bound.mapping().isDown() && DOWN.remove(bound.id())) send(bound.id(), false);
		}
	}

	private static void send(Identifier id, boolean pressed) {
		if (ClientPlayNetworking.canSend(KeyAbilityPayload.TYPE)) {
			ClientPlayNetworking.send(new KeyAbilityPayload(id, pressed));
		}
	}

	/**
	 * Reads a pack's key name. {@code r} and {@code left_shift} are the friendly spellings of vanilla's
	 * {@code key.keyboard.r} and {@code key.keyboard.left.shift}; a name that already starts with
	 * {@code key.} is taken as vanilla's own. One that cannot be read leaves the binding unbound.
	 */
	private static InputConstants.Key parse(String declared, Identifier id) {
		if (declared == null || declared.isBlank()) return InputConstants.UNKNOWN;

		String name = declared.trim().toLowerCase(Locale.ROOT);
		if (!name.startsWith("key.")) name = "key.keyboard." + name.replace('_', '.').replace(' ', '.');
		try {
			return InputConstants.getKey(name);
		} catch (RuntimeException unknown) {
			Obsidian.LOGGER.warn("Key binding {} names an unknown key \"{}\", so it starts unbound.", id, declared);
			return InputConstants.UNKNOWN;
		}
	}

	private static KeyMapping.Category category(String declared) {
		if (declared != null) {
			switch (declared.toLowerCase(Locale.ROOT)) {
				case "movement":
					return KeyMapping.Category.MOVEMENT;
				case "gameplay":
					return KeyMapping.Category.GAMEPLAY;
				case "inventory":
					return KeyMapping.Category.INVENTORY;
				case "misc":
					return KeyMapping.Category.MISC;
				case "multiplayer":
					return KeyMapping.Category.MULTIPLAYER;
				case "creative":
					return KeyMapping.Category.CREATIVE;
				case "spectator":
					return KeyMapping.Category.SPECTATOR;
				default:
					break;
			}
		}
		// Registering a category twice throws, so the shared one is made once and kept.
		if (packCategory == null) packCategory = KeyMapping.Category.register(Const.id("abilities"));
		return packCategory;
	}
}
