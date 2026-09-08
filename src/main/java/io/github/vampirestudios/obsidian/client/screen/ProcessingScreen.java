package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Uses drawn slots and bars, so stations need no generated or bundled screen texture. */
public class ProcessingScreen extends AbstractContainerScreen<ProcessingMenu> {
	public ProcessingScreen(ProcessingMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int x = leftPos, y = topPos;
		ProcessingSettings.Gui gui = menu.gui();
		ProcessingSettings.Gui.Colors colours = gui.colors;

		graphics.fill(x, y, x + imageWidth, y + imageHeight, colour(colours.border));
		graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, colour(colours.panel));
		for (var slot : menu.slots) {
			graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, colour(colours.slotBorder));
			graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, colour(colours.slot));
		}

		var bar = gui.progress;
		graphics.fill(x + bar.x, y + bar.y, x + bar.x + bar.width, y + bar.y + bar.height, colour(colours.progressTrack));
		int filled = menu.duration() <= 0
				? 0
				: (int) Math.clamp(menu.progress() * (long) bar.width / menu.duration(), 0L, bar.width);
		graphics.fill(x + bar.x, y + bar.y, x + bar.x + filled, y + bar.y + bar.height, colour(colours.progressFill));

		if (gui.showLabels) {
			graphics.text(font, Component.translatable("gui.obsidian.processing.inputs"), x + 43, y + 19, colour(colours.text), false);
			graphics.text(font, Component.translatable("gui.obsidian.processing.result"), x + 119, y + 19, colour(colours.text), false);
			if (menu.usesFuel()) {
				graphics.text(font, Component.translatable("gui.obsidian.processing.fuel"), x + 62, y + 60, colour(colours.text), false);
			}
		}
		if (menu.usesFuel() && menu.fuelDuration() > 0) {
			var gauge = gui.fuelGauge;
			// Grows upward, like a furnace flame burning down towards the bottom of the gauge.
			int fuel = (int) Math.clamp(menu.fuel() * (long) gauge.height / menu.fuelDuration(), 0L, gauge.height);
			graphics.fill(x + gauge.x, y + gauge.y + gauge.height - fuel,
					x + gauge.x + gauge.width, y + gauge.y + gauge.height, colour(colours.fuel));
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		ProcessingSettings.Gui gui = menu.gui();
		int text = colour(gui.colors.text);
		Component heading = gui.title == null ? title : Component.literal(gui.title);
		graphics.text(font, heading, titleLabelX, titleLabelY, text, false);
		graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, text, false);
	}

	/** A malformed colour never reaches here through the loader, but a screen must not crash over one. */
	private static int colour(String value) {
		try {
			return ProcessingSettings.Gui.Colors.parse(value);
		} catch (RuntimeException ignored) {
			return 0xFFFFFFFF;
		}
	}
}
