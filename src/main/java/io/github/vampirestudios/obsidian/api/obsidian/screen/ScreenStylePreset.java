package io.github.vampirestudios.obsidian.api.obsidian.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A look a screen can name with {@code gui.preset}: any of the {@link ScreenStyle} fields — colours, textures,
 * whether edges are shaded — with a {@code parent} for the rest. Shared by every screen Obsidian draws, so one
 * preset styles a station, a container block and a crate alike.
 *
 * <p>Lives in {@code content/<namespace>/screen/style/<name>.json}. Obsidian ships its own, {@code vanilla} —
 * the Java inventory — being the default. Kept as the JSON it was written as and laid over the defaults field by
 * field, so a preset only says how it differs.
 */
public record ScreenStylePreset(Identifier parent, JsonObject fields) {

	/** Namespace the built-in presets live in, and the one a bare name is read in. */
	public static final String NAMESPACE = "obsidian";
	/** How far a preset's parents may go before we assume they lead back to each other. */
	private static final int MAX_DEPTH = 8;

	/** Reads a preset file: its {@code parent}, and everything else as {@code gui} fields. */
	public static ScreenStylePreset of(JsonObject json) {
		JsonObject fields = json.deepCopy();
		JsonElement parent = fields.remove("parent");
		legacyFrame(fields);
		return new ScreenStylePreset(parent == null || parent.isJsonNull() ? null : id(parent.getAsString()), fields);
	}

	/** {@code "bevel"} from before frames were named: {@code true} is the clipped frame, and {@code false} the flat one. */
	public static void legacyFrame(JsonObject fields) {
		JsonElement bevel = fields.remove("bevel");
		if (bevel != null && bevel.isJsonPrimitive() && !fields.has("frame")) {
			fields.addProperty("frame", bevel.getAsBoolean() ? "CLIPPED" : "FLAT");
		}
	}

	/** The id a name stands for: a bare name is one of Obsidian's own, lower-cased. */
	public static Identifier id(String written) {
		return written.indexOf(':') >= 0 ? Identifier.parse(written)
				: Identifier.fromNamespaceAndPath(NAMESPACE, written.toLowerCase(Locale.ROOT));
	}

	/** A preset and its parents, the furthest parent first — the order they are laid on in. */
	public static List<ScreenStylePreset> chain(Identifier id) {
		List<ScreenStylePreset> chain = new ArrayList<>();
		for (int depth = 0; id != null; depth++) {
			if (depth >= MAX_DEPTH) {
				throw new IllegalArgumentException("Screen presets lead back to each other at \"" + id + "\"");
			}
			ScreenStylePreset preset = ContentRegistries.SCREEN_STYLE.getValue(id);
			if (preset == null) {
				throw new IllegalArgumentException("No screen preset called \"" + id + "\". Obsidian's own are listed "
						+ "under Screen presets in the screen style docs; a pack's own live in screen/style.");
			}
			chain.addFirst(preset);
			id = preset.parent();
		}
		return chain;
	}

	/**
	 * The looks Obsidian ships. {@code vanilla}, the default, is the Java inventory; {@code ore_ui} is what {@code Gui}'s
	 * own defaults already draw, written out to build on; {@code flat} is the colours the {@code CUSTOM} style drew.
	 */
	public static void registerBuiltIns() {
		register("vanilla", preset(
				"frame", "JAVA_CLASSIC",
				"large_result", true,
				"textures", stonecutterSprites(),
				"colors", colors(
						"#000000",
						"#555555",
						"#C6C6C6",

						"#373737",
						"#FFFFFF",
						"#8B8B8B",

						"#404040",
						"#404040",

						"#C6C6C6",
						"#FFFFFF",
						"#8B8B8B",

						"#8B8B8B",
						"#FFFFFF",

						"#8B8B8B",
						"#E6AA52"
				)
		));

		register("ore_ui", preset(
				"frame", "CLIPPED",
				"large_result", true,
				"colors", colors(
						"#1E1E1E",
						"#3C3C3C",
						"#313131",

						"#181818",
						"#505050",
						"#282828",

						"#F4F4F4",
						"#BDBDBD",

						"#3C3C3C",
						"#505050",
						"#6E6E6E",

						"#282828",
						"#E0E0E0",

						"#282828",
						"#E6AA52"
				)
		));

		register("flat", preset(
				"frame", "FLAT",
				"large_result", false,
				"colors", colors(
						"#CBC9C2",
						"#CBC9C2",
						"#333D42",

						"#121A1F",
						"#121A1F",
						"#677379",

						"#FFFFFF",
						"#FFFFFF",

						"#677379",
						"#B3B9BC",
						"#FFFFFF",

						"#182226",
						"#72CDB2",

						"#182226",
						"#E6AA52"
				)
		));

		register("modern", preset(
				"parent", "ore_ui",
				"colors", colors(
						"#202225",
						"#484B50",
						"#34363A",

						"#1F2023",
						"#4B4E54",
						"#292B2F",

						"#F1F1F1",
						"#B8B8B8",

						"#3B3E43",
						"#51555B",
						"#6EA8FE",

						"#292B2F",
						"#6EA8FE",

						"#292B2F",
						"#E6AA52"
				)
		));

		register("dark", preset(
				"parent", "modern",
				"colors", colors(
						"#0D0E10",
						"#303237",
						"#1B1C1F",

						"#090A0B",
						"#383A40",
						"#151619",

						"#F2F2F2",
						"#AAAAAA",

						"#24262A",
						"#34373C",
						"#7A9FFF",

						"#151619",
						"#7A9FFF",

						"#151619",
						"#E6AA52"
				)
		));

		register("light", preset(
				"frame", "CLIPPED",
				"large_result", true,
				"colors", colors(
						"#8C8C8C",
						"#D8D8D8",
						"#F1F1F1",

						"#9C9C9C",
						"#D0D0D0",
						"#E1E1E1",

						"#292929",
						"#656565",

						"#D4D4D4",
						"#E4E4E4",
						"#2878D0",

						"#D7D7D7",
						"#2878D0",

						"#D7D7D7",
						"#D58A28"
				)
		));

		register("minimal", preset(
				"parent", "dark",
				"frame", "MINIMAL",
				"large_result", false
		));

		register("high_contrast", preset(
				"frame", "FLAT",
				"large_result", true,
				"colors", colors(
						"#FFFFFF",
						"#FFFFFF",
						"#000000",

						"#FFFFFF",
						"#FFFFFF",
						"#000000",

						"#FFFFFF",
						"#CCCCCC",

						"#000000",
						"#333333",
						"#FFFFFF",

						"#222222",
						"#FFFFFF",

						"#222222",
						"#FFD75A"
				)
		));
	}

	/**
	 * The stonecutter's own recipe buttons and scrollbar thumb, which the choice grid already has the size of. Its
	 * furnace arrow and flame are not used: those sprites have the panel's grey painted in behind them, which would
	 * show as grey boxes on any station that recolours its panel.
	 */
	private static JsonObject stonecutterSprites() {
		JsonObject textures = new JsonObject();
		textures.addProperty("button", "minecraft:container/stonecutter/recipe");
		textures.addProperty("button_hovered", "minecraft:container/stonecutter/recipe_highlighted");
		textures.addProperty("button_selected", "minecraft:container/stonecutter/recipe_selected");
		textures.addProperty("scroller", "minecraft:container/stonecutter/scroller");
		textures.addProperty("scroller_disabled", "minecraft:container/stonecutter/scroller_disabled");
		return textures;
	}

	private static JsonObject preset(Object... values) {
		JsonObject json = new JsonObject();

		for (int i = 0; i < values.length; i += 2) {
			String name = (String) values[i];
			Object value = values[i + 1];

			switch (value) {
				case JsonObject object -> json.add(name, object);
				case Boolean bool -> json.addProperty(name, bool);
				case Number number -> json.addProperty(name, number);
				default -> json.addProperty(name, value.toString());
			}
		}

		return json;
	}

	private static JsonObject colors(
			String border,
			String panelEdge,
			String panel,
			String slotBorder,
			String slotEdge,
			String slot,
			String text,
			String textSecondary,
			String button,
			String buttonHovered,
			String buttonSelected,
			String progressTrack,
			String progressFill,
			String fuelTrack,
			String fuel
	) {
		JsonObject colors = new JsonObject();

		colors.addProperty("border", border);
		colors.addProperty("panel_edge", panelEdge);
		colors.addProperty("panel", panel);

		colors.addProperty("slot_border", slotBorder);
		colors.addProperty("slot_edge", slotEdge);
		colors.addProperty("slot", slot);

		colors.addProperty("text", text);
		colors.addProperty("text_secondary", textSecondary);

		colors.addProperty("button", button);
		colors.addProperty("button_hovered", buttonHovered);
		colors.addProperty("button_selected", buttonSelected);

		colors.addProperty("progress_track", progressTrack);
		colors.addProperty("progress_fill", progressFill);

		colors.addProperty("fuel_track", fuelTrack);
		colors.addProperty("fuel", fuel);

		return colors;
	}

	private static void register(String name, JsonObject fields) {
		JsonElement parentElement = fields.remove("parent");

		Identifier parent = parentElement == null
				? null
				: id(parentElement.getAsString());

		Registry.register(
				ContentRegistries.SCREEN_STYLE,
				Identifier.fromNamespaceAndPath(NAMESPACE, name),
				new ScreenStylePreset(parent, fields)
		);
	}
}
