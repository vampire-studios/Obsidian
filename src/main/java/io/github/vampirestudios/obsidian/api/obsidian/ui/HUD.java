package io.github.vampirestudios.obsidian.api.obsidian.ui;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * A group of things a pack draws over the game: bars, text and icons, each reading a live value.
 *
 * <p>What makes it more than decoration is where the values come from. An element can show one of the
 * player's own counters, so a pack that keeps "mana" as a counter gets a mana bar by naming it; it can
 * equally show health, an attribute, an effect's time left or an item's cooldown.
 *
 * <p>Read on both sides, so this names no client class. Only the client draws it.
 */
public class HUD {

	public transient Identifier id;

	/**
	 * The corner or edge the group hangs from: {@code top_left}, {@code top}, {@code top_right},
	 * {@code left}, {@code center}, {@code right}, {@code bottom_left}, {@code bottom} or
	 * {@code bottom_right}.
	 */
	public String anchor = "top_left";

	/** Offset from the anchor, in GUI pixels. Negative values move up and left, away from a far edge. */
	public int x;
	public int y;

	/** Hides the whole group unless this holds. */
	@SerializedName("visible_when")
	public Check visibleWhen;

	public List<Element> elements = new ArrayList<>();

	/** A value and the range it has to sit in. With no bound given, anything but zero passes. */
	public static class Check {
		public String value;
		public Double min;
		public Double max;
		public Double equals;
	}

	public static class Element {
		/** {@code bar}, {@code text} or {@code icon}. */
		public String type = "text";

		/** Position inside the group, and for a bar or an icon its size. */
		public int x;
		public int y;
		public int width = 81;
		public int height = 5;

		/**
		 * What the element shows. {@code counter:<name>} and {@code flag:<name>} read the player's state;
		 * the rest are {@code health}, {@code max_health}, {@code absorption}, {@code food},
		 * {@code saturation}, {@code armor}, {@code air}, {@code max_air}, {@code experience_level},
		 * {@code experience_progress}, {@code held_durability}, {@code held_max_durability},
		 * {@code attribute:<id>}, {@code effect:<id>} and {@code cooldown:<item id>} — or a plain number.
		 */
		public String value;

		/** A bar's full value: a number, or another value source such as {@code max_health}. */
		public Object max;

		/** {@code #RRGGBB} or {@code #AARRGGBB}. */
		public String color = "#FFFFFF";
		public String background = "#80000000";
		public String border;

		/** Which way a bar fills: {@code right}, {@code left}, {@code up} or {@code down}. */
		public String direction = "right";

		/** A text element's words. {@code {value}}, {@code {max}} and {@code {percent}} are filled in. */
		public String text;
		public boolean shadow = true;
		/** {@code left}, {@code center} or {@code right}, measured from the element's {@code x}. */
		public String align = "left";

		/** An icon is one of these: a sprite from the GUI atlas, a texture file, or an item. */
		public Identifier sprite;
		public Identifier texture;
		public Identifier item;

		@SerializedName("visible_when")
		public Check visibleWhen;
	}
}
