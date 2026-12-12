package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingStationMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * A working station's screen: the panel, a progress arrow, a fuel gauge when it burns anything, and the
 * recipe book — a station's recipes are not on its screen, so the book is where a player looks them up.
 * A station whose grid already shows every recipe can turn the book off with {@code gui.recipe_book}.
 * How every part looks is {@link ScreenSkin}'s.
 */
public class ProcessingStationScreen extends AbstractRecipeBookScreen<ProcessingStationMenu> {

	private final ProcessingChoiceGrid grid;
	/** Placed as the screen opens, since nothing they depend on moves while it is open. */
	private List<ScreenSkin.Caption> captions = List.of();
	/** When this screen opened, for the opening animation. */
	private final long openedAt = Util.getMillis();

	public ProcessingStationScreen(ProcessingStationMenu menu, Inventory inventory, Component title) {
		super(menu, new ProcessingRecipeBookComponent(menu), inventory, title);
		// A station may ask for a bigger panel than vanilla's; the caption follows it down.
		this.imageWidth = menu.gui().width(ScreenStyle.WIDTH);
		this.imageHeight = menu.gui().height(ScreenStyle.HEIGHT);
		this.inventoryLabelY = this.imageHeight - 94;
		this.grid = new ProcessingChoiceGrid(menu, font);
		// Told the moment the inputs arrive, so the grid is already right in the frame that draws it.
		menu.registerUpdateListener(grid::containerChanged);
	}

	@Override
	protected void init() {
		super.init();
		// The book screen always adds its button, the only image button on this screen. A station without a
		// book takes it away again; its book component already reports itself hidden, so nothing else of the
		// book is drawn or clicked.
		if (!menu.gui().recipeBook) {
			List.copyOf(children()).stream().filter(ImageButton.class::isInstance).forEach(this::removeWidget);
		}
		captions = ScreenSkin.captions(font, menu, imageWidth, imageHeight);
		ScreenSkin.checkSprites(menu.gui());
		if (Util.getMillis() - openedAt < 200L) ScreenSkin.playOpenSound(menu.gui());
	}

	@Override
	protected @NonNull ScreenPosition getRecipeBookButtonPosition() {
		return new ScreenPosition(leftPos + menu.gui().bookButton.x, topPos + menu.gui().bookButton.y);
	}

	@Override
	protected boolean isBiggerResultSlot() {
		// Four large result slots would overlap, so only a lone output gets the large one.
		return ScreenSkin.largeResult(menu);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		ScreenSkin.stationPanel(graphics, menu, leftPos, topPos, imageWidth, imageHeight);
		ScreenSkin.indicators(graphics, menu, leftPos, topPos,
				menu.progress(), menu.duration(), menu.fuel(), menu.fuelDuration());
		ScreenSkin.labels(graphics, font, menu.gui(), captions, leftPos, topPos);
		ScreenSkin.decorations(graphics, font, menu.gui(), leftPos, topPos);
		grid.extract(graphics, leftPos, topPos, graphics.mouseX(), graphics.mouseY());
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		ScreenSkin.titles(graphics, font, menu.gui(), title, playerInventoryTitle,
				titleLabelX, titleLabelY, inventoryLabelX, inventoryLabelY);
	}

	/** Everything the panel is made of is drawn under the opening transform; tooltips are not, so they stay put. */
	@Override
	public void extractContents(GuiGraphicsExtractor graphics) {
		ScreenSkin.beginOpen(graphics, menu.gui(), openedAt, width / 2, height / 2);
		super.extractContents(graphics);
		ScreenSkin.endOpen(graphics);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		Component decoration = ScreenSkin.decorationTooltip(font, menu.gui(), leftPos, topPos, mouseX, mouseY);
		if (decoration != null) {
			graphics.setTooltipForNextFrame(font, decoration, mouseX, mouseY);
			return;
		}
		grid.extractTooltip(graphics, leftPos, topPos, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		return grid.mouseClicked(event, leftPos, topPos) || super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return grid.mouseDragged(topPos, event.y()) || super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		grid.mouseReleased();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		return grid.mouseScrolled(leftPos, topPos, mouseX, mouseY, deltaY)
				|| super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
	}
}
