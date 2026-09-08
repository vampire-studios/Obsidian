package io.github.vampirestudios.obsidian.api.obsidian.block;

import com.google.gson.annotations.SerializedName;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Inline station recipes. References resolve when used, after all startup items are registered. */
public class ProcessingSettings {
	/**
	 * The station topology and timing profile. CUSTOM starts with two inputs and can override its
	 * topology, speed, and fuel policy; named profiles cover common station shapes.
	 */
	@SerializedName("type")
	public Type type = Type.CUSTOM;
	/** CUSTOM-only override for the number of ordered input slots. */
	@SerializedName("input_slots")
	public Integer customInputSlots;
	/** CUSTOM-only speed multiplier. */
	@SerializedName("speed")
	public Integer customSpeed;
	/** CUSTOM-only fuel switch. A non-empty fuels list also enables fuel. */
	@SerializedName("requires_fuel")
	public Boolean customFuel;

	public List<Recipe> recipes = new ArrayList<>();
	/** Empty means no fuel is required. One fuel item supplies the declared number of working ticks. */
	public List<Fuel> fuels = new ArrayList<>();

	/**
	 * Whether a station that stalls keeps the progress it had. The default matches a furnace: progress
	 * unwinds while the station cannot work, so a half-processed input cannot be moved between stations
	 * to skip the wait.
	 */
	@SerializedName("keep_progress")
	public boolean keepProgress = false;

	/** Played every {@code sound_interval} ticks while the station is working. */
	@SerializedName("working_sound")
	public Identifier workingSound;
	/** Played once each time a recipe finishes. */
	@SerializedName("finished_sound")
	public Identifier finishedSound;
	/** Ticks between two working sounds. */
	@SerializedName("sound_interval")
	public int soundInterval = 60;
	/** A simple particle emitted above the station while it works, such as {@code minecraft:smoke}. */
	@SerializedName("working_particle")
	public Identifier workingParticle;

	/** What a comparator beside the station reads. */
	public Comparator comparator = Comparator.PROGRESS;
	/** Defaults preserve the original hopper layout and always-on processing. */
	public Automation automation = new Automation();
	public Redstone redstone = Redstone.IGNORE;

	public enum Redstone { IGNORE, POWERED, UNPOWERED }
	public enum Port { DEFAULT, NONE, INPUTS, INPUT_1, INPUT_2, FUEL, OUTPUT }

	public static class Automation {
		public boolean enabled = true;
		public Port top = Port.DEFAULT;
		public Port bottom = Port.DEFAULT;
		public Port front = Port.DEFAULT;
		public Port back = Port.DEFAULT;
		public Port left = Port.DEFAULT;
		public Port right = Port.DEFAULT;

		void validate(ProcessingSettings settings) {
			for (Port port : new Port[]{top, bottom, front, back, left, right}) {
				if (port == null) throw new IllegalArgumentException("processing.automation has an unknown port");
				if (port == Port.INPUT_2 && settings.inputSlots() < 2)
					throw new IllegalArgumentException("INPUT_2 needs two processing input slots");
				if (port == Port.FUEL && !settings.usesFuel())
					throw new IllegalArgumentException("FUEL automation port needs a fuel-burning station");
			}
		}
	}

	/** How the station's screen looks. Every field has a working default, so {@code gui} is optional. */
	public Gui gui = new Gui();

	public int inputSlots() {
		if (type == Type.CUSTOM && customInputSlots != null) {
			return customInputSlots;
		}
		return type == null ? Type.CUSTOM.inputSlots() : type.inputSlots();
	}

	public boolean usesFuel() {
		return (type == Type.CUSTOM && Boolean.TRUE.equals(customFuel))
				|| (type != Type.CUSTOM && type != null && type.requiresFuel())
				|| (fuels != null && !fuels.isEmpty());
	}

	public int speed() {
		if (type == Type.CUSTOM && customSpeed != null) {
			return customSpeed;
		}
		return type == null ? Type.CUSTOM.speed() : type.speed();
	}

	public int fuelSlot() {
		return inputSlots();
	}

	public int outputSlot() {
		return inputSlots() + (usesFuel() ? 1 : 0);
	}

	public int slotCount() {
		return outputSlot() + 1;
	}

	/**
	 * Where this station's machine slots sit, in slot order, falling back to the default arrangement:
	 * inputs in a row, the fuel slot under the first of them, the output off to the right.
	 */
	public List<Gui.Position> slotPositions() {
		if (gui != null && gui.slots != null && gui.slots.size() == slotCount()) {
			return List.copyOf(gui.slots);
		}
		List<Gui.Position> positions = new ArrayList<>();
		int output = outputSlot();
		int fuel = usesFuel() ? fuelSlot() : -1;
		for (int index = 0; index < slotCount(); index++) {
			if (index == output) {
				positions.add(new Gui.Position(124, 30));
			} else if (index == fuel) {
				positions.add(new Gui.Position(38, 56));
			} else {
				positions.add(new Gui.Position(38 + index * 22, 30));
			}
		}
		return positions;
	}

	public void validate() {
		if (automation == null || redstone == null)
			throw new IllegalArgumentException("processing needs an automation object and redstone IGNORE, POWERED or UNPOWERED");
		automation.validate(this);
		if (recipes == null || recipes.isEmpty() || recipes.size() > 256) {
			throw new IllegalArgumentException("processing.recipes needs 1–256 recipes");
		}
		if (fuels == null || fuels.size() > 256) {
			throw new IllegalArgumentException("processing.fuels must be a list of at most 256 fuels");
		}
		if (type == null) {
			throw new IllegalArgumentException("processing.type must be one of CUSTOM, FURNACE, BLAST_FURNACE, SMOKER, CAMPFIRE, MIXER, GRINDER or PRESS");
		}
		if (type == Type.CUSTOM
				&& ((customInputSlots != null && (customInputSlots < 1 || customInputSlots > 2))
				|| (customSpeed != null && (customSpeed < 1 || customSpeed > 8)))) {
			throw new IllegalArgumentException("CUSTOM input_slots must be 1–2 and speed must be 1–8");
		}
		if (type != Type.CUSTOM && (customInputSlots != null || customSpeed != null || customFuel != null)) {
			throw new IllegalArgumentException("input_slots, speed and requires_fuel are only valid for CUSTOM processing");
		}
		if ((type.requiresFuel() || (type == Type.CUSTOM && Boolean.TRUE.equals(customFuel)))
				&& fuels.isEmpty()) {
			throw new IllegalArgumentException(type + " processing requires at least one fuel definition");
		}
		if (!type.requiresFuel() && !fuels.isEmpty() && type != Type.CUSTOM) {
			throw new IllegalArgumentException(type + " processing does not accept fuel definitions");
		}
		var ids = new HashSet<String>();
		for (Recipe recipe : recipes) {
			if (recipe == null || recipe.id == null || recipe.id.isBlank() || !ids.add(recipe.id)) {
				throw new IllegalArgumentException("Each processing recipe needs a unique id");
			}
			if (recipe.inputs == null || recipe.inputs.isEmpty() || recipe.inputs.size() > inputSlots()) {
				throw new IllegalArgumentException("Recipe " + recipe.id + " needs one to " + inputSlots() + " ordered inputs for " + type);
			}
			for (Input input : recipe.inputs) {
				if (input == null || (input.item == null) == (input.tag == null)
						|| input.count < 1 || input.count > 64) {
					throw new IllegalArgumentException("Recipe inputs need item OR tag, and count 1–64");
				}
			}
			if (recipe.output == null || recipe.output.item == null
					|| recipe.output.count < 1 || recipe.output.count > 64) {
				throw new IllegalArgumentException("Recipe output needs item and count 1–64");
			}
			if (recipe.ticks < 1 || recipe.ticks > 32000) {
				throw new IllegalArgumentException("Recipe ticks must be 1–32000");
			}
			if (!(recipe.experience >= 0) || recipe.experience > 1000) {
				throw new IllegalArgumentException("Recipe experience must be 0–1000");
			}
		}
		if (comparator == null) {
			throw new IllegalArgumentException("processing.comparator must be one of PROGRESS, OUTPUT or FUEL");
		}
		if (comparator == Comparator.FUEL && !usesFuel()) {
			throw new IllegalArgumentException("comparator FUEL needs a station that burns fuel");
		}
		if (soundInterval < 1 || soundInterval > 1200) {
			throw new IllegalArgumentException("processing.sound_interval must be 1–1200 ticks");
		}
		if (gui == null) {
			throw new IllegalArgumentException("processing.gui must be an object");
		}
		gui.validate(slotCount());
		var fuelIds = new HashSet<Identifier>();
		for (Fuel fuel : fuels) {
			if (fuel == null || fuel.item == null || !fuelIds.add(fuel.item)
					|| fuel.ticks < 1 || fuel.ticks > 32000) {
				throw new IllegalArgumentException("Fuels need unique item IDs and ticks 1–32000");
			}
		}
	}

	public enum Type {
		CUSTOM(2, false, 1),
		FURNACE(1, true, 1),
		BLAST_FURNACE(1, true, 2),
		SMOKER(1, true, 2),
		CAMPFIRE(1, false, 1),
		MIXER(2, false, 1),
		GRINDER(1, false, 1),
		PRESS(1, false, 1);

		private final int inputSlots;
		private final boolean fuel;
		private final int speed;

		Type(int inputSlots, boolean fuel, int speed) {
			this.inputSlots = inputSlots;
			this.fuel = fuel;
			this.speed = speed;
		}

		public int inputSlots() {
			return inputSlots;
		}

		public boolean requiresFuel() {
			return fuel;
		}

		public int speed() {
			return speed;
		}
	}

	public static class Input {
		public Identifier item;
		public Identifier tag;
		public int count = 1;

		public boolean matches(ItemStack stack) {
			if (stack.isEmpty()) {
				return false;
			}
			if (item != null) {
				return BuiltInRegistries.ITEM.containsKey(item)
						&& stack.is(BuiltInRegistries.ITEM.getValue(item));
			}
			return tag != null && stack.is(TagKey.create(Registries.ITEM, tag));
		}
	}

	public static class Output {
		public Identifier item;
		public int count = 1;

		public ItemStack stack() {
			if (item == null || !BuiltInRegistries.ITEM.containsKey(item)) {
				return ItemStack.EMPTY;
			}
			ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(item), count);
			if (count > stack.getMaxStackSize()) {
				return ItemStack.EMPTY;
			}
			return stack;
		}
	}

	public static class Recipe {
		public String id;
		public List<Input> inputs = new ArrayList<>();
		public Output output;
		public int ticks = 200;
		/** Experience this recipe stores in the station, handed over when its output is taken. */
		public float experience = 0;
	}

	/**
	 * The station screen's appearance, sent to the client when the menu opens so that a station's own
	 * look reaches the screen that draws it.
	 */
	public static class Gui {
		/** Screen title. Falls back to the block's name. */
		public String title;
		@SerializedName("show_labels")
		public boolean showLabels = true;
		public Colors colors = new Colors();
		public Bar progress = new Bar(90, 35, 25, 7);
		@SerializedName("fuel_gauge")
		public Bar fuelGauge = new Bar(30, 56, 4, 16);

		/**
		 * Where the machine slots sit, in slot order: the inputs, then the fuel slot when there is one,
		 * then the output. Leave it out for the default arrangement.
		 */
		public List<Position> slots;

		public void validate(int slotCount) {
			if (colors == null || progress == null || fuelGauge == null) {
				throw new IllegalArgumentException("processing.gui colors, progress and fuel_gauge cannot be null");
			}
			colors.validate();
			progress.validate("progress");
			fuelGauge.validate("fuel_gauge");
			if (title != null && title.length() > 128) {
				throw new IllegalArgumentException("processing.gui.title is limited to 128 characters");
			}
			if (slots == null) return;
			if (slots.size() != slotCount) {
				throw new IllegalArgumentException("processing.gui.slots needs one position per machine slot ("
						+ slotCount + "), in input, fuel, output order");
			}
			var taken = new HashSet<String>();
			for (Position position : slots) {
				if (position == null || position.x < 0 || position.y < 0 || position.x > 496 || position.y > 496) {
					throw new IllegalArgumentException("processing.gui.slots positions must sit within the screen");
				}
				// Two slots in one place would leave one of them unclickable.
				if (!taken.add(position.x + "," + position.y)) {
					throw new IllegalArgumentException("Two processing slots share the position "
							+ position.x + "," + position.y);
				}
			}
		}

		/** The top-left corner of one slot, in screen pixels from the panel's corner. */
		public static class Position {
			public int x;
			public int y;

			public Position() {
			}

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

			public Bar() {
			}

			public Bar(int x, int y, int width, int height) {
				this.x = x;
				this.y = y;
				this.width = width;
				this.height = height;
			}

			void validate(String name) {
				if (x < 0 || y < 0 || width < 1 || height < 1 || x + width > 512 || y + height > 512) {
					throw new IllegalArgumentException("processing.gui." + name + " must sit within the screen with a positive size");
				}
			}
		}

		/** {@code #RRGGBB} or {@code #AARRGGBB}; a colour without alpha is drawn opaque. */
		public static class Colors {
			public String border = "#CBC9C2";
			public String panel = "#333D42";
			@SerializedName("slot_border")
			public String slotBorder = "#121A1F";
			public String slot = "#677379";
			public String text = "#FFFFFF";
			@SerializedName("progress_track")
			public String progressTrack = "#182226";
			@SerializedName("progress_fill")
			public String progressFill = "#72CDB2";
			public String fuel = "#E6AA52";

			void validate() {
				for (String colour : new String[]{border, panel, slotBorder, slot, text, progressTrack, progressFill, fuel}) {
					parse(colour);
				}
			}

			/** @return the colour as ARGB, opaque when the pack gave six digits */
			public static int parse(String colour) {
				String digits = colour == null ? "" : colour.startsWith("#") ? colour.substring(1) : colour;
				if (!digits.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) {
					throw new IllegalArgumentException("Colour must be #RRGGBB or #AARRGGBB, not: " + colour);
				}
				long value = Long.parseLong(digits, 16);
				return digits.length() == 6 ? (int) (value | 0xFF000000L) : (int) value;
			}
		}
	}

	/**
	 * What a comparator reads from a station. Each mode is a whole-station reading rather than a slot
	 * count, so a redstone build can wait for a batch, for a full output, or for the fire to go out.
	 */
	public enum Comparator {
		/** How far the current recipe has come, 0 when the station is idle. */
		PROGRESS,
		/** How full the output slot is. */
		OUTPUT,
		/** How much of the current fuel item is left. */
		FUEL
	}

	public static class Fuel {
		public Identifier item;
		public int ticks = 1600;
		/** Optional empty bucket/bottle returned in the fuel slot. */
		@SerializedName("remainder")
		public Identifier remainder;
	}
}
