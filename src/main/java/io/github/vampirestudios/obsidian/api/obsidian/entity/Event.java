package io.github.vampirestudios.obsidian.api.obsidian.entity;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Event {
	public List<Action> actions = new ArrayList<>();

	public static class Action {
		public String type;
		public String property;
		public JsonElement value;
		public String event;
		public String timer;
		public Integer duration_ticks;
		public String predicate;
		public PredicateDefinition condition;
		public List<Action> then = new ArrayList<>();
		public List<Action> actions = new ArrayList<>();
		public List<WeightedChoice> choices = new ArrayList<>();
		/**
		 * For {@code "type": "run"}: actions from the shared item and block set, written exactly as they are
		 * there. This is how an entity reaches the world outside its own state.
		 */
		public List<Map<String, Object>> run = new ArrayList<>();
		/** For {@code heal}. */
		public Float amount;
		/** For {@code apply_effect}: the effect id, with {@link #duration_ticks} and {@link #amplifier}. */
		public String effect;
		public Integer amplifier;
	}

	public static class WeightedChoice {
		public int weight = 1;
		public Action action;
		public List<Action> actions = new ArrayList<>();
	}

	public static class PredicateDefinition {
		public String ref;
		public String property;
		public JsonElement equals;
		public List<JsonElement> in = new ArrayList<>();
		public Boolean value;
		/** Inclusive bounds for a numeric property. Either may be left out. */
		public Double min;
		public Double max;
		public List<PredicateDefinition> all = new ArrayList<>();
		public List<PredicateDefinition> any = new ArrayList<>();
		public PredicateDefinition not;
	}
}
