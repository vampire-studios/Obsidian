package io.github.vampirestudios.obsidian.minecraft;

import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.github.vampirestudios.obsidian.registry.OItemComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Bees;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.apache.commons.lang3.math.Fraction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class BundleContents implements TooltipComponent {
	public static final BundleContents EMPTY = new BundleContents(List.of());
	public static final Codec<BundleContents> CODEC = ItemStack.CODEC
			.listOf()
			.flatXmap(BundleContents::checkAndCreate, bundleContents -> DataResult.success(bundleContents.items));
	public static final StreamCodec<RegistryFriendlyByteBuf, BundleContents> STREAM_CODEC = ItemStack.STREAM_CODEC
			.apply(ByteBufCodecs.list())
			.map(BundleContents::new, bundleContents -> bundleContents.items);
	private static final Fraction BUNDLE_IN_BUNDLE_WEIGHT = Fraction.getFraction(1, 16);
	private static final int NO_STACK_INDEX = -1;
	public static final int NO_SELECTED_ITEM_INDEX = -1;
	final List<ItemStack> items;
	final Fraction weight;
	final int selectedItem;

	BundleContents(List<ItemStack> list, Fraction fraction, int i) {
		this.items = list;
		this.weight = fraction;
		this.selectedItem = i;
	}

	private static DataResult<BundleContents> checkAndCreate(List<ItemStack> list) {
		try {
			Fraction fraction = computeContentWeight(list);
			return DataResult.success(new BundleContents(list, fraction, -1));
		} catch (ArithmeticException var2) {
			return DataResult.error(() -> "Excessive total bundle weight");
		}
	}

	public BundleContents(List<ItemStack> list) {
		this(list, computeContentWeight(list), -1);
	}

	private static Fraction computeContentWeight(List<ItemStack> list) {
		Fraction fraction = Fraction.ZERO;

		for (ItemStack itemStack : list) {
			fraction = fraction.add(getWeight(itemStack).multiplyBy(Fraction.getFraction(itemStack.getCount(), 1)));
		}

		return fraction;
	}

	static Fraction getWeight(ItemStack itemStack) {
		BundleContents bundleContents = itemStack.get(OItemComponents.BUNDLE_CONTENTS);
		if (bundleContents != null) {
			StorageItemComponent nestedStorage = itemStack.getOrDefault(OItemComponents.STORAGE_ITEM, StorageItemComponent.DEFAULT);
			Fraction baseWeight = Fraction.getFraction(Math.max(0, nestedStorage.weightInStorageItem()), 64);
			return baseWeight.add(bundleContents.weight());
		}
		net.minecraft.world.item.component.BundleContents vanillaBundle = itemStack.get(DataComponents.BUNDLE_CONTENTS);
		if (vanillaBundle != null) {
			return BUNDLE_IN_BUNDLE_WEIGHT.add(vanillaBundle.weight().result().orElse(Fraction.ZERO));
		}
		List<BeehiveBlockEntity.Occupant> list = itemStack.getOrDefault(DataComponents.BEES, Bees.EMPTY).bees();
		return !list.isEmpty() ? Fraction.ONE : Fraction.getFraction(1, itemStack.getMaxStackSize());
	}

	public static boolean canItemBeInBundle(ItemStack itemStack) {
		return canItemBeInBundle(itemStack, StorageItemComponent.DEFAULT);
	}

	public static boolean canItemBeInBundle(ItemStack itemStack, StorageItemComponent storage) {
		if (itemStack.isEmpty() || !itemStack.getItem().canFitInsideContainerItems()) {
			return false;
		}
		if (storage == null) return true;

		if (!storage.allowNestedStorageItem()
				&& (itemStack.has(OItemComponents.BUNDLE_CONTENTS)
				|| itemStack.has(DataComponents.BUNDLE_CONTENTS)
				|| itemStack.has(OItemComponents.STORAGE_ITEM))) {
			return false;
		}

		if (storage.bannedItems() != null && !storage.bannedItems().isEmpty()) {
			Identifier itemId = BuiltInRegistries.ITEM.getKey(itemStack.getItem());
			for (String entry : storage.bannedItems()) {
				if (entry == null || entry.isBlank()) continue;
				if (entry.startsWith("#")) {
					Identifier tagId = Identifier.tryParse(entry.substring(1));
					if (tagId != null && itemStack.is(TagKey.create(Registries.ITEM, tagId))) {
						return false;
					}
				} else {
					Identifier bannedId = Identifier.tryParse(entry);
					if (bannedId != null && bannedId.equals(itemId)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	public static Fraction maxWeightOf(StorageItemComponent storage) {
		int limit = storage != null ? Math.max(1, storage.maxWeightLimit()) : 64;
		return Fraction.getFraction(limit, 64);
	}

	public int getNumberOfItemsToShow() {
		return getNumberOfItemsToShow(BundleInteraction.DEFAULT.numViewableSlots());
	}

	public int getNumberOfItemsToShow(int numViewableSlots) {
		int maxSlots = Math.max(1, numViewableSlots);
		int i = this.size();
		int j = i > maxSlots ? Math.max(1, maxSlots - 1) : maxSlots;
		int k = i % 4;
		int l = k == 0 ? 0 : 4 - k;
		return Math.min(i, Math.max(1, j - l));
	}

	public ItemStack getItemUnsafe(int i) {
		return (ItemStack) this.items.get(i);
	}

	public Stream<ItemStack> itemCopyStream() {
		return this.items.stream().map(ItemStack::copy);
	}

	public Iterable<ItemStack> items() {
		return this.items;
	}

	public Iterable<ItemStack> itemsCopy() {
		return Lists.<ItemStack, ItemStack>transform(this.items, ItemStack::copy);
	}

	public int size() {
		return this.items.size();
	}

	public Fraction weight() {
		return this.weight;
	}

	public boolean isEmpty() {
		return this.items.isEmpty();
	}

	public int getSelectedItem() {
		return this.selectedItem;
	}

	public boolean hasSelectedItem() {
		return this.selectedItem != -1;
	}

	public boolean equals(Object object) {
		if (this == object) {
			return true;
		} else {
			return object instanceof BundleContents bundleContents
					&& this.weight.equals(bundleContents.weight)
					&& ItemStack.listMatches(this.items, bundleContents.items);
		}
	}

	public int hashCode() {
		return ItemStack.hashStackList(this.items);
	}

	public String toString() {
		return "BundleContents" + this.items;
	}

	public static class Mutable {
		private final List<ItemStack> items;
		private final StorageItemComponent storage;
		private final Fraction maxWeight;
		private Fraction weight;
		private int selectedItem;

		public Mutable(BundleContents bundleContents) {
			this(bundleContents, StorageItemComponent.DEFAULT);
		}

		public Mutable(BundleContents bundleContents, StorageItemComponent storage) {
			this.items = new ArrayList<>(bundleContents.items);
			this.storage = storage != null ? storage : StorageItemComponent.DEFAULT;
			this.maxWeight = BundleContents.maxWeightOf(this.storage);
			this.weight = bundleContents.weight;
			this.selectedItem = bundleContents.selectedItem;
		}

		public BundleContents.Mutable clearItems() {
			this.items.clear();
			this.weight = Fraction.ZERO;
			this.selectedItem = -1;
			return this;
		}

		private int findStackIndex(ItemStack itemStack) {
			if (!itemStack.isStackable()) {
				return -1;
			} else {
				for (int i = 0; i < this.items.size(); i++) {
					if (ItemStack.isSameItemSameComponents((ItemStack) this.items.get(i), itemStack)) {
						return i;
					}
				}

				return -1;
			}
		}

		private int getMaxAmountToAdd(ItemStack itemStack) {
			Fraction remaining = this.maxWeight.subtract(this.weight);
			if (remaining.compareTo(Fraction.ZERO) <= 0) return 0;
			Fraction itemWeight = BundleContents.getWeight(itemStack);
			if (itemWeight.compareTo(Fraction.ZERO) <= 0) return itemStack.getCount();
			return Math.max(remaining.divideBy(itemWeight).intValue(), 0);
		}

		public int tryInsert(ItemStack itemStack) {
			if (!BundleContents.canItemBeInBundle(itemStack, this.storage)) {
				return 0;
			}
			int existingIndex = this.findStackIndex(itemStack);
			if (existingIndex == -1 && this.items.size() >= Math.max(1, this.storage.maxSlots())) {
				return 0;
			}
			int i = Math.min(itemStack.getCount(), this.getMaxAmountToAdd(itemStack));
			if (i == 0) {
				return 0;
			}
			this.weight = this.weight.add(BundleContents.getWeight(itemStack).multiplyBy(Fraction.getFraction(i, 1)));
			if (existingIndex != -1) {
				ItemStack itemStack2 = this.items.remove(existingIndex);
				ItemStack itemStack3 = itemStack2.copyWithCount(itemStack2.getCount() + i);
				itemStack.shrink(i);
				this.items.add(0, itemStack3);
			} else {
				this.items.add(0, itemStack.split(i));
			}

			return i;
		}

		public int tryTransfer(Slot slot, Player player) {
			ItemStack itemStack = slot.getItem();
			int i = this.getMaxAmountToAdd(itemStack);
			return BundleContents.canItemBeInBundle(itemStack, this.storage) ? this.tryInsert(slot.safeTake(itemStack.getCount(), i, player)) : 0;
		}

		public void toggleSelectedItem(int i) {
			this.selectedItem = this.selectedItem != i && i < this.items.size() ? i : -1;
		}

		@Nullable
		public ItemStack removeOne() {
			if (this.items.isEmpty()) {
				return null;
			} else {
				int i = this.selectedItem != -1 && this.selectedItem < this.items.size() ? this.selectedItem : 0;
				ItemStack itemStack = ((ItemStack) this.items.remove(i)).copy();
				this.weight = this.weight.subtract(BundleContents.getWeight(itemStack).multiplyBy(Fraction.getFraction(itemStack.getCount(), 1)));
				this.toggleSelectedItem(-1);
				return itemStack;
			}
		}

		public Fraction weight() {
			return this.weight;
		}

		public BundleContents toImmutable() {
			return new BundleContents(List.copyOf(this.items), this.weight, this.selectedItem);
		}
	}
}
