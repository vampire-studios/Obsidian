package io.github.vampirestudios.obsidian.api.obsidian;

import com.google.gson.annotations.SerializedName;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import eu.pb4.placeholders.api.parsers.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Objects;

/**
 * A piece of text a pack wrote for players to read: an item or block name, a creative tab, an objective, a
 * screen's title, a line of lore. Written as {@code "<gold>Arm Cannon"} — colour and formatting as inline tags —
 * or as the object form with {@code translations} for more than one language.
 *
 * <p>With {@code "type": "translatable"} and an id to hand, {@link #getName(String, Identifier)} falls back to
 * that id's own translation key, so a pack that ships language files need not repeat the key in every
 * definition.
 */
public class PackText {

	/** Uses the same text parser as items and blocks, including shorthand translations and text types. */
	public static final Codec<PackText> CODEC = Codec.PASSTHROUGH.<PackText>comapFlatMap(input -> {
		var json = input.convert(JsonOps.INSTANCE).getValue();
		if (!json.isJsonObject() && !(json.isJsonPrimitive() && json.getAsJsonPrimitive().isString())) {
			return DataResult.error(() -> "A name must be a string or an object");
		}
		try {
			return DataResult.success(PackTextDeserializer.read(json));
		} catch (RuntimeException invalid) {
			return DataResult.error(() -> "Invalid name: " + invalid.getMessage());
		}
	}, name -> new Dynamic<>(JsonOps.INSTANCE, PackTextDeserializer.write(name)));

	public String text;
	/** {@code literal} — the default, tags and all — {@code translatable}, or {@code space} for nothing. */
	@SerializedName("type")
	public String textType = "literal";
	public Map<String, String> translations;

	public PackText(String text, String textType, Map<String, String> translations) {
		this.text = text;
		this.textType = textType;
		this.translations = translations;
	}

	public PackText() {
	}

	/** The text as players see it, its tags parsed. */
	public Component getName() {
		if (text != null && !text.isEmpty()) {
			if ("translatable".equals(textType)) {
				return Component.translatable(text);
			} else if ("space".equals(textType)) {
				return Component.literal("");
			} else {
				return TagParser.QUICK_TEXT.parseNode(text).toComponent();
			}
		} else {
			return Component.literal("");
		}
	}

	/**
	 * The same, but a {@code translatable} text with no key of its own takes the one belonging to {@code id}.
	 *
	 * @param type what kind of thing the id names, such as {@code "block"} or {@code "item"}
	 */
	public Component getName(String type, Identifier id) {
		if (id != null && Objects.equals(this.textType, "translatable")) {
			return Component.translatable(id.toLanguageKey(type));
		} else {
			return getName();
		}
	}

}
