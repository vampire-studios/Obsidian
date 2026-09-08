package io.github.vampirestudios.obsidian.serverpack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.Set;

/** Validated, side-effect-free input for the first session-content registration slice. */
public record SessionDefinition(Kind kind, Identifier id, String name, int stackSize,
		float hardness, float resistance, int luminance, boolean collidable, boolean hasItem,
		Identifier model, Identifier itemModel) {
	public enum Kind { ITEM, BLOCK }

	public static SessionDefinition parse(Kind kind, Identifier id, JsonObject json) {
		fields(json, "definition", kind == Kind.BLOCK
				? Set.of("block_type", "information", "rendering") : Set.of("information", "rendering"));
		if (kind == Kind.BLOCK && !string(json, "block_type", "block").equals("block")) {
			throw new IllegalArgumentException(id + ": session packs currently support only block_type=block");
		}
		JsonObject info = object(json, "information");
		fields(info, "information", kind == Kind.BLOCK
				? Set.of("name", "block_properties", "item_properties", "has_item") : Set.of("name", "item_properties"));
		JsonObject item = object(info, "item_properties");
		fields(item, "information.item_properties", Set.of("max_stack_size"));
		int stack = integer(item, "max_stack_size", 64, 1, 99);
		JsonObject block = object(info, "block_properties");
		fields(block, "information.block_properties", Set.of("hardness", "resistance", "luminance", "collidable"));
		float hardness = number(block, "hardness", 3, -1, Float.MAX_VALUE);
		float resistance = number(block, "resistance", 3, 0, Float.MAX_VALUE);
		int luminance = integer(block, "luminance", 0, 0, 15);
		JsonObject rendering = object(json, "rendering");
		fields(rendering, "rendering", kind == Kind.BLOCK ? Set.of("model", "item_model") : Set.of("item_model"));
		Identifier model = Identifier.parse(string(rendering, kind == Kind.BLOCK ? "model" : "item_model",
				id.getNamespace() + ":" + (kind == Kind.BLOCK ? "block/" : "item/") + id.getPath()));
		Identifier itemModel = Identifier.parse(string(rendering, "item_model", model.toString()));
		for (Identifier reference : new Identifier[]{model, itemModel}) {
			if (!reference.getNamespace().equals("minecraft") && !reference.getNamespace().equals(id.getNamespace())) {
				throw new IllegalArgumentException("Session model must use minecraft or the pack namespace: " + reference);
			}
		}
		return new SessionDefinition(kind, id, string(info, "name", id.toString()), stack,
				hardness, resistance, luminance, bool(block, "collidable", true), bool(info, "has_item", true), model, itemModel);
	}

	private static void fields(JsonObject object, String path, Set<String> allowed) {
		for (String field : object.keySet()) {
			if (!allowed.contains(field)) throw new IllegalArgumentException("Unsupported session field " + path + "." + field);
		}
	}

	private static JsonObject object(JsonObject parent, String key) {
		if (!parent.has(key)) return new JsonObject();
		if (!parent.get(key).isJsonObject()) throw new IllegalArgumentException(key + " must be an inline object");
		return parent.getAsJsonObject(key);
	}

	private static String string(JsonObject parent, String key, String fallback) {
		if (!parent.has(key)) return fallback;
		JsonElement value = parent.get(key);
		if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
			throw new IllegalArgumentException(key + " must be a string");
		}
		return value.getAsString();
	}

	private static boolean bool(JsonObject parent, String key, boolean fallback) {
		if (!parent.has(key)) return fallback;
		JsonElement value = parent.get(key);
		if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
			throw new IllegalArgumentException(key + " must be a boolean");
		}
		return value.getAsBoolean();
	}

	private static float number(JsonObject parent, String key, float fallback, float min, float max) {
		if (!parent.has(key)) return fallback;
		JsonElement value = parent.get(key);
		if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
			throw new IllegalArgumentException(key + " must be a number");
		}
		float number = value.getAsFloat();
		if (!Float.isFinite(number) || number < min || number > max) {
			throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
		}
		return number;
	}

	private static int integer(JsonObject parent, String key, int fallback, int min, int max) {
		if (!parent.has(key)) return fallback;
		// Decimal conversion is exact: 1.00000001 must not become an accepted integer after float rounding.
		JsonElement value = parent.get(key);
		if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
			throw new IllegalArgumentException(key + " must be an integer");
		}
		try {
			int number = value.getAsBigDecimal().intValueExact();
			if (number < min || number > max) throw new ArithmeticException();
			return number;
		} catch (ArithmeticException e) {
			throw new IllegalArgumentException(key + " must be an integer between " + min + " and " + max, e);
		}
	}
}
