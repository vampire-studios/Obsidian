package io.github.vampirestudios.obsidian.api.obsidian.menu;

import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import io.github.vampirestudios.obsidian.api.obsidian.ItemStackSpec;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A chest-style menu, and optionally the loot pool that fills it — the crate format.
 *
 * <p>Lives outside the item package because a crate is not an item: the same config is read from an
 * item's {@code menu_config}, from a block's, and from an {@code open_crate} action.
 */
public class CustomMenuConfig {
	public String title = "Custom Menu";
	public int rows = 3;

	/**
	 * How the menu looks, kept as the pack wrote it: any of the screen style fields, laid over the
	 * {@code preset} it names. Without one the menu opens on vanilla's own chest screen.
	 */
	public JsonObject gui;

	/**
	 * Keeps what the menu holds after it closes. Left out, the menu keeps nothing and hands whatever is left in it
	 * back to the player when it closes. A crate — a menu with a {@link #lootPool} — never keeps anything.
	 */
	public MenuStorage storage;

	@SerializedName("loot_pool")
	public LootPool lootPool;

	/** Whether this menu rolls anything: its own entries, or a loot table it hands the rolling to. */
	public boolean hasLoot() {
		if (lootPool == null) return false;
		return lootPool.lootTable != null || (lootPool.entries != null && !lootPool.entries.isEmpty());
	}

	public String getTitle() {
		return title != null ? title : "";
	}

	/**
	 * Rows clamped to what a chest-style menu can show, so a bad value in a pack opens a smaller menu
	 * instead of throwing while the player is holding the item.
	 */
	public int getRows() {
		return Math.clamp(rows, 1, 9);
	}

	/** Whether this menu is drawn by Obsidian rather than by vanilla. */
	public boolean styled() {
		return gui != null;
	}

	/** The look this menu asked for, with everything it left out filled in. */
	public ScreenStyle style() {
		return ScreenStyle.resolve(ScreenStyle.containerDefaults(getRows() * 9), gui);
	}

	/**
	 * A weighted pool of rewards rolled when the item is used. Used to build "crate" items: the roll happens
	 * once, on use, and the results are either handed straight to the player or shown in a read-only menu
	 * that hands them over when it closes.
	 */
	public static class LootPool {
		public Mode mode = Mode.PREVIEW;
		public int rolls = 1;
		/** When true a roll cannot pick an entry an earlier roll already picked. */
		public boolean unique = true;
		/** When true the used item is consumed, unless the player is in creative. */
		public boolean consume = true;

		/**
		 * Ticks between rewards appearing in a {@code PREVIEW} menu, so a crate reveals what it rolled one item
		 * at a time instead of showing the lot at once. Left out, or 0, they all appear immediately.
		 *
		 * <p>Closing the menu early still hands over everything the crate rolled, so a slow reveal costs the
		 * player nothing.
		 */
		@SerializedName("reveal_ticks")
		public int revealTicks = 0;
		/** Played as each reward appears, its pitch rising through the roll. Optional. */
		@SerializedName("reveal_sound")
		public Identifier revealSound;
		/**
		 * Which slots the rewards land in, in the order they are revealed — {@code [4]} for one in the middle of
		 * a single row, {@code [12, 13, 14]} for three across the middle of three. Counted from 0, left to right
		 * and top to bottom.
		 *
		 * <p>Unwritten, rewards fill the menu from its first slot. A slot outside the menu, or named twice,
		 * falls back to the next free one rather than costing the player that reward.
		 */
		@SerializedName("reward_slots")
		public List<Integer> rewardSlots;
		/** In what order the reward slots are filled. */
		@SerializedName("reveal_order")
		public RevealOrder revealOrder = RevealOrder.IN_ORDER;
		/** Played once as the menu opens. Optional. */
		@SerializedName("open_sound")
		public Identifier openSound;
		/** Played once as the last reward lands. Optional. */
		@SerializedName("finish_sound")
		public Identifier finishSound;
		/**
		 * A vanilla loot table to roll instead of {@link #entries} — {@code "minecraft:chests/simple_dungeon"},
		 * or a pack's own in {@code data/<namespace>/loot_table/}. The table decides how much it gives, so
		 * {@code rolls}, {@code unique} and each entry's {@code chance} do not apply to it.
		 *
		 * <p>A table's contents cannot be listed ahead of time, so a screen cycling through what might come up
		 * has nothing to show unless the pack names some in {@link #previewItems}.
		 */
		@SerializedName("loot_table")
		public Identifier lootTable;
		/**
		 * What the screen cycles through while a reward is on its way, for a crate whose rewards come from a
		 * loot table. Unwritten, the pool's own entries are used, which is what a normal crate wants.
		 */
		@SerializedName("preview_items")
		public List<Identifier> previewItems;
		public List<Entry> entries = new ArrayList<>();

		public Mode getMode() {
			return mode != null ? mode : Mode.PREVIEW;
		}

		/**
		 * Rolls the pool. Entries without a usable item or with a non-positive weight are ignored, and an
		 * entry whose {@code chance} roll fails simply produces nothing for that roll.
		 *
		 * @param registries the world's, which the entries' stacks are read against
		 */
		public List<ItemStack> roll(RandomSource random, HolderLookup.Provider registries) {
			List<ItemStack> results = new ArrayList<>();
			for (Rolled rolled : rollDetailed(random, registries)) results.add(rolled.stack());
			return results;
		}

		/**
		 * The same roll, keeping each reward's own {@code reveal_sound} with it — a rare drop can then be heard
		 * to be rare.
		 */
		public List<Rolled> rollDetailed(RandomSource random, HolderLookup.Provider registries) {
			List<Rolled> results = new ArrayList<>();
			List<Entry> available = new ArrayList<>();
			for (Entry entry : entries) {
				if (entry != null && entry.item != null && entry.item.itemId() != null && entry.weight > 0) available.add(entry);
			}

			for (int i = 0; i < rolls && !available.isEmpty(); i++) {
				Entry picked = pick(available, random);
				if (picked == null) break;
				if (unique) available.remove(picked);
				if (picked.chance < 1.0F && random.nextFloat() >= picked.chance) continue;
				ItemStack stack = picked.createStack(random, registries);
				if (!stack.isEmpty()) results.add(new Rolled(stack, picked.revealSound));
			}
			return results;
		}

		/** One rolled reward, and the sound the entry that gave it asked for. */
		public record Rolled(ItemStack stack, @Nullable Identifier sound) {
		}

		private static Entry pick(List<Entry> available, RandomSource random) {
			int total = 0;
			for (Entry entry : available) total += entry.weight;
			if (total <= 0) return null;

			int target = random.nextInt(total);
			for (Entry entry : available) {
				target -= entry.weight;
				if (target < 0) return entry;
			}
			return null;
		}

		public enum Mode {
			/** Show the rolled rewards in a read-only menu, and hand them over when it closes. */
			PREVIEW,
			/** Put the rolled rewards straight into the player's inventory, with no menu. */
			INSTANT,
			/**
			 * Show them in a menu the player takes them out of themselves; whatever is left is handed over when
			 * the menu closes. Always opens Obsidian's own screen, since vanilla's cannot refuse items being put
			 * back in.
			 */
			CLAIM
		}

		/** In what order a crate fills its reward slots. */
		public enum RevealOrder {
			/** The slots in the order they were named, or left to right. */
			IN_ORDER,
			/** Shuffled, so two openings of the same crate do not fill the same way. */
			RANDOM
		}
	}

	public static class Entry {
		public ItemStackSpec item;
		public int weight = 1;
		public float chance = 1.0F;
		/** Played as this reward lands, in place of the pool's own sound. Optional. */
		@SerializedName("reveal_sound")
		public Identifier revealSound;

		@SerializedName("min_count")
		public Integer minCount;
		@SerializedName("max_count")
		public Integer maxCount;

		/**
		 * Makes the entry's stack, applying the random count range if one was given. Without a range the
		 * stack's own count is kept, so the plain {@code "minecraft:diamond"} string form still works.
		 */
		public ItemStack createStack(RandomSource random, HolderLookup.Provider registries) {
			ItemStack stack = item.stack(registries);
			if (stack.isEmpty() || (minCount == null && maxCount == null)) return stack;

			int min = Math.max(minCount != null ? minCount : 1, 1);
			int max = Math.max(maxCount != null ? maxCount : min, min);
			int count = min == max ? min : min + random.nextInt(max - min + 1);
			stack.setCount(Math.min(count, stack.getMaxStackSize()));
			return stack;
		}
	}
}
