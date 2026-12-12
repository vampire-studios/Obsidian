package io.github.vampirestudios.obsidian.api.obsidian.world;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Actions that belong to no item, block or mob: things that happen because a player joined, died, killed
 * something or simply because time passed.
 *
 * <p>A pack may ship any number of these. They do not replace one another — every trigger file that
 * lists an event has its actions run when that event fires.
 */
public class Trigger {

	public transient Identifier id;

	/** Event name to action list, written exactly as on an item or a block. */
	public Map<String, List<Map<String, Object>>> events = new HashMap<>();

	/** Action lists run for every online player on a fixed beat. */
	public List<Repeat> repeat = new ArrayList<>();

	public List<Map<String, Object>> getEventActions(String event) {
		return events == null ? List.of() : events.getOrDefault(event, List.of());
	}

	public static class Repeat {
		/** Ticks between runs. Twenty is once a second. */
		public int every = 20;
		public List<Map<String, Object>> actions = new ArrayList<>();
	}
}
