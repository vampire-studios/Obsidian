package io.github.vampirestudios.obsidian.api.obsidian;

import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A key a pack adds to the controls screen, and what pressing it does.
 *
 * <p>The key itself lives on the client, where the player may rebind it; everything it does happens on
 * the server. A press sends nothing but the binding's id, so a client can ask for an ability the pack
 * defined and for nothing else, and the server is the one that decides whether the cooldown has passed
 * and the conditions hold.
 *
 * <p>This class is read on both sides and so names no client class.
 */
public class KeyBinding {

	public transient Identifier id;

	/** What the controls screen calls it. Falls back to the id when left out. */
	public PackText name;

	/**
	 * The default key: a letter or a name such as {@code r}, {@code left_shift}, {@code f6} or
	 * {@code keypad_1}, or one of vanilla's own names — {@code key.mouse.4}. Left out, the binding starts
	 * unbound and the player picks.
	 */
	public String key;

	/**
	 * Which heading it sits under: {@code movement}, {@code gameplay}, {@code inventory}, {@code misc},
	 * {@code multiplayer}, {@code creative} or {@code spectator}. Left out, it goes under Obsidian's own.
	 */
	public String category;

	/** Ticks that must pass between presses. Enforced by the server, so it cannot be skipped. */
	public int cooldown = 0;

	/** {@code press} and {@code release}, each an action list as on an item or a block. */
	public Map<String, List<Map<String, Object>>> events = new HashMap<>();

	public List<Map<String, Object>> getEventActions(String event) {
		return events == null ? List.of() : events.getOrDefault(event, List.of());
	}

	public String translationKey() {
		return id.toLanguageKey("key");
	}
}
