package io.github.vampirestudios.obsidian.api.obsidian.ui;

import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GUI {
	public Identifier id;

	public Identifier texture;
	public String title;
	public Widget[] widgets;
	public Slot[] slots;
	@SerializedName(value = "container_size", alternate = "containerSize")
	public int containerSize;
	@SerializedName(value = "texture_width", alternate = "textureWidth")
	public int textureWidth = 176;
	@SerializedName(value = "texture_height", alternate = "textureHeight")
	public int textureHeight = 166;

	/**
	 * Keeps what the screen's slots hold after it closes, under this screen's {@link #id} unless it names a key of
	 * its own. Left out, the slots last only as long as the screen is open, and whatever is left in them goes back
	 * to the player when it closes.
	 */
	public io.github.vampirestudios.obsidian.api.obsidian.menu.MenuStorage storage;

	/**
	 * How the screen is drawn: the same screen style a processing station or a container block writes, laid over
	 * the {@code preset} it names. Also accepted spelled {@code gui}, as those write it.
	 *
	 * <p>Without one the screen draws {@link #texture} as it always has, and a style that sets no panel texture
	 * leaves {@code texture} drawing the panel, so a look can be added to an existing screen a field at a time.
	 * Slot positions come from this format's own {@link #slots}, so the style's are ignored.
	 */
	@SerializedName(value = "style", alternate = "gui")
	public JsonObject style;

	/** The look this screen asked for, with everything it left out filled in. */
	public ScreenStyle resolvedStyle() {
		ScreenStyle resolved = ScreenStyle.resolve(new ScreenStyle(), style);
		// This format places its own slots; keeping the style's would be a second, disagreeing set.
		resolved.slots = null;
		// A screen smaller than the usual panel is checked against the panel, since the fields that are checked
		// by size — a station's recipe grid among them — are not drawn on this kind of screen at all.
		resolved.validate(0, Math.max(textureWidth, ScreenStyle.WIDTH), Math.max(textureHeight, ScreenStyle.HEIGHT));
		return resolved;
	}

	/**
	 * What each widget does, keyed by its {@code id} — the same action lists an item or block writes under
	 * {@code events}. A button named {@code confirm} runs {@code events.confirm} when it is clicked.
	 *
	 * <p>The server runs them: a click carries only which widget was pressed, and the actions come from the
	 * screen the server itself opened.
	 */
	public Map<String, List<Map<String, Object>>> events = new HashMap<>();

	/** The actions a widget's id names, or none. */
	public List<Map<String, Object>> getEventActions(String widget) {
		return events == null || widget == null ? List.of() : events.getOrDefault(widget, List.of());
	}

	public static class Widget {
		/** What this widget is called, which is how a click names it and how {@link #events} finds its actions. */
		public String id;
		public String type;
		public Position position;
		public String text;
		public String placeholder;
		@SerializedName(value = "custom_pos_string", alternate = "customPosString")
		public boolean customPosString;
		@SerializedName(value = "button_type", alternate = "buttonType")
		public String buttonType;
		@SerializedName(value = "has_text", alternate = "hasText")
		public boolean hasText;
		@SerializedName(value = "widget_sprites", alternate = "widgetSprites")
		public WidgetSprites widgetSprites = new WidgetSprites(
				Identifier.withDefaultNamespace("widget/button"), Identifier.withDefaultNamespace("widget/button_disabled"), Identifier.withDefaultNamespace("widget/button_highlighted")
		);
		public EditBoxOptions editBox;
		public ProgressBar progressBar;
		public boolean defaultState;
		public String onText;
		public String offText;
		public int activeColor = 16777215;
		public int defaultTextColor = 10526880;
		public int disabledTextColor;

		public static class EditBoxOptions {
			public boolean multiLine;
			public boolean fitting;
			public int maxLength;
			public int defaultTextColor;
			public int disabledTextColor;
			public boolean bordered;
			public boolean editable;
		}

		public static class ProgressBar {
			public Identifier texture;
			public Orientation orientation;

			public enum Orientation {
				HORIZONTAL,
				VERTICAL
			}
		}
	}

	public static class Slot {
		public String type;
		public int x;
		public int y;
		public String filter; // Only for filtered slots
	}

	public static class Position {
		public int x;
		public int y;
		public int width;
		public int height;
	}
}
