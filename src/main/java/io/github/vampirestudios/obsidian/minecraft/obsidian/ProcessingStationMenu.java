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

/**
 * A station that works over time: it burns fuel, fills a progress bar, and puts what it has made in
 * output slots of its own for the player to collect.
 */
public class ProcessingStationMenu extends ProcessingMenu {

	public ProcessingStationMenu(MenuType<?> menuType, int id, Inventory inventory, Container container,
	                             ContainerData data, ProcessingSettings.Layout layout, ScreenStyle gui) {
		super(menuType, id, inventory, container, data, layout, gui);
	}

	/** The client's half, built from what the station sent with the open-screen packet. */
	public static ProcessingStationMenu client(int id, Inventory inventory, ProcessingGuiPayload payload) {
		ProcessingSettings.Layout layout = payload.layout();
		ProcessingStationMenu menu = new ProcessingStationMenu(OMenus.PROCESSING_STATION, id, inventory,
				new SimpleContainer(layout.slotCount()), data(), layout, payload.gui(false));
		menu.apply(payload);
		return menu;
	}

	/** An output holds what the station has already made, and collecting from it pays out what it banked. */
	@Override
	protected Slot machineSlot(int index, ScreenStyle.Position at) {
		return new Slot(container, index, at.x, at.y, layout().section(index)) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return !layout().isOutput(index) && container.canPlaceItem(index, stack);
			}

			@Override
			public void onTake(Player player, ItemStack stack) {
				// Collecting the output is when a furnace hands over what it stored, so it is here too.
				if (layout().isOutput(index) && container instanceof ProcessingBlockEntity station) {
					station.awardExperience(player);
				}
				super.onTake(player, stack);
			}
		};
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
}
