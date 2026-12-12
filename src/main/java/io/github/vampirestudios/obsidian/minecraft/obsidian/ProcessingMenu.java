package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.network.ProcessingGuiPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What a station's screen and a bench's screen have in common: the machine slots in the arrangement the
 * pack asked for, the player's inventory under them, and the picking of a recipe.
 *
 * <p>The two are separate menus rather than one with a flag, because their result slots are different
 * things — a station's is a slot of the block holding items it has made, a bench's is a preview of a
 * craft nobody has paid for. See {@link ProcessingStationMenu} and {@link ProcessingBenchMenu}.
 */
public abstract class ProcessingMenu extends RecipeBookMenu {

	/** Menu data index carrying the picked recipe, -1 when none is picked. */
	protected static final int SELECTED_DATA = 4;
	private static final int DATA_COUNT = 5;

	protected final Container container;
	protected final ContainerData data;
	private final ProcessingSettings.Layout layout;
	private final ScreenStyle gui;
	private Identifier stationId;
	private List<Identifier> fuels = List.of();
	private boolean selection;
	private List<ProcessingGuiPayload.Choice> choices = List.of();
	/** What the screen wants told when the inputs change. Does nothing until a screen asks for it. */
	private Runnable updateListener = () -> {};

	/**
	 * @param layout the station's slots, which both sides must agree on exactly
	 * @param gui    the station's screen with every default filled in — see {@link ProcessingSettings#resolvedGui}
	 */
	protected ProcessingMenu(MenuType<?> menuType, int id, Inventory inventory, Container container,
	                         ContainerData data, ProcessingSettings.Layout layout, ScreenStyle gui) {
		super(menuType, id);
		checkContainerSize(container, layout.slotCount());
		checkContainerDataCount(data, DATA_COUNT);
		this.container = container;
		this.data = data;
		this.layout = layout;
		this.gui = gui;
		if (container instanceof ProcessingBlockEntity station) {
			stationId = BuiltInRegistries.BLOCK.getKey(station.getBlockState().getBlock());
			fuels = station.processing().fuelItems();
			selection = station.processing().picks();
		}

		List<ScreenStyle.Position> positions = gui.slots != null && gui.slots.size() == layout.slotCount()
				&& !gui.slots.contains(null) ? gui.slots : ProcessingSettings.defaultStyle(layout, selection, false).slots;
		for (int index = 0; index < layout.slotCount(); index++) {
			addSlot(machineSlot(index, positions.get(index)));
		}
		// Where vanilla puts them on a 176x166 panel, unless the screen is a different size or says otherwise.
		ScreenStyle.Position inventoryStart = gui.inventoryStart(gui.height(ScreenStyle.HEIGHT));
		for (int row = 0; row < 3; row++)
			for (int col = 0; col < 9; col++)
				addSlot(new Slot(inventory, col + row * 9 + 9, inventoryStart.x + col * 18, inventoryStart.y + row * 18, Slot.Section.INVENTORY));
		for (int col = 0; col < 9; col++)
			addSlot(new Slot(inventory, col, inventoryStart.x + col * 18, inventoryStart.y + 58, Slot.Section.HOTBAR));
		addDataSlots(data);
	}

	/**
	 * One machine slot. Overridden to give a menu a result slot of its own kind.
	 *
	 * <p>Called while this menu is still being built, so an override may read {@link #layout()} but must
	 * not lean on its own fields yet — the slot's own methods run later, by which time it can.
	 */
	protected Slot machineSlot(int index, ScreenStyle.Position at) {
		return new Slot(container, index, at.x, at.y, layout.section(index)) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return !layout.isOutput(index) && container.canPlaceItem(index, stack);
			}
		};
	}

	/** Nothing by default; a menu whose result is worked out rather than stored refreshes it here. */
	protected void refreshResult() {
	}

	/** Takes what a station told the client about itself: its name, its fuels, and its recipes. */
	protected void apply(@Nullable ProcessingGuiPayload payload) {
		if (payload == null) return;
		stationId = payload.station();
		fuels = payload.fuels();
		selection = payload.selection();
		choices = payload.choices();
	}

	protected static ContainerData data() {
		SimpleContainerData data = new SimpleContainerData(DATA_COUNT);
		// Nothing picked until the station says otherwise, so no button starts out highlighted.
		data.set(SELECTED_DATA, -1);
		return data;
	}

	public Identifier stationId() {
		return stationId;
	}

	public List<Identifier> fuels() {
		return fuels;
	}

	public ProcessingSettings.Layout layout() {
		return layout;
	}

	public boolean usesFuel() {
		return layout.fuel();
	}

	public int inputSlots() {
		return layout.inputs();
	}

	/** The first output slot — the only one on a bench, and the one the recipe book shows a result in. */
	public Slot resultSlot() {
		return slots.get(layout.firstOutput());
	}

	/** The appearance this station asked for. */
	public ScreenStyle gui() {
		return gui;
	}

	/** Whether this station's recipes are the player's to pick between. */
	public boolean selection() {
		return selection;
	}

	/** Every recipe the station can be asked for, in the order their indices refer to. */
	public List<ProcessingGuiPayload.Choice> choices() {
		return choices;
	}

	/** The picked recipe's index, or -1 when the station is waiting to be told. */
	public int selected() {
		return data.get(SELECTED_DATA);
	}

	@Override
	public @NonNull RecipeBookType getRecipeBookType() {
		return ProcessingRecipes.BOOK;
	}

	@Override
	public void fillCraftSlotsStackedContents(StackedItemContents contents) {
		for (int slot = 0; slot < inputSlots(); slot++) contents.accountSimpleStack(container.getItem(slot));
	}

	@Override
	public @NonNull PostPlaceAction handlePlacement(boolean useMaxItems, boolean allowDroppingItemsToClear,
	                                                RecipeHolder<?> holder, ServerLevel level, Inventory inventory) {
		if (!(container instanceof ProcessingBlockEntity station) || !stillValid(inventory.player)
				|| !(holder.value() instanceof ProcessingRecipe recipe) || !recipe.belongsTo(station.getBlockState().getBlock()))
			return PostPlaceAction.NOTHING;
		// Only a recipe the station actually offers can be placed: one that names it but does not fit it is not.
		var actual = station.stationRecipes().stream().filter(entry -> entry == recipe.recipe()).findFirst();
		if (actual.isEmpty()) return PostPlaceAction.NOTHING;
		boolean placed = ProcessingRecipePlacement.place(inventory, slots.subList(0, inputSlots()), actual.get(), useMaxItems);
		if (placed) {
			container.setChanged();
			broadcastChanges();
		}
		return placed ? PostPlaceAction.NOTHING : PostPlaceAction.PLACE_GHOST_RECIPE;
	}

	/**
	 * Called when the material in the input slots changes, which is what a screen showing per-material
	 * choices needs to know. The server sends slot contents through {@link #setItem}, so hooking that is
	 * how the client hears about it the moment it happens rather than a frame later.
	 */
	public void registerUpdateListener(Runnable listener) {
		this.updateListener = listener;
	}

	@Override
	public void setItem(int slot, int stateId, @NonNull ItemStack stack) {
		super.setItem(slot, stateId, stack);
		if (slot < inputSlots()) {
			refreshResult();
			updateListener.run();
		}
	}

	@Override
	public void initializeContents(int stateId, @NonNull List<ItemStack> items, @NonNull ItemStack carried) {
		super.initializeContents(stateId, items, carried);
		refreshResult();
		updateListener.run();
	}

	@Override
	public void slotsChanged(@NonNull Container container) {
		super.slotsChanged(container);
		refreshResult();
		updateListener.run();
	}

	/** The picked recipe reaches the client as menu data, and it changes what a bench would hand over. */
	@Override
	public void setData(int id, int value) {
		super.setData(id, value);
		if (id == SELECTED_DATA) refreshResult();
	}

	/**
	 * A pick from the screen. The index is the player's word for which recipe they want, so it is checked
	 * against the station's own list rather than trusted.
	 */
	@Override
	public boolean clickMenuButton(Player player, int id) {
		if (!selection) return false;
		if (container instanceof ProcessingBlockEntity station) {
			if (!station.processing().picks() || !stillValid(player)) return false;
			station.select(id);
			broadcastChanges();
			return true;
		}
		// The client picks for itself so the highlight and the preview change under the cursor rather
		// than a round trip later, exactly as the stonecutter's menu does. The station's own answer
		// follows through the menu data and overrides this if they disagree.
		if (id < -1 || id >= choices.size()) return false;
		data.set(SELECTED_DATA, id);
		refreshResult();
		return true;
	}

	@Override
	public boolean stillValid(Player player) {
		return container.stillValid(player);
	}

	@Override
	public @NonNull ItemStack quickMoveStack(Player player, int index) {
		if (index < 0 || index >= slots.size()) {
			return ItemStack.EMPTY;
		}
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack moving = slot.getItem();
		ItemStack original = moving.copy();
		int machineSlotCount = layout.slotCount();
		if (index < machineSlotCount) {
			if (!moveItemStackTo(moving, machineSlotCount, slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else {
			boolean moved = false;
			// Input first: an ingredient which also burns should still be usable in the recipe.
			for (int target = 0; target < layout.firstOutput() && !moving.isEmpty(); target++) {
				if (slots.get(target).mayPlace(moving)) {
					moved |= moveItemStackTo(moving, target, target + 1, false);
				}
			}
			if (!moved) {
				int hotbar = machineSlotCount + 27;
				if (index < hotbar ? !moveItemStackTo(moving, hotbar, slots.size(), false)
						: !moveItemStackTo(moving, machineSlotCount, hotbar, false)) return ItemStack.EMPTY;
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
