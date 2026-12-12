package io.github.vampirestudios.obsidian.api.obsidian.block;

import com.google.gson.*;
import io.github.vampirestudios.obsidian.api.obsidian.ItemStackSpec;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Type;

/**
 * What a recipe makes, written exactly as a vanilla recipe's result is: {@code "minecraft:gravel"}, or
 * {@code {"id": "minecraft:gravel", "count": 2, "components": {...}}} — plus an optional {@code chance},
 * for a byproduct that only comes some of the time.
 *
 * <p>The stack itself is an {@link ItemStackSpec}, read when it is used rather than when the pack loads.
 */
public final class ProcessingResult {

	private final ItemStackSpec stack;
	/** How likely each craft is to make this, above 0 and at most 1. NaN when the pack wrote something else. */
	private final float chance;

	private ProcessingResult(ItemStackSpec stack, float chance) {
		this.stack = stack;
		this.chance = chance;
	}

	/** Keeps {@code chance} apart from the stack, since it is ours rather than part of vanilla's item stack. */
	public static ProcessingResult of(JsonElement written) {
		if (written == null || !written.isJsonObject()) return new ProcessingResult(ItemStackSpec.of(written), 1);
		JsonObject copy = written.getAsJsonObject().deepCopy();
		JsonElement chance = copy.remove("chance");
		float value = chance == null ? 1
				: chance.isJsonPrimitive() && chance.getAsJsonPrimitive().isNumber() ? chance.getAsFloat() : Float.NaN;
		return new ProcessingResult(ItemStackSpec.of(copy), value);
	}

	/** The result as vanilla's item codec reads it, for writing it into a recipe book entry unchanged. */
	public JsonElement json() {
		return stack.json();
	}

	/** How likely a craft is to make this: 1 for every time. */
	public float chance() {
		return chance;
	}

	/** The item this makes, or null when none is named. */
	public Identifier itemId() {
		return stack.itemId();
	}

	/**
	 * A fresh stack of the result, read against the running world's registries.
	 *
	 * @return an empty stack when there is no world yet, or the result cannot be read
	 */
	public ItemStack stack(HolderLookup.Provider registries) {
		return stack.stack(registries);
	}

	/** Only what can be checked before a world exists: that an item is named, a sensible count and chance. */
	public void validate(String recipe) {
		stack.validate("Recipe " + recipe + "'s result");
		if (!(chance > 0 && chance <= 1)) {
			throw new IllegalArgumentException("Recipe " + recipe + "'s result chance must be a number above 0 and at most 1");
		}
	}

	public static final class Adapter implements JsonDeserializer<ProcessingResult>, JsonSerializer<ProcessingResult> {
		@Override
		public ProcessingResult deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
			return of(json);
		}

		@Override
		public JsonElement serialize(ProcessingResult result, Type type, JsonSerializationContext context) {
			if (result == null || result.stack.json() == null) return JsonNull.INSTANCE;
			JsonElement json = result.stack.json().deepCopy();
			if (result.chance != 1 && json.isJsonObject()) json.getAsJsonObject().addProperty("chance", result.chance);
			return json;
		}
	}
}
