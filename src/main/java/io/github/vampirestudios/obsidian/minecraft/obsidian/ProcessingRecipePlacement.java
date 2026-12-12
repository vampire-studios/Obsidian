package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Plans on copies and commits once. A full inventory can never cause item loss or partial placement. */
final class ProcessingRecipePlacement {
	private ProcessingRecipePlacement() {
	}

	static boolean place(Inventory inventory, List<Slot> slots, ProcessingSettings.Recipe recipe, boolean maximum) {
		List<ItemStack> pool = new ArrayList<>();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) pool.add(inventory.getItem(i).copy());
		for (Slot slot : slots) pool.add(slot.getItem().copy());
		int batches = maximum ? 64 : 1;
		if (!maximum) {
			int present = Integer.MAX_VALUE;
			for (int i = 0; i < slots.size(); i++) {
				ItemStack stack = slots.get(i).getItem();
				if (i >= recipe.inputs.size()) {
					if (!stack.isEmpty()) present = 0;
				} else {
					var input = recipe.inputs.get(i);
					present = Math.min(present, input.matches(stack) ? stack.getCount() / input.count : 0);
				}
			}
			batches = Math.min(64, present + 1);
		}
		for (int amount = batches; amount >= 1; amount--) {
			Plan plan = choose(pool, slots, recipe.inputs, amount, new ArrayList<>());
			if (plan == null) continue;
			for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) inventory.setItem(i, plan.inventory.get(i));
			for (int i = 0; i < slots.size(); i++)
				slots.get(i).set(i < plan.inputs.size() ? plan.inputs.get(i) : ItemStack.EMPTY);
			inventory.setChanged();
			return true;
		}
		return false;
	}

	private static Plan choose(List<ItemStack> pool, List<Slot> slots, List<ProcessingSettings.Input> required,
	                           int batches, List<ItemStack> selected) {
		int index = selected.size();
		if (index == required.size()) {
			List<ItemStack> inventory = copy(pool.subList(0, Inventory.INVENTORY_SIZE));
			for (ItemStack leftover : pool.subList(Inventory.INVENTORY_SIZE, pool.size())) {
				ItemStack moving = leftover.copy();
				// Merge before taking empty slots, matching the normal inventory insertion policy.
				for (ItemStack target : inventory) {
					if (moving.isEmpty()) break;
					if (!ItemStack.isSameItemSameComponents(target, moving)) continue;
					int count = Math.min(moving.getCount(), Math.max(0, target.getMaxStackSize() - target.getCount()));
					target.grow(count);
					moving.shrink(count);
				}
				for (int i = 0; i < inventory.size() && !moving.isEmpty(); i++) {
					if (inventory.get(i).isEmpty())
						inventory.set(i, moving.split(Math.min(moving.getCount(), moving.getMaxStackSize())));
				}
				if (!moving.isEmpty()) return null;
			}
			return new Plan(inventory, List.copyOf(selected));
		}
		var input = required.get(index);
		int needed = input.count * batches;
		List<ItemStack> candidates = new ArrayList<>();
		for (ItemStack candidate : pool) {
			if (!Inventory.isUsableForCrafting(candidate) || !input.matches(candidate)
					|| !slots.get(index).mayPlace(candidate) || needed > slots.get(index).getMaxStackSize(candidate)
					|| candidates.stream().anyMatch(seen -> ItemStack.isSameItemSameComponents(seen, candidate)))
				continue;
			candidates.add(candidate);
		}
		for (ItemStack candidate : candidates) {
			int available = pool.stream().filter(stack -> ItemStack.isSameItemSameComponents(candidate, stack))
					.mapToInt(ItemStack::getCount).sum();
			if (available < needed) continue;
			List<ItemStack> remainder = copy(pool);
			int missing = needed;
			for (ItemStack stack : remainder) {
				if (missing == 0) break;
				if (!ItemStack.isSameItemSameComponents(candidate, stack)) continue;
				int take = Math.min(missing, stack.getCount());
				stack.shrink(take);
				missing -= take;
			}
			List<ItemStack> next = new ArrayList<>(selected);
			next.add(candidate.copyWithCount(needed));
			// Backtracking handles two inputs with overlapping item tags without stealing a required item.
			Plan plan = choose(remainder, slots, required, batches, next);
			if (plan != null) return plan;
		}
		return null;
	}

	private static List<ItemStack> copy(List<ItemStack> stacks) {
		return stacks.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
	}

	private record Plan(List<ItemStack> inventory, List<ItemStack> inputs) {
	}
}
