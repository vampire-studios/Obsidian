package io.github.vampirestudios.obsidian.minecraft.menu;

import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One saved menu store, held by {@link MenuStorageData}. Every menu opened on the same store is given this same
 * container, so two players looking into a shared stash see each other's changes the way they would at a chest.
 *
 * <p>It only ever grows. A menu with more slots than the store has extends it, and one with fewer shows just the
 * slots it has — the rest stay saved, so shrinking a pack's screen never deletes what players kept in it, and a store
 * never shrinks out from under a menu someone else has open.
 */
public final class StoredContainer implements Container {

	private final List<ItemStack> items;
	private final Runnable onChange;

	StoredContainer(List<ItemStack> items, Runnable onChange) {
		this.items = new ArrayList<>(items);
		this.onChange = onChange;
	}

	/** Makes room for a menu of this many slots. */
	void ensureSize(int size) {
		while (items.size() < size) items.add(ItemStack.EMPTY);
	}

	/** What the store holds, slot by slot, for writing it into the save. */
	List<ItemStack> items() {
		return items;
	}

	@Override
	public int getContainerSize() {
		return items.size();
	}

	@Override
	public boolean isEmpty() {
		for (ItemStack stack : items) {
			if (!stack.isEmpty()) return false;
		}
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return slot >= 0 && slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
		if (!removed.isEmpty()) setChanged();
		return removed;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		ItemStack removed = ContainerHelper.takeItem(items, slot);
		if (!removed.isEmpty()) setChanged();
		return removed;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		if (slot < 0 || slot >= items.size()) return;
		items.set(slot, stack);
		stack.limitSize(getMaxStackSize(stack));
		setChanged();
	}

	/** Marks the save dirty; the contents are read out of this container when the world is next saved. */
	@Override
	public void setChanged() {
		onChange.run();
	}

	/** A store is opened by an item, an action or a command rather than a block, so there is nothing to walk away from. */
	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		items.replaceAll(stack -> ItemStack.EMPTY);
		setChanged();
	}
}
