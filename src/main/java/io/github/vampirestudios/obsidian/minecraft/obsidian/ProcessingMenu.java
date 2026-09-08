package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** A typed processing menu whose machine slots mirror the station profile. */
public class ProcessingMenu extends AbstractContainerMenu {

	private static final ProcessingSettings.Gui DEFAULT_GUI = new ProcessingSettings.Gui();

	private final Container container;
	private final ContainerData data;
	private final ProcessingSettings.Gui gui;

	public ProcessingMenu(MenuType<ProcessingMenu> menuType, int id, Inventory inventory, Container container,
	                      ContainerData data, ProcessingSettings.@Nullable Gui gui) {
		super(menuType, id);
		checkContainerSize(container, 2);
		checkContainerDataCount(data, 5);
		this.container = container;
		this.data = data;
		this.gui = gui == null ? DEFAULT_GUI : gui;
		int machineSlots = container.getContainerSize();
		int outputSlot = machineSlots - 1;
		List<ProcessingSettings.Gui.Position> positions = positions(machineSlots, data.get(4) != 0, this.gui);
		for (int i = 0; i < machineSlots; i++) {
			final int index = i;
			ProcessingSettings.Gui.Position at = positions.get(index);
			addSlot(new Slot(container, i, at.x, at.y) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return index != outputSlot && container.canPlaceItem(index, stack);
				}

				@Override
				public void onTake(Player player, ItemStack stack) {
					// Collecting the output is when a furnace hands over what it stored, so it is here too.
					if (index == outputSlot && container instanceof ProcessingBlockEntity station) {
						station.awardExperience(player);
					}
					super.onTake(player, stack);
				}
			});
		}
		for (int row = 0; row < 3; row++)
			for (int col = 0; col < 9; col++)
				addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
		for (int col = 0; col < 9; col++)
			addSlot(new Slot(inventory, col, 8 + col * 18, 142));
		addDataSlots(data);
	}

	public static ProcessingMenu single(int id, Inventory inventory) {
		return new ProcessingMenu(OMenus.PROCESSING_SINGLE, id, inventory, new SimpleContainer(2), data(false), received());
	}

	public static ProcessingMenu dual(int id, Inventory inventory) {
		return new ProcessingMenu(OMenus.PROCESSING_DUAL, id, inventory, new SimpleContainer(3), data(false), received());
	}

	public static ProcessingMenu fuel(int id, Inventory inventory) {
		return new ProcessingMenu(OMenus.PROCESSING_FUEL, id, inventory, new SimpleContainer(3), data(true), received());
	}

	public static ProcessingMenu fuelDual(int id, Inventory inventory) {
		return new ProcessingMenu(OMenus.PROCESSING_FUEL_DUAL, id, inventory, new SimpleContainer(4), data(true), received());
	}

	/**
	 * Where the client hands over the settings the server sent for the menu about to be built. Left as a
	 * hook rather than a direct call so that this class, which both sides load, names nothing client-only.
	 */
	private static Supplier<ProcessingSettings.Gui> incoming = () -> null;

	public static void onIncomingGui(Supplier<ProcessingSettings.Gui> supplier) {
		incoming = supplier;
	}

	private static ProcessingSettings.@Nullable Gui received() {
		return incoming.get();
	}

	private static ContainerData data(boolean usesFuel) {
		SimpleContainerData data = new SimpleContainerData(5);
		data.set(4, usesFuel ? 1 : 0);
		return data;
	}

	/**
	 * Where the machine slots sit: what the station asked for when it fits, and the default arrangement
	 * otherwise — a station whose settings never arrived still has a usable screen.
	 */
	private static List<ProcessingSettings.Gui.Position> positions(int machineSlots, boolean usesFuel,
	                                                               ProcessingSettings.Gui gui) {
		if (gui.slots != null && gui.slots.size() == machineSlots && !gui.slots.contains(null)) {
			return List.copyOf(gui.slots);
		}
		List<ProcessingSettings.Gui.Position> positions = new ArrayList<>();
		int output = machineSlots - 1;
		int fuel = usesFuel ? output - 1 : -1;
		for (int index = 0; index < machineSlots; index++) {
			if (index == output) {
				positions.add(new ProcessingSettings.Gui.Position(124, 30));
			} else if (index == fuel) {
				// Under the first input, the way every vanilla fuelled station places its burner slot.
				positions.add(new ProcessingSettings.Gui.Position(38, 56));
			} else {
				positions.add(new ProcessingSettings.Gui.Position(38 + index * 22, 30));
			}
		}
		return positions;
	}

	/** The appearance this station asked for. */
	public ProcessingSettings.Gui gui() {
		return gui;
	}

	public int progress() {
		return data.get(0);
	}

	public int duration() {
		return data.get(1);
	}

	public int fuel() {
		return data.get(2);
	}

	public int fuelDuration() {
		return data.get(3);
	}

	public boolean usesFuel() {
		return data.get(4) != 0;
	}

	@Override
	public boolean stillValid(Player player) {
		return container.stillValid(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		if (index < 0 || index >= slots.size()) {
			return ItemStack.EMPTY;
		}
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack moving = slot.getItem();
		ItemStack original = moving.copy();
		int machineSlotCount = container.getContainerSize();
		if (index < machineSlotCount) {
			if (!moveItemStackTo(moving, machineSlotCount, slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else {
			boolean moved = false;
			// Input first: an ingredient which also burns should still be usable in the recipe.
			for (int target = 0; target < machineSlotCount - 1 && !moving.isEmpty(); target++) {
				if (slots.get(target).mayPlace(moving)) {
					moved |= moveItemStackTo(moving, target, target + 1, false);
				}
			}
			if (!moved) {
				return ItemStack.EMPTY;
			}
		}
		if (moving.isEmpty()) {
			slot.set(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (moving.getCount() == original.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, moving);
		return original;
	}
}
