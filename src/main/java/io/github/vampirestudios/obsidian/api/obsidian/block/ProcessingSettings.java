package io.github.vampirestudios.obsidian.api.obsidian.block;

import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStylePreset;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.Holder;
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
	 * The kind of station this is: the name of a {@link ProcessingPreset}. A bare name like
	 * {@code "furnace"} — or the older {@code "FURNACE"} — is one of Obsidian's own, and
	 * {@code "examplepack:alloy_furnace"} is a pack's. Every field the preset sets can be overridden here.
	 */
	@SerializedName("type")
	public String type;
	/** How many ordered input slots, 1 to 4. Unwritten, the preset decides. */
	@SerializedName("input_slots")
	public Integer customInputSlots;
	/** How many output slots, 1 to 4 — as many results as one recipe can make. Unwritten, the preset decides. */
	@SerializedName("output_slots")
	public Integer customOutputSlots;
	/**
	 * How much faster than normal this block works — below 1 is slower. A number, a vanilla number
	 * provider, or the id of one a data pack registers, sampled when each craft starts. Unwritten, the
	 * preset decides.
	 */
	@SerializedName("speed")
	public ProcessingNumbers.FloatValue customSpeed;
	/**
	 * Whether this station burns fuel. Unwritten, the type decides — and a non-empty {@code fuels} list
	 * turns it on by itself, so writing this is only needed to turn fuel off on a type that has it.
	 */
	@SerializedName("requires_fuel")
	public Boolean customFuel;

	/**
	 * The recipes this station offers. An entry is either a recipe written out, or the id of a list in
	 * {@code processing/recipes} — a station with thirty of them can keep the list in a file of its own,
	 * and two stations can offer the same list without either repeating it.
	 *
	 * <pre>{@code "recipes": [ "examplepack:copper_cuts", { "id": "special", ... } ]}</pre>
	 *
	 * <p>A named list is expanded where it is named, so the order a pack writes is the order the player
	 * sees, and the whole lot obeys the usual rules — unique ids included, so a list pulled in twice is
	 * reported rather than quietly duplicated.
	 */
	public List<Recipe> recipes = new ArrayList<>();
	/** Empty means no fuel is required. One fuel item supplies the declared number of working ticks. */
	public List<Fuel> fuels = new ArrayList<>();

	/**
	 * Whether the player picks which recipe runs, the way a stonecutter offers every cut of one stone.
	 * The screen then shows every recipe as a button, and the station runs the one that was picked —
	 * so several recipes can share an input and differ only in what, and how much, they ask for.
	 *
	 * <p>Off by default, in which case the first recipe whose inputs match is the one that runs. A
	 * station that lets the player pick waits for a pick: with nothing chosen it stays idle rather than
	 * starting on whatever happens to fit.
	 */
	@SerializedName("recipe_selection")
	public Boolean recipeSelection;

	/**
	 * How a picked recipe is handed over. {@link SelectionMode#STATION} keeps the station a machine: it
	 * runs the pick over its {@code ticks} and stacks results in the output slot, over and over, while
	 * the inputs last. {@link SelectionMode#ON_DEMAND} makes it a workbench: nothing happens until the
	 * player clicks a recipe, and each click costs that recipe's inputs and makes exactly one.
	 */
	@SerializedName("selection_mode")
	public SelectionMode selectionMode;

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
	/**
	 * How the station's screen looks, kept as the pack wrote it. Every field is optional: what it leaves out comes
	 * from its {@code preset}, and then from the arrangement that suits the station's shape. See {@link #resolvedGui}.
	 */
	public JsonObject gui;

	/** How far a preset's parents may go before we assume they lead back to each other. */
	private static final int MAX_PRESET_DEPTH = 8;
	/** The preset this station names, then its parent, and so on — worked out once. */
	private transient List<ProcessingPreset> presets;

	/**
	 * The id the {@code type} names. A bare name is read in Obsidian's namespace and lower-cased, which is
	 * what keeps {@code "FURNACE"} from older packs meaning the same thing as {@code "furnace"}.
	 */
	public Identifier presetId() {
		String written = type == null || type.isBlank() ? "custom" : type;
		return written.indexOf(':') >= 0
				? Identifier.parse(written)
				: Identifier.fromNamespaceAndPath(ProcessingPreset.NAMESPACE, written.toLowerCase(java.util.Locale.ROOT));
	}

	private List<ProcessingPreset> presets() {
		if (presets != null) return presets;
		List<ProcessingPreset> chain = new ArrayList<>();
		Identifier id = presetId();
		for (int depth = 0; id != null; depth++) {
			if (depth >= MAX_PRESET_DEPTH) {
				throw new IllegalArgumentException("Processing presets lead back to each other at \"" + id + "\"");
			}
			ProcessingPreset preset = ContentRegistries.PROCESSING_PRESET.getValue(id);
			if (preset == null) {
				throw new IllegalArgumentException("No processing preset called \"" + id + "\". The built-in ones are "
						+ "processor, furnace, stonecutter, bench and custom; a pack's own live in processing/preset.");
			}
			chain.add(preset);
			id = preset.parent;
		}
		presets = chain;
		return chain;
	}

	/** The first preset in the chain that sets a field, or the fallback when none does. */
	private <T> T fromPresets(java.util.function.Function<ProcessingPreset, T> field, T fallback) {
		for (ProcessingPreset preset : presets()) {
			T value = field.apply(preset);
			if (value != null) return value;
		}
		return fallback;
	}

	public int inputSlots() {
		return customInputSlots != null ? customInputSlots : fromPresets(preset -> preset.inputSlots, 1);
	}

	public int outputSlots() {
		return customOutputSlots != null ? customOutputSlots : fromPresets(preset -> preset.outputSlots, 1);
	}

	/** What {@link #layout} worked out. Nothing it reads changes once the station has loaded. */
	private transient volatile Layout layout;

	/**
	 * This station's machine slots: how many of each kind, and so which index is which. Kept once worked out,
	 * since hoppers, comparators and both menus ask for it constantly and each asking walks the preset chain.
	 */
	public Layout layout() {
		Layout known = layout;
		if (known == null) layout = known = new Layout(inputSlots(), usesFuel(), outputSlots());
		return known;
	}

	/**
	 * Whether this station burns fuel: what it was told, or failing that what its preset does — and a
	 * station carrying fuels burns them whatever its preset says.
	 */
	public boolean usesFuel() {
		if (customFuel != null) return customFuel;
		return fromPresets(preset -> preset.requiresFuel, false) || (fuels != null && !fuels.isEmpty());
	}

	/** How fast this block works, or null for the normal rate. Sampled per craft. */
	public ProcessingNumbers.FloatValue speed() {
		return customSpeed != null ? customSpeed : fromPresets(preset -> preset.speed, null);
	}

	/** Whether the player picks what this station makes. */
	public boolean picks() {
		return recipeSelection != null ? recipeSelection : fromPresets(preset -> preset.recipeSelection, false);
	}

	/** Whether a picked recipe is worked over time, or made when its result is taken. */
	public SelectionMode mode() {
		return selectionMode != null ? selectionMode : fromPresets(preset -> preset.selectionMode, SelectionMode.STATION);
	}

	/**
	 * Every item this station burns, with tags opened up — what the recipe book's fuel slot shows. Only
	 * asked for once a world is running, when item tags have been loaded.
	 */
	public List<Identifier> fuelItems() {
		// Each item once: a pack may list an item and also a tag that holds it, and the book should not show it twice.
		java.util.Set<Identifier> items = new java.util.LinkedHashSet<>();
		for (Fuel fuel : fuels) {
			if (fuel.item != null) {
				items.add(fuel.item);
			} else if (fuel.tag != null) {
				for (Holder<net.minecraft.world.item.Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, fuel.tag))) {
					holder.unwrapKey().ifPresent(key -> items.add(key.identifier()));
				}
			}
		}
		return List.copyOf(items);
	}

	public int slotCount() {
		return layout().slotCount();
	}

	/**
	 * The screen as it will be drawn, laid on in three layers: the arrangement that suits this station's shape,
	 * then its preset and that preset's parents, then whatever the pack wrote in {@code gui}. Merged as JSON so
	 * that a field added to {@link ScreenStyle} later is carried across without anyone having to remember it here.
	 */
	public ScreenStyle resolvedGui() {
		return ScreenStyle.resolve(defaultStyle(layout(), picks(), mode() == SelectionMode.ON_DEMAND), gui);
	}

	/**
	 * Where everything goes on a station's screen when the pack places nothing itself, worked out from the
	 * station's shape.
	 *
	 * <p>Up to two inputs sit in a row, three or four in a 2×2 grid, and the outputs the same on the
	 * other side of the arrow; a single output gets the large result slot. A station burning fuel keeps
	 * vanilla's furnace shape — fuel under the inputs, the flame between — and with a 2×2 grid of inputs
	 * the flame moves beside the fuel slot instead. A station the player picks on gives the middle of
	 * the panel to the choices, like a stonecutter: inputs to the left, outputs to the right with the
	 * arrow under them, and the book button in the top corner.
	 */
	public static ScreenStyle defaultStyle(Layout layout, boolean picks, boolean bench) {
		ScreenStyle style = new ScreenStyle();
		style.slots = new ArrayList<>();

		int columns = Math.min(layout.inputs(), 2), rows = (layout.inputs() + 1) / 2;
		int left = picks ? (columns == 1 ? 20 : 12) : 56 - 18 * (columns - 1);
		int top = layout.fuel() ? (picks ? 15 : 17) : (picks ? 33 : 35) - 9 * (rows - 1);
		for (int input = 0; input < layout.inputs(); input++) {
			style.slots.add(new ScreenStyle.Position(left + input % 2 * 18, top + input / 2 * 18));
		}
		// Never drawn on a station without fuel, but a screen still reads it.
		style.fuelGauge = new ScreenStyle.Bar(39, 36, 14, 14);
		if (layout.fuel()) {
			int x = rows == 1 ? left + 9 * (columns - 1) : left + 18;
			style.slots.add(new ScreenStyle.Position(x, 53));
			// Where vanilla's furnace draws its flame: level with the fuel slot's left edge.
			style.fuelGauge = rows == 1 ? new ScreenStyle.Bar(x, top + 19, 14, 14) : new ScreenStyle.Bar(left + 1, 54, 14, 14);
		}

		int outColumns = Math.min(layout.outputs(), 2), outRows = (layout.outputs() + 1) / 2;
		int outLeft = picks ? (outColumns == 1 ? 143 : 134) : (outColumns == 1 ? 116 : 112);
		int outTop = picks ? (bench ? 33 : outRows == 1 ? 27 : 24) : 35 - 9 * (outRows - 1);
		for (int output = 0; output < layout.outputs(); output++) {
			style.slots.add(new ScreenStyle.Position(outLeft + output % 2 * 18, outTop + output / 2 * 18));
		}

		if (picks) {
			// The large result slot reaches five pixels past its item on every side.
			int bottom = outTop + outRows * 18 - 2 + (layout.outputs() == 1 ? 5 : 0);
			style.progress = new ScreenStyle.Bar(outLeft + (outColumns * 18 - 2) / 2 - 12, bottom + 4, 24, 16);
			style.bookButton = new ScreenStyle.Position(152, 4);
		} else {
			// Vanilla's furnace arrow, exactly.
			style.progress = new ScreenStyle.Bar(79, 34, 24, 16);
			style.bookButton = new ScreenStyle.Position(8, 52);
		}
		return style;
	}

	/** What {@link #recipeList} worked out, kept since what a station declares does not change once it has loaded. */
	private transient volatile List<Recipe> resolved;

	/**
	 * The recipes this station's own definition declares: those written out, and those in the {@code processing/recipe}
	 * files it names, in the order it names them. They reach the station the same way a data pack's recipes do — at
	 * startup they are written into a data pack as {@code obsidian:processing} recipes — so what the station actually
	 * offers, these and whatever data packs add, is {@code ProcessingRecipeIndex}'s to say.
	 */
	public List<Recipe> recipeList() {
		if (recipes == null) return List.of();
		if (resolved != null) return resolved;
		List<Recipe> list = new ArrayList<>();
		for (Recipe recipe : recipes) expand(recipe, list);
		resolved = List.copyOf(list);
		return resolved;
	}

	/** Puts what one entry stands for into {@code into}, in the place the pack named it. */
	private static void expand(Recipe entry, List<Recipe> into) {
		if (entry == null) return;
		if (entry.reference == null) {
			into.add(entry);
			return;
		}

		if (entry.referenceIsTag) {
			// Recipe tags were how another pack added to a station it did not own. A data-pack recipe names its
			// station itself now, which does the same without a list anyone has to keep in step.
			throw new IllegalArgumentException("\"#" + entry.reference + "\" names a tag of recipes, and recipe tags are no "
					+ "longer read. Give each recipe its station instead: a data-pack recipe with \"type\": "
					+ "\"obsidian:processing\" and \"station\" set to this block.");
		}

		Recipe single = ContentRegistries.PROCESSING_RECIPE.getValue(entry.reference);
		if (single == null) {
			throw new IllegalArgumentException("No processing/recipe called \"" + entry.reference
					+ "\". Recipes load before blocks, so the name is wrong or the file is missing.");
		}
		into.add(single);
	}

	public void validate() {
		if (automation == null || redstone == null)
			throw new IllegalArgumentException("processing needs an automation object and redstone IGNORE, POWERED or UNPOWERED");
		automation.validate(this);
		// A station may declare no recipes of its own, and take every one from data packs.
		if (recipes == null || recipes.size() > 256) {
			throw new IllegalArgumentException("processing.recipes must be a list of at most 256 recipes");
		}
		if (fuels == null || fuels.size() > 256) {
			throw new IllegalArgumentException("processing.fuels must be a list of at most 256 fuels");
		}
		// Resolving the chain is what reports a type that names no preset, or presets that loop.
		presets();
		// Checked on what the station ends up with, so a pack's own preset is held to the same limits.
		if (inputSlots() < 1 || inputSlots() > 4) {
			throw new IllegalArgumentException("processing.input_slots must be 1–4");
		}
		if (outputSlots() < 1 || outputSlots() > 4) {
			throw new IllegalArgumentException("processing.output_slots must be 1–4");
		}
		// Speed and ticks are number providers, whose values are only known when sampled — a scoreboard
		// or a random range cannot be range-checked here. The block entity keeps what it samples sane.
		if (usesFuel() && fuels.isEmpty()) {
			throw new IllegalArgumentException(type + " processing burns fuel, so it needs at least one fuel "
					+ "definition — or \"requires_fuel\": false to make it burn nothing");
		}
		var ids = new HashSet<String>();
		// Only the station's own recipes can be checked here; a data pack's are checked as they load, and left out
		// of a station they do not fit.
		for (Recipe recipe : recipeList()) {
			if (recipe == null || recipe.id == null || recipe.id.isBlank() || !ids.add(recipe.id)) {
				throw new IllegalArgumentException("Each processing recipe needs a unique id");
			}
			recipe.validateShape();
			String problem = fitProblem(recipe);
			if (problem != null) {
				throw new IllegalArgumentException("Recipe " + recipe.id + " does not fit " + type + ": " + problem);
			}
		}
		if (mode() == SelectionMode.ON_DEMAND) {
			if (!picks()) {
				throw new IllegalArgumentException("selection_mode ON_DEMAND needs recipe_selection: true, "
						+ "since it is the player picking that makes the item");
			}
			// Taking the result is the craft, so a bench has exactly one, and it always comes.
			if (outputSlots() != 1) {
				throw new IllegalArgumentException("selection_mode ON_DEMAND hands over one result, so output_slots must be 1");
			}
			// Nothing burns while a bench waits to be clicked, so a fuel slot on one would never empty.
			if (usesFuel()) {
				throw new IllegalArgumentException("selection_mode ON_DEMAND cannot burn fuel: it does no work "
						+ "over time. Use STATION for a station that consumes fuel.");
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
		// Resolved rather than read as written, so a preset that names nothing is reported here too.
		resolvedGui().validate(slotCount());
		var fuelIds = new HashSet<String>();
		for (Fuel fuel : fuels) {
			if (fuel == null || (fuel.item == null) == (fuel.tag == null)) {
				throw new IllegalArgumentException("Each fuel needs an item or a tag, and not both");
			}
			// An item and a tag are different names, so a fuel item and a tag holding it can both be listed;
			// whichever is listed first is the one a matching stack burns as.
			String name = fuel.item != null ? fuel.item.toString() : "#" + fuel.tag;
			if (!fuelIds.add(name)) {
				throw new IllegalArgumentException("Fuel " + name + " is listed twice");
			}
		}
	}

	/**
	 * Why a recipe cannot run on this station, or null when it can: more inputs or results than it has slots for, or
	 * a result that only sometimes comes on a bench, where taking the result is the craft.
	 */
	public String fitProblem(Recipe recipe) {
		if (recipe.inputs.size() > inputSlots()) {
			return "it takes " + recipe.inputs.size() + " inputs and the station has " + inputSlots() + " input slots";
		}
		if (recipe.results.size() > outputSlots()) {
			return "it makes " + recipe.results.size() + " results and the station has " + outputSlots()
					+ " output slots; more results need more \"output_slots\"";
		}
		if (mode() == SelectionMode.ON_DEMAND && recipe.results.getFirst().chance() < 1) {
			return "the station is a bench, where taking the result is the craft, so its result cannot have a chance";
		}
		return null;
	}

	/**
	 * How many of each kind of machine slot a station has, and so which index is which: the inputs first,
	 * then the fuel slot when there is one, then the outputs. The block entity, both menus and the screen
	 * all read slot indices from here, so none of them works the order out for itself.
	 */
	public record Layout(int inputs, boolean fuel, int outputs) {
		public int fuelSlot() {
			return inputs;
		}

		public int firstOutput() {
			return inputs + (fuel ? 1 : 0);
		}

		public int slotCount() {
			return firstOutput() + outputs;
		}

		public boolean isOutput(int slot) {
			return slot >= firstOutput() && slot < slotCount();
		}

		public net.minecraft.world.inventory.Slot.Section section(int slot) {
			if (isOutput(slot)) return net.minecraft.world.inventory.Slot.Section.RESULT;
			if (fuel && slot == fuelSlot()) return net.minecraft.world.inventory.Slot.Section.FUEL;
			return net.minecraft.world.inventory.Slot.Section.INPUT;
		}
	}

	/** Whether a picked recipe is worked on over time, or made one at a time on the player's click. */
	public enum SelectionMode {STATION, ON_DEMAND}

	public enum Redstone {IGNORE, POWERED, UNPOWERED}

	public enum Port {DEFAULT, NONE, INPUTS, INPUT_1, INPUT_2, INPUT_3, INPUT_4, FUEL, OUTPUT}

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
				if (port == Port.INPUT_3 && settings.inputSlots() < 3)
					throw new IllegalArgumentException("INPUT_3 needs three processing input slots");
				if (port == Port.INPUT_4 && settings.inputSlots() < 4)
					throw new IllegalArgumentException("INPUT_4 needs four processing input slots");
				if (port == Port.FUEL && !settings.usesFuel())
					throw new IllegalArgumentException("FUEL automation port needs a fuel-burning station");
			}
		}
	}

	/**
	 * One ingredient: {@code "minecraft:cobblestone"}, {@code "#minecraft:planks"}, or an object naming an
	 * {@code item} or a {@code tag} with a {@code count}.
	 */
	public static class Input {
		@SerializedName(value = "item", alternate = "id")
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

	public static class Recipe {
		/**
		 * Set when the pack wrote a name instead of a recipe: this entry stands for whatever that name
		 * holds, and is replaced by it before anything reads these recipes.
		 */
		public transient Identifier reference;
		/** Whether {@link #reference} was written with a {@code #}, and so names a tag. */
		public transient boolean referenceIsTag;

		/**
		 * Reads what a pack wrote in place of a recipe: {@code "examplepack:grate"} for one recipe or a
		 * list of them, {@code "#examplepack:copper"} for a tag of either.
		 */
		public static Recipe reference(String written) {
			String name = written.startsWith("#") ? written.substring(1) : written;
			Identifier id = Identifier.tryParse(name);
			if (id == null) {
				throw new IllegalArgumentException("\"" + written + "\" is not a recipe, nor the name of one");
			}
			Recipe recipe = new Recipe();
			recipe.reference = id;
			recipe.referenceIsTag = written.startsWith("#");
			return recipe;
		}

		public String id;
		public List<Input> inputs = new ArrayList<>();
		/**
		 * What the recipe makes, at most one per output slot, each written as a vanilla recipe's result is.
		 * A recipe making one thing writes {@code "result"} instead, and {@code "output"} is that one's older
		 * name. The first result is the one a bench hands over and the recipe book shows.
		 */
		public List<ProcessingResult> results = new ArrayList<>();
		/**
		 * How long one craft takes before the block's {@code speed}, 200 when left out. Any of vanilla's
		 * number providers, sampled when each craft starts. Per recipe, the way a furnace's cook time
		 * belongs to what is being cooked.
		 */
		public ProcessingNumbers.IntValue ticks;
		/** Experience this recipe stores in the station, handed over when its output is taken. */
		public float experience = 0;

		/**
		 * What a recipe must be wherever it is used, whichever station runs it: one to four inputs, each naming an item
		 * or a tag, one to four results, and sensible counts and experience. Whether it fits a particular station is
		 * {@link ProcessingSettings#fitProblem}'s.
		 */
		public void validateShape() {
			String name = id == null || id.isBlank() ? "(unnamed)" : id;
			if (inputs == null || inputs.isEmpty() || inputs.size() > 4) {
				throw new IllegalArgumentException("Recipe " + name + " needs one to four ordered inputs");
			}
			for (Input input : inputs) {
				if (input == null || (input.item == null) == (input.tag == null) || input.count < 1 || input.count > 64) {
					throw new IllegalArgumentException("Recipe " + name + "'s inputs need an item OR a tag, and a count of 1–64");
				}
			}
			if (results == null || results.isEmpty() || results.size() > 4) {
				throw new IllegalArgumentException("Recipe " + name + " needs one to four results");
			}
			for (ProcessingResult result : results) {
				if (result == null) throw new IllegalArgumentException("Recipe " + name + " has an empty result");
				result.validate(name);
			}
			if (!(experience >= 0) || experience > 1000) {
				throw new IllegalArgumentException("Recipe " + name + "'s experience must be 0–1000");
			}
		}
	}

	/**
	 * The station screen's appearance, sent to the client when the menu opens so that a station's own
	 * look reaches the screen that draws it.
	 */

	/**
	 * One fuel a station burns, shaped like vanilla's {@code cooking_fuel}: how long, and how fast. Named by
	 * {@code item} or {@code tag}, or written as just {@code "minecraft:charcoal"} or {@code "#minecraft:coals"}.
	 */
	public static class Fuel {
		@SerializedName(value = "item", alternate = "id")
		public Identifier item;
		public Identifier tag;

		public boolean matches(ItemStack stack) {
			if (stack.isEmpty()) return false;
			if (item != null) {
				return BuiltInRegistries.ITEM.containsKey(item) && stack.is(BuiltInRegistries.ITEM.getValue(item));
			}
			return tag != null && stack.is(TagKey.create(Registries.ITEM, tag));
		}

		/** How many working ticks one item gives, 1600 when left out. A number or a number provider. */
		public ProcessingNumbers.IntValue ticks;
		/** How much faster the station works while this fuel burns, 1 when left out. A number or a provider. */
		@SerializedName("speed_multiplier")
		public ProcessingNumbers.FloatValue speedMultiplier;
		/** Optional item stack returned in the fuel slot, like an empty bucket or bottle. */
		@SerializedName("remainder")
		public io.github.vampirestudios.obsidian.api.obsidian.ItemStackSpec remainder;
	}
}
