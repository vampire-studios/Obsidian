package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.addon_modules.ContentUtils;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingResult;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.network.ProcessingGuiPayload;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** A station that turns its ordered inputs into outputs over time, optionally burning fuel to do it. */
public class ProcessingBlockEntity extends SlottedBlockEntity implements ExtendedMenuProvider<ProcessingGuiPayload> {

	private int progress;
	private int duration;
	private int fuel;
	private int fuelDuration;
	/** The burning fuel's speed multiplier, 1 when nothing is burning or the fuel sets none. */
	private float fuelSpeed = 1;
	private float experience;
	private String recipeId = "";
	/** The recipe the player picked on a {@code recipe_selection} station; empty when none is picked. */
	private String selectedId = "";

	public final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return switch (index) {
				case 0 -> progress;
				case 1 -> duration;
				case 2 -> fuel;
				case 3 -> fuelDuration;
				// Five values, matching the client's menu exactly: anything beyond what the client built
				// its menu with is broadcast at an index that side has no slot for.
				case 4 -> selectedIndex();
				default -> 0;
			};
		}

		@Override
		public void set(int index, int value) {
			switch (index) {
				case 0 -> progress = value;
				case 1 -> duration = value;
				case 2 -> fuel = value;
				case 3 -> fuelDuration = value;
			}
		}

		@Override
		public int getCount() {
			return 5;
		}
	};

	public ProcessingBlockEntity(Identifier id, BlockPos pos, BlockState state, Block definition) {
		super(id, pos, state, definition);
	}

	public static void tick(Level level, BlockPos pos, BlockState state, ProcessingBlockEntity entity) {
		if (!level.isClientSide()) entity.work();
	}

	/** What a result is read against: the running world's registries, or none before it has one. */
	private HolderLookup.Provider registries() {
		return level == null ? null : level.registryAccess();
	}

	public ProcessingSettings processing() {
		return definition.behaviour.processing;
	}

	/**
	 * Every recipe this station offers — its own, and whatever data packs add for it — in the order its picking grid
	 * shows them, which is the order a pick's index refers to.
	 */
	public List<ProcessingSettings.Recipe> stationRecipes() {
		return ProcessingRecipeIndex.forStation(level, getBlockState().getBlock(), processing());
	}

	@Override
	protected String defaultNameKey() {
		return "container.obsidian.processing";
	}

	@Override
	protected int slotCount() {
		return definition.behaviour.processing.slotCount();
	}

	@Override
	protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
		ProcessingSettings settings = processing();
		// Built from the same layout and look the client is sent, so both sides lay out the same slots.
		if (settings.mode() == ProcessingSettings.SelectionMode.ON_DEMAND) {
			return new ProcessingBenchMenu(OMenus.PROCESSING_BENCH, id, inventory, this, data,
					settings.layout(), settings.resolvedGui());
		}
		return new ProcessingStationMenu(OMenus.PROCESSING_STATION, id, inventory, this, data,
				settings.layout(), settings.resolvedGui());
	}

	/** Sent with the open-screen packet: what the client builds its half of the menu from. */
	@Override
	public ProcessingGuiPayload getScreenOpeningData(ServerPlayer player) {
		return ProcessingGuiPayload.of(processing(), BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()),
				stationRecipes(), player.level().registryAccess());
	}

	/** Recipes count up to 64, and the output slot is compared against the same ceiling. */
	@Override
	public int getMaxStackSize() {
		return 64;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		progress = Math.clamp(input.getIntOr("Progress", 0), 0, 32000);
		fuel = Math.clamp(input.getIntOr("Fuel", 0), 0, 32000);
		fuelDuration = Math.clamp(input.getIntOr("FuelDuration", 0), 0, 32000);
		// Saved, because a rolled length rolled again on load would make a half-done craft shorter or longer.
		duration = Math.clamp(input.getIntOr("Duration", 0), 0, 320000);
		fuelSpeed = input.getFloatOr("FuelSpeed", 1);
		experience = Math.clamp(input.getFloatOr("Experience", 0), 0, 1_000_000);
		recipeId = input.getStringOr("Recipe", "");
		selectedId = input.getStringOr("Selected", "");
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("Progress", progress);
		output.putInt("Fuel", fuel);
		output.putInt("FuelDuration", fuelDuration);
		output.putInt("Duration", duration);
		output.putFloat("FuelSpeed", fuelSpeed);
		output.putFloat("Experience", experience);
		output.putString("Recipe", recipeId);
		output.putString("Selected", selectedId);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		ProcessingSettings settings = processing();
		ProcessingSettings.Layout layout = settings.layout();
		if (slot < 0 || slot >= getContainerSize() || layout.isOutput(slot)) {
			return false;
		}
		if (layout.fuel() && slot == layout.fuelSlot()) {
			return fuelFor(stack) != null;
		}
		if (slot >= layout.inputs()) {
			return false;
		}
		return stationRecipes().stream().anyMatch(recipe -> recipe.inputs.size() > slot && recipe.inputs.get(slot).matches(stack));
	}

	/**
	 * What {@link #getSlotsForFace} answered for each face, under the facing in {@link #faceSlotsFront}. A hopper
	 * asks every few ticks, and once more for every slot it tries, so the answer is worked out once per facing.
	 * The arrays are shared and must not be changed by whoever is handed one, as with vanilla's furnace.
	 */
	private final int[][] faceSlots = new int[Direction.values().length][];
	private Direction faceSlotsFront;

	@Override
	public int[] getSlotsForFace(Direction face) {
		Direction front = getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
				? getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
		// A rotated station exposes its ports on different faces, so a new facing starts the answers over.
		if (front != faceSlotsFront) {
			java.util.Arrays.fill(faceSlots, null);
			faceSlotsFront = front;
		}
		int[] slots = faceSlots[face.ordinal()];
		if (slots == null) faceSlots[face.ordinal()] = slots = slotsForFace(face, front);
		return slots;
	}

	private int[] slotsForFace(Direction face, Direction front) {
		ProcessingSettings settings = processing();
		ProcessingSettings.Layout layout = settings.layout();
		var ports = settings.automation;
		if (!ports.enabled) return new int[0];
		ProcessingSettings.Port port = face == Direction.UP ? ports.top : face == Direction.DOWN ? ports.bottom
				: face == front ? ports.front : face == front.getOpposite() ? ports.back
				: face == front.getCounterClockWise() ? ports.left : ports.right;
		int[] inputs = IntStream.range(0, layout.inputs()).toArray();
		int[] outputs = IntStream.range(layout.firstOutput(), layout.slotCount()).toArray();
		if (port != ProcessingSettings.Port.DEFAULT) {
			return switch (port) {
				case INPUTS -> inputs;
				case INPUT_1 -> new int[]{0};
				case INPUT_2 -> new int[]{1};
				case INPUT_3 -> new int[]{2};
				case INPUT_4 -> new int[]{3};
				case FUEL -> new int[]{layout.fuelSlot()};
				case OUTPUT -> outputs;
				default -> new int[0];
			};
		}
		if (face == Direction.UP) {
			return inputs;
		}
		if (face == Direction.DOWN) {
			// Spent fuel containers leave from below too, after the outputs.
			return layout.fuel() ? IntStream.concat(IntStream.of(outputs), IntStream.of(layout.fuelSlot())).toArray() : outputs;
		}
		return layout.fuel() ? new int[]{layout.fuelSlot()} : inputs;
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
		ProcessingSettings.Layout layout = processing().layout();
		return exposed(slot, face) && (layout.isOutput(slot)
				|| (layout.fuel() && slot == layout.fuelSlot() && fuelFor(stack) == null));
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
		return exposed(slot, face) && canPlaceItem(slot, stack);
	}

	private boolean exposed(int slot, Direction face) {
		for (int exposed : getSlotsForFace(face)) {
			if (exposed == slot) return true;
		}
		return false;
	}

	private ProcessingSettings.Fuel fuelFor(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		return processing().fuels.stream()
				.filter(fuel -> fuel.matches(stack))
				.findFirst()
				.orElse(null);
	}

	/**
	 * Picks which recipe this station makes, by its position in the pack's list. Anything outside the
	 * list clears the pick, which is how the screen unpicks one.
	 */
	public void select(int index) {
		List<ProcessingSettings.Recipe> recipes = stationRecipes();
		String picked = index >= 0 && index < recipes.size() ? recipes.get(index).id : "";
		if (picked.equals(selectedId)) return;
		selectedId = picked;
		// The station is making something else now, so what the last choice had part-built is void.
		progress = 0;
		setChanged();
	}

	/** The recipe the player picked, or null when none is picked or the pick is no longer in the list. */
	public ProcessingSettings.Recipe selectedRecipe() {
		if (selectedId.isEmpty()) return null;
		return stationRecipes().stream()
				.filter(recipe -> recipe.id.equals(selectedId)).findFirst().orElse(null);
	}

	/**
	 * What a bench would hand over right now: the picked recipe's result when the inputs can cover it,
	 * and nothing otherwise. This is a preview — it has not been paid for, so it lives in the menu's own
	 * result slot rather than in the station, where a hopper could reach it.
	 */
	public ItemStack preview() {
		ProcessingSettings.Recipe recipe = selectedRecipe();
		return recipe == null || !matches(recipe) ? ItemStack.EMPTY : recipe.results.getFirst().stack(registries());
	}

	/**
	 * Charges for one craft of the picked recipe, which is what taking the preview costs. The inputs go
	 * here and the experience the recipe banks is handed over with the item, the way a stonecutter pays
	 * out as you take rather than storing anything up.
	 *
	 * @return whether the craft was actually paid for
	 */
	public boolean payForCraft(Player player) {
		ProcessingSettings.Recipe recipe = selectedRecipe();
		if (recipe == null || !matches(recipe) || recipe.results.getFirst().stack(registries()).isEmpty()) return false;

		for (int slot = 0; slot < recipe.inputs.size(); slot++) {
			getItem(slot).shrink(recipe.inputs.get(slot).count);
		}
		experience += recipe.experience;
		if (level instanceof ServerLevel server) {
			WorldEventManager.onProcessing(server, worldPosition,
					BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()), recipe.id);
		}
		craftSound();
		setChanged();
		awardExperience(player);
		return true;
	}

	/**
	 * A bench's craft is a single moment rather than a process, so it wants the sound a stonecutter makes
	 * when a cut is taken. A pack's own {@code finished_sound} replaces it; without one the bench would
	 * otherwise be silent, which reads as nothing having happened.
	 */
	private void craftSound() {
		if (processing().finishedSound != null) {
			playSound(processing().finishedSound, 1.0F);
		} else if (level != null) {
			level.playSound(null, worldPosition, SoundEvents.UI_STONECUTTER_TAKE_RESULT,
					SoundSource.BLOCKS, 1.0F, 1.0F);
		}
	}

	/** Where the picked recipe sits in the pack's list, or -1 when nothing is picked. */
	private int selectedIndex() {
		if (selectedId.isEmpty()) return -1;
		List<ProcessingSettings.Recipe> recipes = stationRecipes();
		for (int index = 0; index < recipes.size(); index++) {
			if (recipes.get(index).id.equals(selectedId)) return index;
		}
		return -1;
	}

	/**
	 * The recipe to run this tick: the picked one on a station the player chooses from, and otherwise the
	 * first one whose inputs are all present.
	 *
	 * @return null when the station has nothing to do
	 */
	private ProcessingSettings.Recipe chosen() {
		ProcessingSettings settings = processing();
		if (!settings.picks()) {
			return stationRecipes().stream().filter(this::matches).findFirst().orElse(null);
		}
		// A station the player picks from waits to be told: with nothing picked it would otherwise start
		// on whichever recipe happened to be declared first, which is not what was asked for.
		ProcessingSettings.Recipe picked = selectedRecipe();
		return picked != null && matches(picked) ? picked : null;
	}

	private boolean matches(ProcessingSettings.Recipe recipe) {
		for (int i = 0; i < processing().inputSlots(); i++) {
			if (i >= recipe.inputs.size()) {
				if (!getItem(i).isEmpty()) {
					return false;
				}
			} else if (!recipe.inputs.get(i).matches(getItem(i))
					|| getItem(i).getCount() < recipe.inputs.get(i).count) {
				return false;
			}
		}
		return true;
	}

	private void work() {
		// A bench does nothing on its own: it waits for the click that both picks and pays.
		if (processing().mode() == ProcessingSettings.SelectionMode.ON_DEMAND) {
			setLit(false);
			notifyComparators();
			return;
		}
		boolean powered = level.hasNeighborSignal(worldPosition);
		if ((processing().redstone == ProcessingSettings.Redstone.POWERED && !powered)
				|| (processing().redstone == ProcessingSettings.Redstone.UNPOWERED && powered)) {
			// A redstone pause preserves both progress and fuel, even without keep_progress.
			setLit(false);
			notifyComparators();
			return;
		}
		boolean working = advance();
		if (!working) idle();
		setLit(working);
		if (working) ambience(processing());
		notifyComparators();
	}

	/**
	 * Runs one tick of the current recipe.
	 *
	 * @return whether the station actually did any work, which is what drives its lit state, its sounds
	 *         and whether progress is allowed to stand still
	 */
	/**
	 * How many ticks this craft takes: the recipe's time over the block's speed and the burning fuel's
	 * multiplier, each sampled once, in the same loot context vanilla's furnace samples its fuel in.
	 */
	private int rollDuration(ServerLevel server, ProcessingSettings.Recipe recipe, ProcessingSettings settings) {
		var context = getLootContext(server);
		int ticks = recipe.ticks == null ? 200 : recipe.ticks.get(context, 200);
		float speed = settings.speed() == null ? 1 : settings.speed().get(context, 1);
		float rate = speed * fuelSpeed;
		// A provider can land anywhere, so the result is kept sane rather than trusted: at least one tick,
		// and a rate of zero or less works at the normal rate instead of never finishing.
		if (!(rate > 0)) rate = 1;
		return (int) Math.clamp((long) Math.ceil(ticks / rate), 1L, 320000L);
	}

	private boolean advance() {
		ProcessingSettings settings = processing();
		var recipe = chosen();
		if (recipe == null) {
			return false;
		}
		if (!recipe.id.equals(recipeId)) {
			progress = 0;
			duration = 0;
			recipeId = recipe.id;
			setChanged();
		}
		List<ItemStack> results = new ArrayList<>();
		for (ProcessingResult written : recipe.results) {
			ItemStack stack = written.stack(registries());
			if (stack.isEmpty()) return false;
			results.add(stack);
		}
		// Room is needed for every result, chance or not: otherwise a byproduct would be lost on exactly
		// the crafts that roll it.
		int[] targets = plan(results, settings.layout());
		if (targets == null) {
			return false;
		}

		if (settings.usesFuel()) {
			if (fuel == 0) {
				int fuelSlot = settings.layout().fuelSlot();
				var source = fuelFor(getItem(fuelSlot));
				if (source == null) {
					return false;
				}
				// A remainder must fit in this same slot; never discard a stacked bucket or bottle.
				ItemStack remainder = source.remainder == null ? ItemStack.EMPTY : source.remainder.stack(registries());
				if (source.remainder != null && (getItem(fuelSlot).getCount() != 1 || remainder.isEmpty())) {
					return false;
				}
				getItem(fuelSlot).shrink(1);
				if (!remainder.isEmpty()) {
					getItems().set(fuelSlot, remainder);
				}
				var context = level instanceof ServerLevel server ? getLootContext(server) : null;
				fuel = fuelDuration = context == null || source.ticks == null ? 1600
						: Math.clamp(source.ticks.get(context, 1600), 1, 32000);
				// Kept for as long as this fuel burns, the way a furnace's fuel sets how fast it cooks; a
				// craft reads it when it starts.
				fuelSpeed = context == null || source.speedMultiplier == null ? 1
						: source.speedMultiplier.get(context, 1);
			}
			fuel--;
		}
		// Sampled once when a craft starts — after the fuel that powers its first tick is lit, so that
		// fuel's multiplier counts — and kept for the whole craft, so no craft speeds up part-way.
		if (duration <= 0 && level instanceof ServerLevel server) {
			duration = rollDuration(server, recipe, settings);
		}
		if (++progress >= duration) {
			for (int i = 0; i < recipe.inputs.size(); i++) {
				getItem(i).shrink(recipe.inputs.get(i).count);
			}
			for (int i = 0; i < results.size(); i++) {
				float chance = recipe.results.get(i).chance();
				if (chance < 1 && level.getRandom().nextFloat() >= chance) continue;
				ItemStack output = getItem(targets[i]);
				if (output.isEmpty()) {
					getItems().set(targets[i], results.get(i));
				} else {
					output.grow(results.get(i).getCount());
				}
			}
			progress = 0;
			// The next craft rolls its own length.
			duration = 0;
			experience += recipe.experience;
			if (level instanceof ServerLevel server) {
				WorldEventManager.onProcessing(server, worldPosition,
						BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock()), recipe.id);
			}
			playSound(settings.finishedSound, 1.0F);
		}
		setChanged();
		return true;
	}

	/**
	 * Which output slot each result goes to: onto a stack of the same item with room for all of it, and
	 * otherwise into an empty slot. Worked out on copies, so nothing moves unless every result fits.
	 *
	 * <p>A result the craft does not roll just leaves its planned room unused, and every slot the plan
	 * names holds either nothing or that same item — so the results that are rolled always fit.
	 *
	 * @return the slot for each result, or null when they do not all fit
	 */
	private int[] plan(List<ItemStack> results, ProcessingSettings.Layout layout) {
		ItemStack[] outputs = new ItemStack[layout.outputs()];
		for (int i = 0; i < outputs.length; i++) outputs[i] = getItem(layout.firstOutput() + i).copy();
		int[] targets = new int[results.size()];
		for (int r = 0; r < results.size(); r++) {
			ItemStack result = results.get(r);
			int target = -1;
			for (int i = 0; i < outputs.length && target < 0; i++) {
				if (!outputs[i].isEmpty() && ItemStack.isSameItemSameComponents(outputs[i], result)
						&& outputs[i].getCount() + result.getCount() <= Math.min(64, outputs[i].getMaxStackSize())) {
					target = i;
				}
			}
			for (int i = 0; i < outputs.length && target < 0; i++) {
				if (outputs[i].isEmpty()) target = i;
			}
			if (target < 0) return null;
			if (outputs[target].isEmpty()) {
				outputs[target] = result.copy();
			} else {
				outputs[target].grow(result.getCount());
			}
			targets[r] = layout.firstOutput() + target;
		}
		return targets;
	}

	/**
	 * A station that cannot work unwinds its progress, so a nearly-finished input cannot be carried to a
	 * second station to skip the wait. {@code keep_progress} opts out for stations meant to be paused.
	 */
	private void idle() {
		if (progress > 0 && !processing().keepProgress) {
			progress = Math.max(0, progress - 2);
			setChanged();
			return;
		}
		if (progress == 0) resetProgress();
	}

	/** Drives the block's {@code lit} state, when the pack declared one, the way a furnace does. */
	private void setLit(boolean lit) {
		BlockState state = getBlockState();
		if (level == null || !state.hasProperty(BlockStateProperties.LIT)
				|| state.getValue(BlockStateProperties.LIT) == lit) {
			return;
		}
		level.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, lit),
				net.minecraft.world.level.block.Block.UPDATE_ALL);
	}

	private void ambience(ProcessingSettings settings) {
		if (!(level instanceof ServerLevel server)) return;
		if (settings.workingSound != null && server.getGameTime() % settings.soundInterval == 0) {
			playSound(settings.workingSound, 0.7F);
		}
		// Sparse on purpose: a station ticks every tick, and one particle per tick reads as a fire.
		if (settings.workingParticle != null && server.getRandom().nextInt(4) == 0
				&& BuiltInRegistries.PARTICLE_TYPE.getValue(settings.workingParticle) instanceof ParticleOptions particle) {
			server.sendParticles(particle, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05,
					worldPosition.getZ() + 0.5, 1, 0.15, 0.05, 0.15, 0.01);
		}
	}

	private void playSound(Identifier sound, float volume) {
		if (sound == null || level == null) return;
		SoundEvent event = ContentUtils.getSoundEvent(sound);
		if (event != null) level.playSound(null, worldPosition, event, SoundSource.BLOCKS, volume, 1.0F);
	}

	/**
	 * Hands over everything the station has stored since the last collection. Called when the output slot
	 * is taken from, which is the moment a furnace hands over its own experience.
	 */
	public void awardExperience(Player player) {
		if (!(level instanceof ServerLevel server) || experience <= 0) return;
		int whole = Mth.floor(experience);
		// Keep the fraction: a recipe worth 0.2 experience must still pay out over five crafts.
		if (server.getRandom().nextFloat() < experience - whole) whole++;
		experience = 0;
		setChanged();
		if (whole > 0) ExperienceOrb.award(server, player.position(), whole);
	}

	@Override
	public int comparatorOutput() {
		ProcessingSettings settings = processing();
		return switch (settings.comparator) {
			case OUTPUT -> {
				// How full the outputs are together, the way a comparator reads a chest.
				ProcessingSettings.Layout layout = settings.layout();
				float fullness = 0;
				boolean any = false;
				for (int slot = layout.firstOutput(); slot < layout.slotCount(); slot++) {
					ItemStack output = getItem(slot);
					if (output.isEmpty()) continue;
					any = true;
					fullness += output.getCount() / (float) Math.max(1, Math.min(64, output.getMaxStackSize()));
				}
				yield any ? Math.clamp((int) (fullness * 15 / layout.outputs()), 1, 15) : 0;
			}
			case FUEL -> fuelDuration <= 0 ? 0 : (int) Math.clamp(fuel * 15L / fuelDuration, 0L, 15L);
			default -> duration <= 0 ? 0 : (int) Math.clamp(progress * 15L / duration, 0L, 15L);
		};
	}

	private void resetProgress() {
		if (progress != 0 || !recipeId.isEmpty()) {
			progress = 0;
			duration = 0;
			recipeId = "";
			setChanged();
		}
	}
}
