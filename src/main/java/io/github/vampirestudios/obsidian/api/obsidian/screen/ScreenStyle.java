package io.github.vampirestudios.obsidian.api.obsidian.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.PackText;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * How a screen is drawn: its frames, colours, slot styling, textures and where its parts sit. Shared by every
 * screen Obsidian draws itself — processing stations, container blocks, crates and the {@code gui} format — so
 * one look, and one {@link ScreenStylePreset}, serves all of them.
 *
 * <p>A screen writes only what it changes: the fields here are {@code obsidian:ore_ui}'s, a preset is laid over
 * them, and the screen's own fields over that.
 */
public class ScreenStyle {
	/** Unwritten, placed to suit the screen's shape. */
	@SerializedName("book_button")
	public Position bookButton;
	/**
	 * Whether the station has a recipe book at all. Worth turning off on a station that lets the player
	 * pick, whose grid already shows every recipe. An {@code ON_DEMAND} bench never has one either way.
	 */
	@SerializedName("recipe_book")
	public boolean recipeBook = true;
	/** The panel a station's positions are measured in, and the size every other screen defaults to. */
	public static final int WIDTH = 176;
	public static final int HEIGHT = 166;
	/** A hopper's five slots: the one container size that is not a row of nine. */
	public static final int HOPPER_SLOTS = 5;

	/**
	 * Screen title, written the way every other name in a pack is: {@code "<gold>Ashworks Kiln"}, with colour and
	 * formatting as inline tags, or the object form with {@code translations} for more than one language. Falls
	 * back to the block's own name.
	 */
	public PackText title;
	/** {@link #title} parsed, once rather than every frame. */
	private transient Component heading;
	@SerializedName("show_labels")
	public boolean showLabels = false;
	/** Whether the heading and captions have a shadow, which light text on a dark panel reads better with. */
	@SerializedName("text_shadow")
	public boolean textShadow = false;
	/**
	 * How the panel, slots, recesses and buttons are drawn, for the parts that have no texture. See {@link FrameStyle}.
	 * These field defaults are {@code obsidian:ore_ui}'s, which a preset without a parent starts from; the default
	 * preset, {@code obsidian:vanilla}, lays the Java inventory over them.
	 */
	public FrameStyle frame = FrameStyle.CLIPPED;
	/** Per-part overrides; an omitted entry inherits {@link #frame}. */
	public Frames frames = new Frames();
	@SerializedName("slot_styles")
	public SlotStyles slotStyles = new SlotStyles();
	/** Optional absolute caption positions; otherwise captions follow the slot groups. */
	public Labels labels = new Labels();
	/**
	 * Whether the picked recipe gets corner markers drawn over its icon. Worth turning off on a screen whose
	 * picked button is already obvious — a {@code button_selected} sprite says so by itself, and one of those
	 * takes the markers away on its own.
	 */
	@SerializedName("selection_markers")
	public boolean selectionMarkers = true;
	/**
	 * Whether a recipe the station has too little material for is marked with an exclamation mark. Its cost is
	 * in the tooltip either way.
	 */
	@SerializedName("cost_marker")
	public boolean costMarker = true;
	/** Whether a lone output is drawn in the large result slot. */
	@SerializedName("large_result")
	public boolean largeResult = true;
	public Colors colors = new Colors();
	/** Sprites to draw parts of the screen with, in place of their colours. */
	public Textures textures = new Textures();
	/** Unwritten, placed to suit the screen's shape. */
	public Bar progress;
	/** Unwritten, placed beside the fuel slot. */
	@SerializedName("fuel_gauge")
	public Bar fuelGauge;
	/**
	 * Where the machine slots sit, in slot order: the inputs, then the fuel slot when there is one,
	 * then the output. Leave it out for the default arrangement.
	 */
	public List<Position> slots;

	/**
	 * The panel's own size, for a screen that wants more room than its shape usually takes. Unwritten, a station
	 * is {@value #WIDTH}x{@value #HEIGHT} and a container is as tall as its rows need.
	 */
	public Size size;
	/**
	 * Where the player's own three rows and hotbar start. Unwritten, where vanilla puts them: 8 across, and 82
	 * pixels up from the bottom of the panel. Moving the panel's own slots is {@link #slots}.
	 */
	public Position inventory;
	/** How a crate's screen animates its reveal, and how any screen opens. */
	public Animation animation = new Animation();
	/** Fixed text and sprites drawn on the panel: a banner, a caption, a label beside a row of slots. */
	public List<Decoration> decorations;

	/** Where the pickable recipes are drawn, on a station with {@code recipe_selection}. */
	public Selection selection = new Selection(52, 14, 4, 3);

	/**
	 * The title as the screen draws it, its tags parsed by the same parser every other name in a pack goes
	 * through.
	 *
	 * @return the heading, or null to use the block's own name
	 */
	public Component heading() {
		if (title == null || title.text == null || title.text.isEmpty()) return null;
		if (heading == null) heading = title.getName();
		return heading;
	}

	/** The panel's width, this style's own when it names one. */
	public int width(int fallback) {
		return size == null || size.width <= 0 ? fallback : size.width;
	}

	/** The panel's height, this style's own when it names one. */
	public int height(int fallback) {
		return size == null || size.height <= 0 ? fallback : size.height;
	}

	/** Where the player's own slots start on a panel of this height. */
	public Position inventoryStart(int height) {
		return inventory != null ? inventory : new Position(8, height - 82);
	}

	/** Checks a style drawn on the usual {@value #WIDTH}x{@value #HEIGHT} panel. */
	public void validate(int slotCount) {
		validate(slotCount, WIDTH, HEIGHT);
	}

	/**
	 * @param defaultWidth  the panel this kind of screen draws on when the style names no {@code size}
	 * @param defaultHeight the same, so that everything placed is checked against the screen it really appears on
	 */
	public void validate(int slotCount, int defaultWidth, int defaultHeight) {
		if (size != null) size.validate();
		int width = width(defaultWidth);
		int height = height(defaultHeight);
		if (inventory != null && (inventory.x < 0 || inventory.y < 0
				|| inventory.x + 162 > width || inventory.y + 76 > height)) {
			throw new IllegalArgumentException("gui.inventory must leave room for the player's 162x76 of slots inside the "
					+ width + "x" + height + " panel");
		}
		if (animation == null) {
			throw new IllegalArgumentException("gui.animation must be an object");
		}
		animation.validate();
		if (decorations != null) {
			for (Decoration decoration : decorations) {
				if (decoration == null) throw new IllegalArgumentException("gui.decorations cannot contain null");
				decoration.validate(width, height);
			}
		}
		if (selection == null) {
			throw new IllegalArgumentException("gui.selection must be an object");
		}
		selection.validate(width, height);
		if (bookButton != null && (bookButton.x < 0 || bookButton.x > width - 20 || bookButton.y < 0 || bookButton.y > height - 18))
			throw new IllegalArgumentException("gui.book_button must fit its 20x18 button inside the "
					+ width + "x" + height + " panel");
		if (frame == null) {
			throw new IllegalArgumentException("gui.frame must be one of " + Arrays.toString(FrameStyle.values()));
		}
		if (colors == null || textures == null) {
			throw new IllegalArgumentException("gui colors and textures cannot be null");
		}
		colors.validate();
		if (frames == null || slotStyles == null || labels == null)
			throw new IllegalArgumentException("gui frames, slot_styles and labels must be objects");
		frames.validate();
		slotStyles.validate();
		labels.validate(width, height);
		if (progress != null) progress.validate("progress", width, height);
		if (fuelGauge != null) fuelGauge.validate("fuel_gauge", width, height);
		if (title != null && title.text != null && title.text.length() > 128) {
			throw new IllegalArgumentException("gui.title is limited to 128 characters, tags included");
		}
		if (slots == null) return;
		if (slots.size() != slotCount) {
			throw new IllegalArgumentException("gui.slots needs one position per slot the screen holds ("
					+ slotCount + ") — on a station, in input, fuel, output order");
		}
		var taken = new HashSet<String>();
		for (Position position : slots) {
			if (position == null || position.x < 0 || position.y < 0 || position.x > width - 16 || position.y > height - 16) {
				throw new IllegalArgumentException("gui.slots positions must keep their 16x16 slot inside the "
						+ width + "x" + height + " panel");
			}
			// Two slots in one place would leave one of them unclickable.
			if (!taken.add(position.x + "," + position.y)) {
				throw new IllegalArgumentException("Two slots share the position "
						+ position.x + "," + position.y);
			}
			// So would a slot under the player's own, which is easy to do once the panel has been resized.
			Position player = inventoryStart(height);
			if (position.x + 16 > player.x && position.x < player.x + 162
					&& position.y + 16 > player.y && position.y < player.y + 76) {
				throw new IllegalArgumentException("The slot at " + position.x + "," + position.y
						+ " sits on the player's own slots, where it could not be clicked");
			}
		}
	}

	/**
	 * The style as it will be drawn, laid on in three layers: the arrangement that suits the screen, then the
	 * preset it names and that preset's parents, then whatever the pack wrote itself. Merged as JSON so that a
	 * field added here later is carried across without anyone having to remember it.
	 *
	 * @param defaults where this kind of screen puts things when the pack places nothing
	 * @param written  the {@code gui} object a pack wrote, or null for the preset's look alone
	 */
	public static ScreenStyle resolve(ScreenStyle defaults, JsonObject written) {
		JsonObject resolved = BaseGson.GSON.toJsonTree(defaults).getAsJsonObject();
		for (ScreenStylePreset preset : ScreenStylePreset.chain(presetId(written))) {
			mergeInto(resolved, preset.fields());
		}
		if (written != null) {
			JsonObject fields = written.deepCopy();
			// Which preset to start from, not a field of the look itself.
			fields.remove("preset");
			fields.remove("style");
			ScreenStylePreset.legacyFrame(fields);
			mergeInto(resolved, fields);
		}
		return BaseGson.GSON.fromJson(resolved, ScreenStyle.class);
	}

	/**
	 * The preset a written style starts from: its {@code preset}, or the older {@code style} — whose
	 * {@code CUSTOM} is the flat look — or the default one.
	 */
	public static Identifier presetId(JsonObject written) {
		String name = null;
		if (written != null && written.has("preset")) {
			name = written.get("preset").getAsString();
		} else if (written != null && written.has("style")) {
			name = written.get("style").getAsString().equalsIgnoreCase("CUSTOM") ? "flat" : "vanilla";
		}
		return ScreenStylePreset.id(name == null || name.isBlank() ? "vanilla" : name);
	}

	/**
	 * Lays {@code over} onto {@code into}: objects on both sides merge field by field, so setting one colour keeps
	 * the rest, and anything else — a number, a list, an explicit {@code null} — replaces what was there.
	 */
	private static void mergeInto(JsonObject into, JsonObject over) {
		for (var field : over.entrySet()) {
			JsonElement existing = into.get(field.getKey());
			if (field.getValue().isJsonObject() && existing != null && existing.isJsonObject()) {
				mergeInto(existing.getAsJsonObject(), field.getValue().getAsJsonObject());
			} else {
				into.add(field.getKey(), field.getValue().deepCopy());
			}
		}
	}

	/**
	 * Where a container screen's own slots sit when the pack places none itself: vanilla's chest grid, or its
	 * row of five for a hopper-sized container.
	 */
	public static ScreenStyle containerDefaults(int slotCount) {
		ScreenStyle style = new ScreenStyle();
		style.slots = new ArrayList<>();
		if (slotCount == HOPPER_SLOTS) {
			for (int slot = 0; slot < HOPPER_SLOTS; slot++) style.slots.add(new Position(44 + slot * 18, 20));
			return style;
		}
		for (int slot = 0; slot < slotCount; slot++) {
			style.slots.add(new Position(8 + slot % 9 * 18, 18 + slot / 9 * 18));
		}
		return style;
	}

	/** The panel a container of this many slots is drawn on: vanilla's chest height for its rows, or a hopper's. */
	public static int containerHeight(int slotCount) {
		return slotCount == HOPPER_SLOTS ? 133 : 114 + (slotCount + 8) / 9 * 18;
	}

	/** Where the player's own slots start on a container screen, below its own. */
	public static int containerInventoryTop(int slotCount) {
		return slotCount == HOPPER_SLOTS ? 51 : 18 + (slotCount + 8) / 9 * 18 + 13;
	}

	public static class Frames {
		/** Names are kept until validation so an invalid name cannot silently become inheritance. */
		public String panel;
		public String slot;
		public String button;

		/** Names already read: a screen asks for every slot's frame each frame, and packs only write a handful. */
		private static final Map<String, FrameStyle> NAMES = new ConcurrentHashMap<>();

		public FrameStyle resolve(String name, FrameStyle fallback) {
			if (name == null) return fallback;
			// An unknown name throws out of the lookup and is not remembered, so validation still reports it.
			return NAMES.computeIfAbsent(name, written -> {
				String normalized = written.toUpperCase(Locale.ROOT);
				return normalized.equals("CUT_CORNERS") ? FrameStyle.CHAMFERED : FrameStyle.valueOf(normalized);
			});
		}

		void validate() {
			for (String name : new String[]{panel, slot, button}) {
				try {
					resolve(name, FrameStyle.CLIPPED);
				} catch (IllegalArgumentException invalid) {
					throw new IllegalArgumentException("gui.frames must use one of "
							+ Arrays.toString(FrameStyle.values()) + " (or CUT_CORNERS): " + name);
				}
			}
		}
	}

	public static class SlotStyles {
		public SlotStyle input = new SlotStyle();
		public SlotStyle fuel = new SlotStyle();
		public SlotStyle output = new SlotStyle();
		public SlotStyle inventory = new SlotStyle();
		/** A container screen's own slots — a chest's grid, or a crate's rewards. */
		public SlotStyle contents = new SlotStyle();

		void validate() {
			for (SlotStyle style : new SlotStyle[]{input, fuel, output, inventory, contents}) {
				if (style == null) throw new IllegalArgumentException("gui.slot_styles entries must be objects");
				style.validate();
			}
		}
	}

	/** Each omitted field inherits the shared slot colour or sprite. */
	public static class SlotStyle {
		public String border;
		public String edge;
		public String fill;
		public Identifier texture;
		@SerializedName("large_texture")
		public Identifier largeTexture;
		@SerializedName("empty_icon")
		public Identifier emptyIcon;

		void validate() {
			for (String colour : new String[]{border, edge, fill}) if (colour != null) Colors.parse(colour);
		}
	}

	public static class Labels {
		public Position inputs;
		public Position result;
		public Position fuel;

		void validate(int width, int height) {
			for (Position position : new Position[]{inputs, result, fuel}) {
				if (position != null && (position.x < 0 || position.y < 0 || position.x > width - 1 || position.y > height - 1))
					throw new IllegalArgumentException("gui.labels positions must be inside the "
							+ width + "x" + height + " panel");
			}
		}
	}

	/** How the parts of a screen that have no texture are drawn, in the screen's colours. */
	public enum FrameStyle {
		/**
		 * The Java inventory: a dark outline, a light top-left edge and a shadowed bottom-right one, and slots sunk
		 * into it. The light edge is {@code slot_edge} and the shadow {@code panel_edge}.
		 */
		@SerializedName(value = "JAVA_CLASSIC", alternate = "java_classic")
		JAVA_CLASSIC,
		/** A dark outer ring, a lighter ring inside it and a flat middle, with the corners clipped. */
		@SerializedName(value = "CLIPPED", alternate = "clipped")
		CLIPPED,
		/** A border and a flat fill. */
		@SerializedName(value = "FLAT", alternate = "flat")
		FLAT,
		/** Only the fills, with no edges at all. */
		@SerializedName(value = "MINIMAL", alternate = "minimal")
		MINIMAL,
		/** A single-pixel outline around a flat fill. */
		@SerializedName(value = "OUTLINED", alternate = "outlined")
		OUTLINED,
		/** Raised shading on panels and buttons, reversed on slot wells. */
		@SerializedName(value = "BEVELED", alternate = "beveled")
		BEVELED,
		/** Two outlines with a fill-coloured gap; compact controls use one outline. */
		@SerializedName(value = "DOUBLE_BORDER", alternate = "double_border")
		DOUBLE_BORDER,
		/** Diagonally cut corners, larger than CLIPPED's one-pixel cuts. */
		@SerializedName(value = "CHAMFERED", alternate = {"chamfered", "CUT_CORNERS", "cut_corners"})
		CHAMFERED,
		/** Integer pixel steps approximating a rounded corner. */
		@SerializedName(value = "PIXEL_ROUNDED", alternate = "pixel_rounded")
		PIXEL_ROUNDED
	}

	/**
	 * The grid of pickable recipes: where it starts, and how many buttons fit across and down. A
	 * station with more recipes than fit scrolls the grid rather than growing it.
	 */
	public static class Selection {
		/** One button, matching the size a stonecutter draws its cuts at. */
		public static final int BUTTON_WIDTH = 16;
		public static final int BUTTON_HEIGHT = 18;

		public int x;
		public int y;
		public int columns;
		public int rows;

		public Selection(int x, int y, int columns, int rows) {
			this.x = x;
			this.y = y;
			this.columns = columns;
			this.rows = rows;
		}

		public int width() {
			return columns * BUTTON_WIDTH;
		}

		public int height() {
			return rows * BUTTON_HEIGHT;
		}

		void validate(int panelWidth, int panelHeight) {
			if (columns < 1 || columns > 9 || rows < 1 || rows > 6) {
				throw new IllegalArgumentException("gui.selection needs 1–9 columns and 1–6 rows");
			}
			// The recess reaches a pixel past the buttons, and the 12-pixel scrollbar sits 3 pixels to their right.
			if (x < 1 || y < 1 || x + width() + 16 > panelWidth || y + height() + 1 > panelHeight) {
				throw new IllegalArgumentException("gui.selection, with its scrollbar, must fit inside the "
						+ panelWidth + "x" + panelHeight + " panel");
			}
		}
	}

	/**
	 * A panel's size in pixels. Nine columns of player inventory need 176 across at the narrowest, and the
	 * screen has to fit the window at the player's GUI scale, which is what the upper bound is about.
	 */
	public static class Size {
		public int width = WIDTH;
		public int height = HEIGHT;

		void validate() {
			if (width < WIDTH || width > 512 || height < 100 || height > 512) {
				throw new IllegalArgumentException("gui.size must be 176 to 512 wide and 100 to 512 tall");
			}
		}
	}

	/**
	 * One thing drawn on the panel that is not a slot: a line of text, or a sprite. Drawn over the panel and
	 * under the items, in the order they are written.
	 */
	public static class Decoration {
		public Kind type = Kind.TEXT;
		public int x;
		public int y;
		/** A sprite's size. Text measures itself. */
		public int width = 16;
		public int height = 16;
		/** {@link Kind#TEXT} only: what to write, with the usual tags. */
		public PackText text;
		/** {@link Kind#SPRITE} only: the GUI sprite to draw. */
		public Identifier sprite;
		/** Text only. Unwritten, the screen's own {@code colors.text}. */
		public String color;
		/** Text only. Unwritten, the screen's {@code text_shadow}. */
		public Boolean shadow;
		/** Text only: whether {@code x} is the middle of the text rather than its left edge. */
		public boolean centered = false;
		/** Shown while the cursor is over this decoration. Optional. */
		public PackText tooltip;

		void validate(int panelWidth, int panelHeight) {
			if (type == null) {
				throw new IllegalArgumentException("gui.decorations type must be TEXT or SPRITE");
			}
			if (type == Kind.TEXT && (text == null || text.text == null || text.text.isEmpty())) {
				throw new IllegalArgumentException("A TEXT decoration needs text");
			}
			if (type == Kind.SPRITE && sprite == null) {
				throw new IllegalArgumentException("A SPRITE decoration needs a sprite");
			}
			if (type == Kind.SPRITE && (width < 1 || height < 1)) {
				throw new IllegalArgumentException("A SPRITE decoration needs a positive size");
			}
			if (color != null) Colors.parse(color);
			if (x < 0 || y < 0 || x > panelWidth || y > panelHeight) {
				throw new IllegalArgumentException("gui.decorations must sit inside the "
						+ panelWidth + "x" + panelHeight + " panel");
			}
		}

		public enum Kind {
			@SerializedName(value = "TEXT", alternate = "text")
			TEXT,
			@SerializedName(value = "SPRITE", alternate = "sprite")
			SPRITE
		}
	}

	/**
	 * How a screen animates rewards arriving, and how it opens. Every part is drawn by the client from what the
	 * server has already placed, so none of it decides what a player gets.
	 */
	public static class Animation {
		/** How the whole panel arrives when the screen opens. */
		public Open open = Open.NONE;
		/** How long the opening takes, in milliseconds. */
		@SerializedName("open_millis")
		public int openMillis = 180;
		/** Played once as the screen opens, for the player who opened it. Optional. */
		@SerializedName("open_sound")
		public Identifier openSound;
		/** How a reward slot is drawn while its reward is still on its way. */
		public Waiting waiting = Waiting.CYCLE;
		/** How a reward is drawn as it arrives. */
		public Landing landing = Landing.BOUNCE;
		/** How long one landing takes, in milliseconds. */
		@SerializedName("landing_millis")
		public int landingMillis = 280;
		/** How long each item is shown for while cycling, in milliseconds. */
		@SerializedName("cycle_millis")
		public int cycleMillis = 80;
		/** Whether a ring spreads out of the slot as a reward lands. */
		public boolean ring = true;

		void validate() {
			if (open == null) {
				throw new IllegalArgumentException("gui.animation.open must be one of "
						+ Arrays.toString(Open.values()));
			}
			if (openMillis < 0 || openMillis > 5000) {
				throw new IllegalArgumentException("gui.animation.open_millis must be 0 to 5000");
			}
			if (waiting == null || landing == null) {
				throw new IllegalArgumentException("gui.animation waiting must be one of "
						+ Arrays.toString(Waiting.values()) + " and landing one of "
						+ Arrays.toString(Landing.values()));
			}
			if (landingMillis < 0 || landingMillis > 5000) {
				throw new IllegalArgumentException("gui.animation.landing_millis must be 0 to 5000");
			}
			if (cycleMillis < 10 || cycleMillis > 2000) {
				throw new IllegalArgumentException("gui.animation.cycle_millis must be 10 to 2000");
			}
		}

		/** How a screen arrives when it is opened. */
		public enum Open {
			/** It is simply there, as vanilla's screens are. */
			@SerializedName(value = "NONE", alternate = "none")
			NONE,
			/** Grows into place from slightly smaller. */
			@SerializedName(value = "GROW", alternate = "grow")
			GROW,
			/** Slides down into place from above. */
			@SerializedName(value = "SLIDE", alternate = "slide")
			SLIDE
		}

		/** What fills a reward slot that is still waiting. */
		public enum Waiting {
			/** Cycles through what the pool might give, dimmed, the way a crate teases its contents. */
			@SerializedName(value = "CYCLE", alternate = "cycle")
			CYCLE,
			/** A dimmed square that breathes, showing no items at all. */
			@SerializedName(value = "PULSE", alternate = "pulse")
			PULSE,
			/** Nothing: an empty slot until its reward lands. */
			@SerializedName(value = "HIDDEN", alternate = "hidden")
			HIDDEN
		}

		/** How a reward arrives once the server has placed it. */
		public enum Landing {
			/** Lands large and settles back to size. */
			@SerializedName(value = "BOUNCE", alternate = "bounce")
			BOUNCE,
			/** Falls into the slot from above. */
			@SerializedName(value = "DROP", alternate = "drop")
			DROP,
			/** Spins as it shrinks into place. */
			@SerializedName(value = "SPIN", alternate = "spin")
			SPIN,
			/** Arrives at size under a bright flash that fades. */
			@SerializedName(value = "FLASH", alternate = "flash")
			FLASH,
			/** Simply appears. */
			@SerializedName(value = "NONE", alternate = "none")
			NONE
		}
	}

	/** The top-left corner of one slot, in screen pixels from the panel's corner. */
	public static class Position {
		public int x;
		public int y;

		public Position(int x, int y) {
			this.x = x;
			this.y = y;
		}
	}

	/** A drawn rectangle that fills up: the progress bar grows east, the fuel gauge grows north. */
	public static class Bar {
		public int x;
		public int y;
		public int width;
		public int height;

		public Bar(int x, int y, int width, int height) {
			this.x = x;
			this.y = y;
			this.width = width;
			this.height = height;
		}

		void validate(String name, int panelWidth, int panelHeight) {
			if (x < 0 || y < 0 || width < 1 || height < 1 || x + width > panelWidth || y + height > panelHeight) {
				throw new IllegalArgumentException("gui." + name + " must fit inside the "
						+ panelWidth + "x" + panelHeight + " panel with a positive size");
			}
		}
	}

	/**
	 * {@code #RRGGBB} or {@code #AARRGGBB}; a colour without alpha is drawn opaque. The defaults here are
	 * {@code obsidian:ore_ui}'s dark greys, which every preset starts from; the default preset,
	 * {@code obsidian:vanilla}, lays the Java inventory's colours over them.
	 */
	public static class Colors {
		/**
		 * The panel's outer edge, the ring inside it — the shadow, on {@code JAVA_CLASSIC} — and the panel itself.
		 */
		public String border = "#1E1E1E";
		@SerializedName("panel_edge")
		public String panelEdge = "#3C3C3C";
		public String panel = "#313131";
		/** The light edge of a {@code JAVA_CLASSIC} panel and of its raised buttons. Unwritten, {@code slot_edge}. */
		@SerializedName("panel_highlight")
		public String panelHighlight;
		/** A slot's outline, its shaded ring and its inside — and the same for the recess the recipe grid sits in. */
		@SerializedName("slot_border")
		public String slotBorder = "#181818";
		@SerializedName("slot_edge")
		public String slotEdge = "#505050";
		public String slot = "#282828";
		/** The heading and captions, and the inventory caption under them. */
		public String text = "#F4F4F4";
		@SerializedName("text_secondary")
		public String textSecondary = "#BDBDBD";
		/** A recipe button plain, under the cursor, and picked. The scrollbar's thumb takes the picked colour. */
		public String button = "#3C3C3C";
		@SerializedName("button_hovered")
		public String buttonHovered = "#505050";
		@SerializedName("button_selected")
		public String buttonSelected = "#6E6E6E";
		@SerializedName("button_selected_hovered")
		public String buttonSelectedHovered;
		@SerializedName("selection_outline")
		public String selectionOutline;
		@SerializedName("button_unavailable")
		public String buttonUnavailable;
		@SerializedName("cost_available")
		public String costAvailable = "#AAAAAA";
		@SerializedName("cost_unavailable")
		public String costUnavailable = "#FF5555";
		/** The arrow's shape, and the part of it that has filled. */
		@SerializedName("progress_track")
		public String progressTrack = "#282828";
		@SerializedName("progress_fill")
		public String progressFill = "#E0E0E0";
		/** The flame's shape, and the part of it still burning. */
		@SerializedName("fuel_track")
		public String fuelTrack = "#282828";
		public String fuel = "#E6AA52";

		private static final Pattern HEX = Pattern.compile("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}");

		/** @return the colour as ARGB, opaque when the pack gave six digits */
		public static int parse(String colour) {
			String digits = colour == null ? "" : colour.startsWith("#") ? colour.substring(1) : colour;
			if (!HEX.matcher(digits).matches()) {
				throw new IllegalArgumentException("Colour must be #RRGGBB or #AARRGGBB, not: " + colour);
			}
			long value = Long.parseLong(digits, 16);
			return digits.length() == 6 ? (int) (value | 0xFF000000L) : (int) value;
		}

		void validate() {
			for (String colour : new String[]{border, panelEdge, panel, slotBorder, slotEdge, slot, text, textSecondary,
					button, buttonHovered, buttonSelected, progressTrack, progressFill, fuelTrack, fuel, costAvailable, costUnavailable}) {
				parse(colour);
			}
			for (String colour : new String[]{buttonSelectedHovered, selectionOutline, buttonUnavailable, panelHighlight}) {
				if (colour != null) parse(colour);
			}
		}
	}

	/**
	 * Sprites for parts of the screen, drawn in place of their colours. Each is a GUI sprite id — a texture at
	 * {@code assets/<namespace>/textures/gui/sprites/<path>.png} — drawn at the part's full size, and the
	 * sprite's own {@code .mcmeta} decides how it fills that size: stretched, tiled, or nine-sliced so its
	 * corners keep their shape. A part left out is drawn in colours.
	 */
	public static class Textures {
		public Identifier panel;
		public Identifier slot;
		@SerializedName("large_slot")
		public Identifier largeSlot;
		/** Behind the recipe grid and the scrollbar. */
		public Identifier recess;
		/** The arrow, drawn whole and cut to how far it has filled, over {@code progress_empty}. */
		public Identifier progress;
		@SerializedName("progress_empty")
		public Identifier progressEmpty;
		/** The flame, drawn whole and cut to how much is still burning, over {@code fuel_empty}. */
		public Identifier fuel;
		@SerializedName("fuel_empty")
		public Identifier fuelEmpty;
		/** A recipe button; the hovered and picked ones fall back to it. */
		public Identifier button;
		@SerializedName("button_hovered")
		public Identifier buttonHovered;
		@SerializedName("button_selected")
		public Identifier buttonSelected;
		@SerializedName("button_selected_hovered")
		public Identifier buttonSelectedHovered;
		@SerializedName("button_unavailable")
		public Identifier buttonUnavailable;
		/** The scrollbar's thumb; the disabled one falls back to it. */
		public Identifier scroller;
		@SerializedName("scroller_disabled")
		public Identifier scrollerDisabled;
	}
}
