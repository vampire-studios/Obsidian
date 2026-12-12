package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.network.ProcessingGuiPayload;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * A bench, which makes nothing until the player takes it: its result slot shows what the picked recipe
 * would make, and taking that is what spends the material.
 *
 * <p>The preview is held here rather than in the block. A stack sitting in the station would be
 * savable, droppable on break and reachable by a hopper — all of it free. It exists on both sides,
 * because a client that works the preview out for itself never waits for the server to answer a craft.
 */
public class ProcessingBenchMenu extends ProcessingMenu {

	/**
	 * The unpaid preview, held by the menu and nowhere else. Created by {@link #machineSlot}, which runs
	 * while the menu is still being built — so it has no initializer, which would run afterwards and
	 * replace the container the slot was given.
	 */
	private Container result;

	public ProcessingBenchMenu(MenuType<?> menuType, int id, Inventory inventory, Container container,
	                           ContainerData data, ProcessingSettings.Layout layout, ScreenStyle gui) {
		super(menuType, id, inventory, container, data, layout, gui);
	}

	/** The client's half, built from what the bench sent with the open-screen packet. */
	public static ProcessingBenchMenu client(int id, Inventory inventory, ProcessingGuiPayload payload) {
		ProcessingSettings.Layout layout = payload.layout();
		ProcessingBenchMenu menu = new ProcessingBenchMenu(OMenus.PROCESSING_BENCH, id, inventory,
				new SimpleContainer(layout.slotCount()), data(), layout, payload.gui(true));
		menu.apply(payload);
		menu.refreshResult();
		return menu;
	}

	/**
	 * The result slot: it shows what the picked recipe would make, and taking it is what pays for it.
	 * Nothing can be put in, and a craft leaves whole — half of one is not something to charge for.
	 */
	@Override
	protected Slot machineSlot(int index, ScreenStyle.Position at) {
		if (!layout().isOutput(index)) return super.machineSlot(index, at);
		if (result == null) result = new SimpleContainer(1);
		return new Slot(result, 0, at.x, at.y, Slot.Section.RESULT) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return false;
			}

			@Override
			public boolean mayPickup(Player player) {
				return !preview().isEmpty();
			}

			@Override
			public @NonNull ItemStack remove(int count) {
				return super.remove(getItem().getCount());
			}

			@Override
			public void onTake(Player player, ItemStack stack) {
				// The menu's container, not this slot's own: inside the slot a bare "container" is the preview
				// holder, which is never the station — so the server took the client's branch and charged nothing.
				Container menuContainer = ProcessingBenchMenu.this.container;
				if (menuContainer instanceof ProcessingBlockEntity station) {
					// mayPickup asked the same question a moment ago, so this only fails if the two ever drift
					// apart — and then the player must not walk off with a result nobody paid for. The stack taken
					// is the one already on the cursor or on its way to the inventory, so emptying it takes it back.
					if (!station.payForCraft(player)) stack.setCount(0);
				} else {
					// The client charges its own copy rather than waiting to be told what it already
					// knows, the way the stonecutter's menu takes from its own input slot. The server's
					// update follows and corrects it if they ever disagree.
					spendLocally();
				}
				super.onTake(player, stack);
				// What is left affordable has changed, so the preview is rebuilt before the player sees it.
				refreshResult();
			}
		};
	}

	/**
	 * Shift-clicking the result takes a whole craft or nothing. The general rule moves as much as fits, which on a
	 * nearly full inventory would hand over part of a craft, charge for all of it, and leave the rest in the preview
	 * to be thrown away when it is rebuilt.
	 *
	 * <p>The craft is paid for first and moved after, so a result that turns out not to be paid for is never in
	 * the inventory. Returning the craft keeps vanilla's shift-click repeating while the next one is the same item,
	 * the way a stonecutter's does, until the inventory has no room for a whole one.
	 */
	@Override
	public @NonNull ItemStack quickMoveStack(Player player, int index) {
		if (!layout().isOutput(index)) return super.quickMoveStack(player, index);
		Slot slot = slots.get(index);
		if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;

		ItemStack taken = slot.getItem().copy();
		if (!fitsInInventory(taken)) return ItemStack.EMPTY;
		ItemStack original = taken.copy();
		// Pays (or, on the client, spends its own copy), rebuilds the preview, and empties "taken" if unpaid.
		slot.onTake(player, taken);
		if (taken.isEmpty()) return ItemStack.EMPTY;
		moveItemStackTo(taken, layout().slotCount(), slots.size(), true);
		return original;
	}

	/** Whether the player's inventory slots of this menu have room for all of {@code stack} at once. */
	private boolean fitsInInventory(ItemStack stack) {
		int room = 0;
		for (int index = layout().slotCount(); index < slots.size(); index++) {
			Slot target = slots.get(index);
			ItemStack held = target.getItem();
			int limit = Math.min(target.getMaxStackSize(stack), stack.getMaxStackSize());
			if (held.isEmpty()) {
				room += limit;
			} else if (ItemStack.isSameItemSameComponents(held, stack)) {
				room += Math.max(0, limit - held.getCount());
			}
			if (room >= stack.getCount()) return true;
		}
		return false;
	}

	/** Keeps the preview in step with what the bench is pointed at and what its inputs can cover. */
	@Override
	protected void refreshResult() {
		// Called while the menu is still being built, before the result slot exists.
		if (result == null) return;
		ItemStack preview = preview();
		if (!ItemStack.matches(result.getItem(0), preview)) {
			result.setItem(0, preview);
		}
	}

	/** Every tick the server sends the menu on, which is the moment to refresh what the bench offers. */
	@Override
	public void broadcastChanges() {
		refreshResult();
		super.broadcastChanges();
	}

	/**
	 * What the bench would hand over right now. The station knows this from its own recipes; the client
	 * works out the same answer from the choices it was sent, so it never has to wait to be told.
	 */
	private ItemStack preview() {
		if (container instanceof ProcessingBlockEntity station) return station.preview();
		ProcessingGuiPayload.Choice picked = pickedChoice();
		if (picked == null || picked.result().isEmpty()) return ItemStack.EMPTY;
		for (int slot = 0; slot < picked.inputs().size(); slot++) {
			if (!picked.inputs().get(slot).satisfiedBy(container.getItem(slot))) return ItemStack.EMPTY;
		}
		return picked.result().copy();
	}

	/** The choice the station says is picked, or null when nothing is. */
	private ProcessingGuiPayload.Choice pickedChoice() {
		int picked = selected();
		for (ProcessingGuiPayload.Choice choice : choices()) {
			if (choice.index() == picked) return choice;
		}
		return null;
	}

	/** The client's own copy of the craft's cost, so its inputs drop the moment the result is taken. */
	private void spendLocally() {
		ProcessingGuiPayload.Choice picked = pickedChoice();
		if (picked == null) return;
		for (int slot = 0; slot < picked.inputs().size() && slot < inputSlots(); slot++) {
			container.getItem(slot).shrink(picked.inputs().get(slot).count());
		}
	}
}
