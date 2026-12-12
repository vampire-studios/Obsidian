package io.github.vampirestudios.obsidian.registry;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingBenchMenu;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingStationMenu;
import io.github.vampirestudios.obsidian.minecraft.JsonGuiMenu;
import io.github.vampirestudios.obsidian.minecraft.obsidian.StyledContainerMenu;
import io.github.vampirestudios.obsidian.network.JsonGuiPayload;
import io.github.vampirestudios.obsidian.network.ProcessingGuiPayload;
import io.github.vampirestudios.obsidian.network.StyledContainerPayload;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;

public class OMenus {
	/**
	 * One type for every station, whatever its shape. The station's layout — how many inputs and outputs,
	 * whether it burns fuel — travels with the open-screen packet, so the client builds the right slots
	 * without a type per combination.
	 */
	public static final ExtendedMenuType<ProcessingStationMenu, ProcessingGuiPayload> PROCESSING_STATION =
			Registry.register(BuiltInRegistries.MENU, Obsidian.id("processing_station"),
					new ExtendedMenuType<>(ProcessingStationMenu::client, ProcessingGuiPayload.CODEC));
	/**
	 * A bench's menu is a different shape from a station's, not a station with a flag: its result slot is
	 * a preview held by the menu rather than a slot of the block.
	 */
	public static final ExtendedMenuType<ProcessingBenchMenu, ProcessingGuiPayload> PROCESSING_BENCH =
			Registry.register(BuiltInRegistries.MENU, Obsidian.id("processing_bench"),
					new ExtendedMenuType<>(ProcessingBenchMenu::client, ProcessingGuiPayload.CODEC));
	/**
	 * One type for every styled container — a chest-shaped block, a crate — whatever its size. How many slots it
	 * holds and the look to draw them in travel with the open-screen packet, so neither needs a type of its own.
	 */
	public static final ExtendedMenuType<StyledContainerMenu, StyledContainerPayload> STYLED_CONTAINER =
			Registry.register(BuiltInRegistries.MENU, Obsidian.id("styled_container"),
					new ExtendedMenuType<>(StyledContainerMenu::client, StyledContainerPayload.CODEC));

	/**
	 * One type for every pack-defined screen. The definition travels with the open-screen packet, so a screen
	 * needs no type of its own and reaches a player who does not have the pack.
	 */
	public static final ExtendedMenuType<JsonGuiMenu, JsonGuiPayload> JSON_GUI =
			Registry.register(BuiltInRegistries.MENU, Obsidian.id("json_gui"),
					new ExtendedMenuType<>(JsonGuiMenu::client, JsonGuiPayload.CODEC));

	public static final MenuType<ChestMenu> GENERIC_9x7 = register("generic_9x7", OMenus::sevenRows);
	public static final MenuType<ChestMenu> GENERIC_9x8 = register("generic_9x8", OMenus::eightRows);
	public static final MenuType<ChestMenu> GENERIC_9x9 = register("generic_9x9", OMenus::nineRows);

	public static ChestMenu sevenRows(int i, Inventory inventory) {
		return new ChestMenu(GENERIC_9x7, i, inventory, 7);
	}

	public static ChestMenu eightRows(int i, Inventory inventory) {
		return new ChestMenu(GENERIC_9x8, i, inventory, 8);
	}

	public static ChestMenu nineRows(int i, Inventory inventory) {
		return new ChestMenu(GENERIC_9x9, i, inventory, 9);
	}

	private static <T extends AbstractContainerMenu> MenuType<T> register(String string, MenuType.MenuSupplier<T> menuSupplier) {
		return Registry.register(BuiltInRegistries.MENU, Obsidian.id(string), new MenuType<>(menuSupplier, FeatureFlags.VANILLA_SET));
	}

	public static void init() {
	}
}
