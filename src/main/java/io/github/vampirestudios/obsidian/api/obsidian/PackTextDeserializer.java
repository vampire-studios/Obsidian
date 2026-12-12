package io.github.vampirestudios.obsidian.api.obsidian;

import com.google.gson.*;

import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;

/**
 * Flexible deserializer for {@link PackText} that supports three JSON forms:
 *
 * <h3>1. Inline string (English only, no color)</h3>
 * <pre>{@code "name": "Arm Cannon" }</pre>
 * Sets {@code text} directly.
 *
 * <h3>2. Shorthand translations string (English only, with other fields)</h3>
 * <pre>{@code
 * "name": {
 *     "translations": "Arm Cannon",
 *     "type": "literal"
 * }
 * }</pre>
 * Expands {@code translations} to {@code {"en_us": "Arm Cannon"}}.
 *
 * <h3>3. Full object (multiple languages)</h3>
 * <pre>{@code
 * "name": {
 *     "translations": { "en_us": "Arm Cannon", "de_de": "Armkanone" }
 * }
 * }</pre>
 *
 * <p>There is no {@code color} field. Colour and formatting are inline tags in the text itself —
 * {@code "<gold>Arm Cannon"} — parsed by {@code TagParser.QUICK_TEXT} in {@link PackText#getName()}.
 */
public class PackTextDeserializer implements JsonDeserializer<PackText> {

	@Override
	public PackText deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
			throws JsonParseException {
		return read(json);
	}

	/** Shared by Gson-backed items/blocks and codec-backed creative tabs. */
	public static PackText read(JsonElement json) {

		// Form 1: plain string → treat as en_us translation (same as shorthand Form 2)
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
			PackText info = new PackText();
			info.text = json.getAsString();
			Map<String, String> map = new HashMap<>();
			map.put("en_us", info.text);
			info.translations = map;
			return info;
		}

		if (!json.isJsonObject()) return new PackText();

		JsonObject obj = json.getAsJsonObject();
		PackText info = new PackText();

		if (obj.has("text") && obj.get("text").isJsonPrimitive()) {
			info.text = obj.get("text").getAsString();
		}

		if (obj.has("type") && obj.get("type").isJsonPrimitive()) {
			info.textType = obj.get("type").getAsString();
		} else if (obj.has("text_type") && obj.get("text_type").isJsonPrimitive()) {
			// Earlier creative-tab codecs wrote this name; the public format uses "type".
			info.textType = obj.get("text_type").getAsString();
		}

		// translations: accept either a string shorthand (en_us) or a full map
		if (obj.has("translations")) {
			JsonElement translationsEl = obj.get("translations");

			if (translationsEl.isJsonPrimitive() && translationsEl.getAsJsonPrimitive().isString()) {
				// Form 2: shorthand — wrap the string as en_us
				Map<String, String> map = new HashMap<>();
				map.put("en_us", translationsEl.getAsString());
				info.translations = map;
			} else if (translationsEl.isJsonObject()) {
				// Form 3: full translations map
				Map<String, String> map = new HashMap<>();
				for (Map.Entry<String, JsonElement> entry : translationsEl.getAsJsonObject().entrySet()) {
					if (entry.getValue().isJsonPrimitive()) {
						map.put(entry.getKey(), entry.getValue().getAsString());
					}
				}
				info.translations = map;
			}
		}

		return info;
	}

	/** Writes the full public object form without losing translation-only names. */
	public static JsonObject write(PackText info) {
		JsonObject json = new JsonObject();
		if (info.text != null) json.addProperty("text", info.text);
		if (info.textType != null) json.addProperty("type", info.textType);
		if (info.translations != null) {
			JsonObject translations = new JsonObject();
			info.translations.forEach(translations::addProperty);
			json.add("translations", translations);
		}
		return json;
	}
}
