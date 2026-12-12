package io.github.vampirestudios.obsidian.api.obsidian.block;

import com.google.gson.JsonPrimitive;
import com.google.gson.annotations.SerializedName;
import com.mojang.serialization.JsonOps;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

/**
 * What kind of station a block is: how many inputs, how fast, whether it burns fuel, and whether the
 * player picks what it makes. A station names one with {@code type} and can override any of it.
 *
 * <p>Every field is optional. One left out is taken from the {@code parent}, and one no preset in the
 * chain sets falls back to a plain one-input machine. So a pack's own {@code examplepack:alloy_furnace}
 * can be {@code "parent": "furnace"} with {@code "input_slots": 3}, and six blocks can point at it.
 *
 * <p>Lives in {@code content/<namespace>/processing/preset/<name>.json}. Obsidian ships the four shapes
 * and the older names under its own namespace, and a bare name like {@code "furnace"} means those.
 */
public class ProcessingPreset {

	/** Namespace the built-in presets live in, and the one a bare {@code type} name is read in. */
	public static final String NAMESPACE = "obsidian";

	public Identifier parent;
	@SerializedName("input_slots")
	public Integer inputSlots;
	@SerializedName("output_slots")
	public Integer outputSlots;
	/** How fast stations of this kind work: a number or a vanilla number provider, sampled per craft. */
	public ProcessingNumbers.FloatValue speed;
	@SerializedName("requires_fuel")
	public Boolean requiresFuel;
	@SerializedName("recipe_selection")
	public Boolean recipeSelection;
	@SerializedName("selection_mode")
	public ProcessingSettings.SelectionMode selectionMode;

	private static ProcessingPreset of(int inputs, boolean fuel, float speed, boolean picks,
	                                   ProcessingSettings.SelectionMode mode) {
		ProcessingPreset preset = new ProcessingPreset();
		preset.inputSlots = inputs;
		preset.requiresFuel = fuel;
		preset.speed = number(speed);
		preset.recipeSelection = picks;
		preset.selectionMode = mode;
		return preset;
	}

	/**
	 * The presets Obsidian ships. The four shapes are the two questions a station answers — does it burn
	 * fuel, and does the player choose — and the older, more specific names are those same shapes with
	 * their numbers filled in, kept so that packs written against them keep loading.
	 */
	public static void registerBuiltIns() {
		var station = ProcessingSettings.SelectionMode.STATION;
		var onDemand = ProcessingSettings.SelectionMode.ON_DEMAND;
		register("processor", of(1, false, 1, false, station));
		register("furnace", of(1, true, 1, false, station));
		register("stonecutter", of(1, false, 1, true, station));
		register("bench", of(1, false, 1, true, onDemand));
		register("custom", of(2, false, 1, false, station));

		register("grinder", of(1, false, 1, false, station));
		register("press", of(1, false, 1, false, station));
		register("campfire", of(1, false, 1, false, station));
		register("mixer", of(2, false, 1, false, station));
		register("blast_furnace", of(1, true, 2, false, station));
		register("smoker", of(1, true, 2, false, station));
	}

	/**
	 * A constant, made the way a pack would write one — through the codec — rather than by reaching for a
	 * provider's constructor, so the built-ins are exactly what {@code "speed": 2} in a file would be.
	 */
	private static ProcessingNumbers.FloatValue number(float value) {
		return ProcessingNumbers.FloatValue.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(value)).getOrThrow();
	}

	private static void register(String name, ProcessingPreset preset) {
		Registry.register(ContentRegistries.PROCESSING_PRESET, Identifier.fromNamespaceAndPath(NAMESPACE, name), preset);
	}
}
