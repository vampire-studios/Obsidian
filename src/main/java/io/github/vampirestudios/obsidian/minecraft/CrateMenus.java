package io.github.vampirestudios.obsidian.minecraft;

import eu.pb4.placeholders.api.parsers.TagParser;
import io.github.vampirestudios.obsidian.api.obsidian.menu.CustomMenuConfig;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.menu.MenuStorageData;
import io.github.vampirestudios.obsidian.minecraft.menu.ScratchContainer;
import io.github.vampirestudios.obsidian.minecraft.obsidian.StyledContainerMenu;
import io.github.vampirestudios.obsidian.minecraft.obsidian.StyledCrateMenu;
import io.github.vampirestudios.obsidian.network.StyledContainerPayload;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Opens the menus described by a {@link CustomMenuConfig}, including rolling its loot pool.
 *
 * <p>Kept separate from the item that currently uses it so that anything holding a config can open the
 * same menu — a crate block, an event action, an entity interaction — without going through an item.
 */
public final class CrateMenus {

	private static final Logger LOGGER = LogManager.getLogger();

	private CrateMenus() {
	}

	/**
	 * Opens {@code config}'s menu for the player, rolling its loot pool if it has one. Does nothing on the
	 * client, so callers may call it from either side.
	 *
	 * @param consumable the stack to shrink when the pool asks to consume one — the crate item, or the key
	 *                   that opened a crate block. Pass {@link ItemStack#EMPTY} when nothing is consumed.
	 */
	public static void open(Player player, CustomMenuConfig config, ItemStack consumable) {
		open(player, config, consumable, null);
	}

	/**
	 * @param owner the item or block whose {@code menu_config} this is, which names the menu's store when its
	 *              {@code storage} names none. Null for an inline menu, which has to name its own.
	 */
	public static void open(Player player, CustomMenuConfig config, ItemStack consumable, @Nullable Identifier owner) {
		if (config == null || !(player instanceof ServerPlayer server)) return;

		int rows = config.getRows();
		MenuType<ChestMenu> menuType = menuTypeFor(rows);
		Component title = TagParser.QUICK_TEXT.parseNode(config.getTitle()).toComponent();

		if (!config.hasLoot()) {
			// The menu's store when it keeps one; otherwise slots that are handed back to the player on close.
			Container contents = MenuStorageData.containerFor(server, config.storage, owner, rows * 9,
					owner != null ? owner.toString() : config.getTitle());
			player.openMenu(config.styled()
					? new StyledCrate(title, rows * 9, styleOf(config), contents, null, false)
					: new SimpleMenuProvider((syncId, inv, _) -> new PlainMenu(menuType, syncId, inv, contents, rows), title));
			return;
		}

		CustomMenuConfig.LootPool pool = config.lootPool;
		List<CustomMenuConfig.LootPool.Rolled> rewards = roll(player, pool);

		if (pool.consume && !consumable.isEmpty() && !player.getAbilities().instabuild) {
			consumable.shrink(1);
		}

		if (pool.getMode() == CustomMenuConfig.LootPool.Mode.INSTANT) {
			for (CustomMenuConfig.LootPool.Rolled reward : rewards) giveOrDrop(player, reward.stack());
			return;
		}

		openRewards(player, config, menuType, title, rows, rewards);
	}

	/**
	 * The rolled rewards: a vanilla loot table when the pool names one, and the pool's own weighted entries
	 * otherwise. A table that does not exist is reported and gives nothing rather than costing the player the
	 * crate silently.
	 */
	private static List<CustomMenuConfig.LootPool.Rolled> roll(Player player, CustomMenuConfig.LootPool pool) {
		if (pool.lootTable == null) {
			return pool.rollDetailed(player.level().getRandom(), player.level().registryAccess());
		}
		if (!(player.level() instanceof ServerLevel level)) return List.of();

		LootTable table = level.getServer().reloadableRegistries()
				.getLootTable(ResourceKey.create(Registries.LOOT_TABLE, pool.lootTable));
		if (table == LootTable.EMPTY) {
			LOGGER.warn("Crate loot table \"{}\" does not exist; the crate gave nothing.", pool.lootTable);
			return List.of();
		}

		LootParams params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, player.position())
				.withLuck(player.getLuck())
				.create(LootContextParamSets.CHEST);

		List<CustomMenuConfig.LootPool.Rolled> rewards = new ArrayList<>();
		for (ItemStack stack : table.getRandomItems(params)) {
			if (!stack.isEmpty()) rewards.add(new CustomMenuConfig.LootPool.Rolled(stack, null));
		}
		return rewards;
	}

	/** Opens the menu the rewards are revealed in, for both {@code PREVIEW} and {@code CLAIM}. */
	private static void openRewards(Player player, CustomMenuConfig config, MenuType<ChestMenu> menuType,
	                                Component title, int rows, List<CustomMenuConfig.LootPool.Rolled> rewards) {
		SimpleContainer contents = new SimpleContainer(rows * 9);
		if (rewards.size() > contents.getContainerSize()) {
			LOGGER.warn("Crate \"{}\" rolled {} rewards but its menu only has {} slots; the rest are discarded.",
					config.getTitle(), rewards.size(), contents.getContainerSize());
		}

		// The rewards go in through the reveal, which either fills the menu at once or paces them.
		CustomMenuConfig.LootPool pool = config.lootPool;
		CrateReveal reveal = new CrateReveal(contents, rewards, pool.revealTicks, pool.revealSound, pool.finishSound,
				candidates(pool), pool.rewardSlots == null ? List.of() : pool.rewardSlots,
				pool.revealOrder == CustomMenuConfig.LootPool.RevealOrder.RANDOM, player.level().getRandom());

		play(player, pool.openSound);

		boolean claim = pool.getMode() == CustomMenuConfig.LootPool.Mode.CLAIM;
		// A claimed crate has to be Obsidian's screen: vanilla's chest menu cannot refuse items being put back.
		player.openMenu(config.styled() || claim
				? new StyledCrate(title, rows * 9, styleOf(config), contents, reveal, claim)
				: new SimpleMenuProvider(
						(syncId, inv, _) -> new CrateMenu(menuType, syncId, inv, contents, rows, reveal), title));
	}

	/**
	 * Every item the pool might give, in the order the pack wrote them. The screen cycles through these in a
	 * slot whose reward has not landed yet, which is only ever a flourish: the reward itself is rolled here.
	 *
	 * <p>A loot table cannot be listed ahead of time, so such a crate shows only what its
	 * {@code preview_items} name.
	 */
	private static List<Identifier> candidates(CustomMenuConfig.LootPool pool) {
		List<Identifier> items = new ArrayList<>();
		if (pool.previewItems != null) {
			for (Identifier item : pool.previewItems) {
				if (item != null && !items.contains(item)) items.add(item);
			}
			return items;
		}
		if (pool.lootTable != null) return items;

		for (CustomMenuConfig.Entry entry : pool.entries) {
			if (entry == null || entry.item == null) continue;
			Identifier item = entry.item.itemId();
			if (item != null && !items.contains(item)) items.add(item);
		}
		return items;
	}

	/**
	 * The look a crate asked for, or the plain one when it cannot be read — the crate still opens, since a
	 * player who used the item is owed their rewards whatever the pack got wrong.
	 */
	private static ScreenStyle styleOf(CustomMenuConfig config) {
		int slots = config.getRows() * 9;
		try {
			ScreenStyle style = config.style();
			style.validate(slots, ScreenStyle.WIDTH, ScreenStyle.containerHeight(slots));
			return style;
		} catch (RuntimeException invalid) {
			LOGGER.warn("Crate \"{}\" has a gui that cannot be read ({}); opening it in the default look.",
					config.getTitle(), invalid.getMessage());
			return ScreenStyle.resolve(ScreenStyle.containerDefaults(slots), null);
		}
	}

	private static void play(Player player, @Nullable Identifier id) {
		if (id == null) return;
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(id);
		if (sound == null) return;
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				sound, SoundSource.PLAYERS, 0.7F, 1.0F);
	}

	/** Puts the stack in the player's inventory, dropping it at their feet if there is no room. */
	public static void giveOrDrop(Player player, ItemStack stack) {
		if (stack.isEmpty()) return;
		if (!player.addItem(stack)) player.drop(stack, false, Prediction.PREDICTED);
	}

	/** The chest menu type for a row count. Rows 7–9 are the types this mod registers; the rest are vanilla. */
	public static MenuType<ChestMenu> menuTypeFor(int rows) {
		return switch (rows) {
			case 1 -> MenuType.GENERIC_9x1;
			case 2 -> MenuType.GENERIC_9x2;
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			case 6 -> MenuType.GENERIC_9x6;
			case 7 -> OMenus.GENERIC_9x7;
			case 8 -> OMenus.GENERIC_9x8;
			case 9 -> OMenus.GENERIC_9x9;
			default -> MenuType.GENERIC_9x3;
		};
	}

	/**
	 * A menu with no loot pool on vanilla's chest screen. Its contents are either a store, which keeps them, or
	 * scratch slots, whose contents go back to the player when it closes rather than vanishing with it.
	 */
	private static final class PlainMenu extends ChestMenu {
		private final Container contents;

		PlainMenu(MenuType<?> menuType, int syncId, Inventory inventory, Container contents, int rows) {
			super(menuType, syncId, inventory, contents, rows);
			this.contents = contents;
		}

		@Override
		public void removed(Player player) {
			super.removed(player);
			if (contents instanceof ScratchContainer) clearContainer(player, contents);
		}
	}

	/**
	 * A crate opened on Obsidian's screen, with the look sent alongside.
	 *
	 * @param contents the rolled rewards for a crate, or for a plain menu its store or its scratch slots
	 * @param reveal   how the rolled rewards appear, or null for a plain menu the player can put things in
	 * @param claim    whether the player takes the rewards out themselves
	 */
	private record StyledCrate(Component title, int slots, ScreenStyle style, Container contents,
	                           @Nullable CrateReveal reveal, boolean claim)
			implements ExtendedMenuProvider<StyledContainerPayload> {

		@Override
		public StyledContainerPayload getScreenOpeningData(ServerPlayer player) {
			return StyledContainerPayload.of(style, slots, reveal == null ? null : reveal.forScreen());
		}

		@Override
		public Component getDisplayName() {
			return title;
		}

		@Override
		public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
			// A crate's rewards are always rolled into a SimpleContainer of their own; only a plain menu has a store.
			return reveal != null && contents instanceof SimpleContainer rewards
					? new StyledCrateMenu(OMenus.STYLED_CONTAINER, syncId, inventory, rewards, slots, style, reveal, claim)
					: new StyledContainerMenu(OMenus.STYLED_CONTAINER, syncId, inventory, contents, slots, style);
		}
	}
}
