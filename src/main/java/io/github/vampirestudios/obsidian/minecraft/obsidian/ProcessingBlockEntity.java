package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.addon_modules.ContentUtils;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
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

/** A station that turns its ordered inputs into an output over time, optionally burning fuel to do it. */
public class ProcessingBlockEntity extends SlottedBlockEntity {

	private int progress;
	private int duration;
	private int fuel;
	private int fuelDuration;
	private float experience;
	private String recipeId = "";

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
				case 4 -> processing().usesFuel() ? 1 : 0;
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

	public ProcessingSettings processing() {
		return definition.behaviour.processing;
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
		return new ProcessingMenu(OMenus.forProcessing(processing()), id, inventory, this, data, processing().gui);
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
		experience = Math.clamp(input.getFloatOr("Experience", 0), 0, 1_000_000);
		recipeId = input.getStringOr("Recipe", "");
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("Progress", progress);
		output.putInt("Fuel", fuel);
		output.putInt("FuelDuration", fuelDuration);
		output.putFloat("Experience", experience);
		output.putString("Recipe", recipeId);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		ProcessingSettings settings = processing();
		if (slot < 0 || slot >= getContainerSize() || slot == settings.outputSlot()) {
			return false;
		}
		if (settings.usesFuel() && slot == settings.fuelSlot()) {
			return fuelFor(stack) != null;
		}
		if (slot >= settings.inputSlots()) {
			return false;
		}
		return settings.recipes.stream().anyMatch(recipe -> recipe.inputs.size() > slot && recipe.inputs.get(slot).matches(stack));
	}

	@Override
	public int[] getSlotsForFace(Direction face) {
		ProcessingSettings settings = processing();
		var ports = settings.automation;
		if (!ports.enabled) return new int[0];
		Direction front = getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
				? getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
		ProcessingSettings.Port port = face == Direction.UP ? ports.top : face == Direction.DOWN ? ports.bottom
				: face == front ? ports.front : face == front.getOpposite() ? ports.back
				: face == front.getCounterClockWise() ? ports.left : ports.right;
		if (port != ProcessingSettings.Port.DEFAULT) {
			return switch (port) {
				case INPUTS -> java.util.stream.IntStream.range(0, settings.inputSlots()).toArray();
				case INPUT_1 -> new int[]{0};
				case INPUT_2 -> new int[]{1};
				case FUEL -> new int[]{settings.fuelSlot()};
				case OUTPUT -> new int[]{settings.outputSlot()};
				default -> new int[0];
			};
		}
		int[] inputSlots = new int[settings.inputSlots()];
		for (int index = 0; index < inputSlots.length; index++) {
			inputSlots[index] = index;
		}
		if (face == Direction.UP) {
			return inputSlots;
		}
		if (face == Direction.DOWN) {
			return settings.usesFuel()
					? new int[]{settings.outputSlot(), settings.fuelSlot()}
					: new int[]{settings.outputSlot()};
		}
		return settings.usesFuel() ? new int[]{settings.fuelSlot()} : inputSlots;
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
		ProcessingSettings settings = processing();
		return exposed(slot, face) && (slot == settings.outputSlot()
				|| (settings.usesFuel() && slot == settings.fuelSlot() && fuelFor(stack) == null));
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
		return exposed(slot, face) && canPlaceItem(slot, stack);
	}

	private boolean exposed(int slot, Direction face) {
		return java.util.Arrays.stream(getSlotsForFace(face)).anyMatch(value -> value == slot);
	}

	private ProcessingSettings.Fuel fuelFor(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		return processing().fuels.stream()
				.filter(fuel -> fuel.item.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())))
				.findFirst()
				.orElse(null);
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
	private boolean advance() {
		ProcessingSettings settings = processing();
		var recipe = settings.recipes.stream().filter(this::matches).findFirst().orElse(null);
		if (recipe == null) {
			return false;
		}
		if (!recipe.id.equals(recipeId)) {
			progress = 0;
			recipeId = recipe.id;
			setChanged();
		}
		duration = Math.max(1, (recipe.ticks + settings.speed() - 1) / settings.speed());
		ItemStack result = recipe.output.stack();
		int outputSlot = settings.outputSlot();
		ItemStack output = getItem(outputSlot);
		boolean blocked = !output.isEmpty() && (!ItemStack.isSameItemSameComponents(output, result)
				|| output.getCount() + result.getCount() > Math.min(64, output.getMaxStackSize()));
		if (result.isEmpty() || blocked) {
			return false;
		}

		if (settings.usesFuel()) {
			if (fuel == 0) {
				int fuelSlot = settings.fuelSlot();
				var source = fuelFor(getItem(fuelSlot));
				if (source == null) {
					return false;
				}
				// A remainder must fit in this same slot; never discard a stacked bucket or bottle.
				if (source.remainder != null
						&& (getItem(fuelSlot).getCount() != 1
						|| !BuiltInRegistries.ITEM.containsKey(source.remainder))) {
					return false;
				}
				getItem(fuelSlot).shrink(1);
				if (source.remainder != null) {
					getItems().set(fuelSlot, new ItemStack(BuiltInRegistries.ITEM.getValue(source.remainder)));
				}
				fuel = fuelDuration = source.ticks;
			}
			fuel--;
		}
		if (++progress >= duration) {
			for (int i = 0; i < recipe.inputs.size(); i++) {
				getItem(i).shrink(recipe.inputs.get(i).count);
			}
			if (output.isEmpty()) {
				getItems().set(outputSlot, result);
			} else {
				output.grow(result.getCount());
			}
			progress = 0;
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
				ItemStack output = getItem(settings.outputSlot());
				yield output.isEmpty() ? 0
						: Math.max(1, output.getCount() * 15 / Math.max(1, output.getMaxStackSize()));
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
