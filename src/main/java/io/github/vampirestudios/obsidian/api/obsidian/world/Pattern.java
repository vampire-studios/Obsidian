package io.github.vampirestudios.obsidian.api.obsidian.world;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A shape of blocks that does something once it is built.
 *
 * <p>Deliberately not called a ritual: the same matching drives a summoning altar, a machine's
 * multiblock, a lock built out of the right blocks, or a shape that simply has to be completed before a
 * door opens. What the pattern *does* is an ordinary {@linkplain #events event list}, so the format only
 * describes the shape, what it costs, and what happens to it afterwards.
 */
public class Pattern {

	public transient Identifier id;
	public io.github.vampirestudios.obsidian.api.obsidian.NameInformation name;
	/** Emit a short marker at problem cells when giving feedback. */
	@SerializedName("feedback_particles")
	public boolean feedbackParticles = false;

	/**
	 * The shape, bottom layer first.
	 *
	 * <p>Each layer is a list of rows running north to south, and each character in a row is one block
	 * running west to east. A space is "anything", which is how a pattern leaves room for the player to
	 * stand or for the shape to be non-rectangular.
	 */
	public List<List<String>> pattern = new ArrayList<>();

	/**
	 * What each character means: a block id, or a {@code #}-prefixed block tag. The characters
	 * {@code ' '} (anything) and {@code '_'} (must be air) are built in and need no key.
	 */
	public Map<String, String> keys = new HashMap<>();

	/**
	 * The character the player must click to activate the shape. Without one, clicking any block the
	 * pattern names will do.
	 */
	public String anchor;

	/** The item that activates the shape. Without one, any empty-handed click on it will. */
	public Identifier activator;

	/** Whether the activating item is consumed. */
	@SerializedName("consume_activator")
	public boolean consumeActivator = false;

	/** Whether the shape's blocks are removed when it activates. */
	@SerializedName("consume_pattern")
	public boolean consumePattern = false;

	/** What the shape's blocks become instead of being removed. Ignored unless {@code consume_pattern}. */
	@SerializedName("replace_with")
	public Identifier replaceWith;

	/** Whether the shape matches turned to any of the four horizontal facings. */
	public boolean rotate = true;

	/** What activating costs, beyond the activator itself. */
	public Cost cost;

	/** Each matching cell with this key supplies one display slot. Checked before any cost is paid. */
	public List<Offering> offerings = new ArrayList<>();

	public static class Offering extends io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings.Input {
		public String key;
		public int slot = 0;
		public boolean consume = true;
	}

	public void validate() {
		if (isEmpty() || keys == null) throw new IllegalArgumentException("Pattern needs a non-empty shape and keys object");
		var used = new java.util.HashSet<String>();
		for (var layer : pattern) {
			if (layer == null) continue;
			for (String row : layer) {
				if (row == null) continue;
				for (char key : row.toCharArray()) {
					if (key == ' ' || key == '_') continue;
					String symbol = String.valueOf(key);
					String declared = keys.get(symbol);
					if (declared == null || Identifier.tryParse(declared.startsWith("#") ? declared.substring(1) : declared) == null)
						throw new IllegalArgumentException("Pattern key '" + symbol + "' needs a valid block id or #tag");
					used.add(symbol);
				}
			}
		}
		if (used.isEmpty()) throw new IllegalArgumentException("Pattern needs a non-empty block cell to click");
		if (anchor != null && (anchor.length() != 1 || !used.contains(anchor)))
			throw new IllegalArgumentException("Pattern anchor must name one non-empty cell used in its shape");
		if (cost != null) {
			if (cost.items == null || cost.experienceLevels < 0)
				throw new IllegalArgumentException("Pattern cost needs an items list and non-negative experience_levels");
			Map<Identifier, Integer> totals = new HashMap<>();
			for (Cost.Entry entry : cost.items) {
				if (entry == null || entry.item == null || entry.count < 1)
					throw new IllegalArgumentException("Pattern cost items need an item id and positive count");
				totals.merge(entry.item, entry.count, Math::addExact);
			}
			if (activator != null && consumeActivator) totals.merge(activator, 1, Math::addExact);
		}
		validateOfferings();
	}

	public void validateOfferings() {
		if (offerings == null) {
			throw new IllegalArgumentException("offerings must be a list");
		}
		if (offerings.isEmpty()) {
			return;
		}
		if (anchor == null || anchor.length() != 1 || anchor.equals(" ") || anchor.equals("_")
				|| keys == null || !keys.containsKey(anchor)) {
			throw new IllegalArgumentException("Patterns with offerings need a named single-character anchor");
		}
		var used = new java.util.HashSet<String>();
		for (Offering offering : offerings) {
			if (offering == null
					|| offering.key == null
					|| offering.key.length() != 1
					|| keys == null
					|| !keys.containsKey(offering.key)
					|| offering.key.equals(" ")
					|| offering.key.equals("_")
					|| offering.slot < 0
					|| offering.slot >= 8
					|| (offering.item == null) == (offering.tag == null)
					|| offering.count != 1
					|| !used.add(offering.key + ":" + offering.slot)) {
				throw new IllegalArgumentException("Offerings need a unique key/slot, item OR tag, slot 0–7 and count 1");
			}
			boolean present = pattern != null && pattern.stream().filter(java.util.Objects::nonNull).flatMap(List::stream)
					.filter(java.util.Objects::nonNull).anyMatch(row -> row.contains(offering.key));
			if (!present) {
				throw new IllegalArgumentException("Offering key is absent from the pattern: " + offering.key);
			}
		}
	}

	/**
	 * Action lists keyed by event name, in the shared event format. {@code on_activate} runs when the
	 * shape is completed and paid for; {@code on_fail} runs when it matched but could not be paid for.
	 */
	public Map<String, List<Map<String, Object>>> events = new HashMap<>();

	public List<Map<String, Object>> getEventActions(String event) {
		return events == null ? List.of() : events.getOrDefault(event, List.of());
	}

	/** Whether the shape declares anything at all to match. */
	public boolean isEmpty() {
		return pattern == null || pattern.isEmpty();
	}

	public static class Cost {
		/** Items taken from the activating player's inventory. All of them, or the activation fails. */
		public List<Entry> items = new ArrayList<>();

		/** Experience levels taken from the activating player. */
		@SerializedName("experience_levels")
		public int experienceLevels = 0;

		/** Whether the player must be able to pay in creative too. */
		@SerializedName("charge_creative")
		public boolean chargeCreative = false;

		public static class Entry {
			@SerializedName(value = "item", alternate = {"id"})
			public Identifier item;
			public int count = 1;

			public int count() {
				return Math.max(1, count);
			}
		}
	}
}
