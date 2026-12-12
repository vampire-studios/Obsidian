package io.github.vampirestudios.obsidian.client.screen;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingMenu;
import io.github.vampirestudios.obsidian.network.ProcessingGuiPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The grid of pickable recipes, and everything that goes with it: the scrollbar, the tooltips and the
 * clicking.
 *
 * <p>It belongs to both screens without being either of their parents — a station's screen carries a
 * recipe book and a bench's does not, so they cannot share one — and it holds the state the grid needs
 * between frames: how far it is scrolled, and what the material in the slots can become.
 */
public final class ProcessingChoiceGrid {

	private static final int SCROLLER_WIDTH = 12;
	private static final int SCROLLER_HEIGHT = 15;

	private final ProcessingMenu menu;
	private final Font font;

	/** How far down the list the grid is, 0 to 1, the way the stonecutter tracks its own scroll. */
	private float scrollOffs;
	/** The first choice on screen, always a whole number of rows down. */
	private int startIndex;
	private boolean scrolling;
	/** What the input slots held when the grid was last built, to spot a change of material. */
	private List<Item> lastInputs = List.of();
	/** The choices that material can become — rebuilt when the slots change, not every frame. */
	private List<ProcessingGuiPayload.Choice> visible = List.of();

	public ProcessingChoiceGrid(ProcessingMenu menu, Font font) {
		this.menu = menu;
		this.font = font;
	}

	/**
	 * The material changed, so the grid starts again at the top. Compared by item rather than by stack:
	 * spending some of a stack leaves the same choices on screen, and should leave them where they are.
	 */
	public void containerChanged() {
		List<Item> inputs = new ArrayList<>();
		for (int slot = 0; slot < menu.inputSlots() && slot < menu.slots.size(); slot++) {
			inputs.add(menu.slots.get(slot).getItem().getItem());
		}
		if (inputs.equals(lastInputs)) return;
		lastInputs = inputs;
		visible = filterChoices();
		setScroll(0.0F);
	}

	/**
	 * The pickable recipes, drawn as a grid of what each one makes. A choice the inputs cannot currently
	 * cover says so in its tooltip, so the grid reads as "here is everything this material becomes".
	 */
	public void extract(GuiGraphicsExtractor graphics, int leftPos, int topPos, int mouseX, int mouseY) {
		// Drawn whether or not there is anything to put in it: a station that shows its choices only once
		// something is in the slots would otherwise have a hole in its screen, and the player would have
		// no idea where the choices are going to appear.
		if (!menu.selection()) return;
		// Checked here as well as when the server sends slots: a player putting material in predicts the
		// slot locally, which never goes through setItem, so waiting on that alone leaves the grid showing
		// what the station held when the screen opened.
		containerChanged();
		// The list can shrink under a scrolled grid, so the same fraction is re-applied to the new length.
		setScroll(scrollOffs);

		ScreenStyle.Selection panel = menu.gui().selection;
		int x = leftPos + panel.x, y = topPos + panel.y;
		ScreenSkin.recess(graphics, menu.gui(), x, y, panel.width(), panel.height());
		extractScrollbar(graphics, leftPos, topPos, panel);

		for (int cell = 0; cell < panel.columns * panel.rows; cell++) {
			int index = startIndex + cell;
			if (index >= visible.size()) break;
			ProcessingGuiPayload.Choice choice = visible.get(index);
			int bx = x + (cell % panel.columns) * ScreenStyle.Selection.BUTTON_WIDTH;
			int by = y + (cell / panel.columns) * ScreenStyle.Selection.BUTTON_HEIGHT;

			boolean picked = choice.index() == menu.selected();
			boolean affordable = affordable(choice);
			boolean hovered = mouseX >= bx && mouseX < bx + ScreenStyle.Selection.BUTTON_WIDTH
					&& mouseY >= by && mouseY < by + ScreenStyle.Selection.BUTTON_HEIGHT;
			ScreenSkin.button(graphics, menu.gui(), bx, by, ScreenStyle.Selection.BUTTON_WIDTH,
					ScreenStyle.Selection.BUTTON_HEIGHT, picked, hovered, affordable);
			graphics.item(choice.result(), bx, by + 1);
			ScreenSkin.buttonMarkers(graphics, menu.gui(), bx, by, ScreenStyle.Selection.BUTTON_WIDTH,
					ScreenStyle.Selection.BUTTON_HEIGHT, picked, hovered, affordable);
			// The same cursor the stonecutter asks for over its cuts, so the grid reads as clickable.
			if (hovered) graphics.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	/**
	 * The bar beside the grid. Always drawn, greyed when there is nothing below the grid, exactly as the
	 * stonecutter shows a disabled scroller rather than removing it.
	 */
	private void extractScrollbar(GuiGraphicsExtractor graphics, int leftPos, int topPos,
	                              ScreenStyle.Selection panel) {
		int x = scrollbarX(leftPos, panel), y = scrollbarY(topPos, panel);
		// The thumb rides the fraction, not the row, so dragging it glides rather than snapping.
		int thumb = y + (int) ((panel.height() - SCROLLER_HEIGHT) * scrollOffs);
		boolean scrollable = offscreenRows() > 0;
		ScreenSkin.recess(graphics, menu.gui(), x, y, SCROLLER_WIDTH, panel.height());
		ScreenSkin.scroller(graphics, menu.gui(), x, scrollable ? thumb : y, SCROLLER_WIDTH, SCROLLER_HEIGHT, scrollable);
	}

	/**
	 * What the choice under the cursor makes, and what it costs — the one place the amount is spelled out
	 * rather than squeezed onto the button.
	 */
	public void extractTooltip(GuiGraphicsExtractor graphics, int leftPos, int topPos, int mouseX, int mouseY) {
		int index = choiceAt(leftPos, topPos, mouseX, mouseY);
		if (index < 0) return;
		for (ProcessingGuiPayload.Choice choice : menu.choices()) {
			if (choice.index() != index) continue;
			List<Component> lines = new ArrayList<>();
			lines.add(choice.result().getHoverName());
			if (choice.cost() > 0) {
				// Set off by a blank line, the way vanilla separates a name from what is said about it.
				lines.add(Component.empty());
				lines.add(Component.translatable("gui.obsidian.processing.cost", choice.cost())
						.withColor(ScreenSkin.colour(affordable(choice)
								? menu.gui().colors.costAvailable : menu.gui().colors.costUnavailable) & 0xFFFFFF));
			}
			graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
			return;
		}
	}

	/** @return whether the click was the grid's, and the screen should not treat it as anything else */
	public boolean mouseClicked(MouseButtonEvent event, int leftPos, int topPos) {
		Minecraft minecraft = Minecraft.getInstance();
		if (onScrollbar(leftPos, topPos, event.x(), event.y())) {
			scrolling = true;
			dragScroll(topPos, event.y());
			return true;
		}
		// Deliberately not gated on which button was pressed, exactly as the stonecutter's own screen is:
		// its recipe buttons answer any click, and a gate here swallows the click instead.
		int index = choiceAt(leftPos, topPos, event.x(), event.y());
		if (index < 0 || minecraft.gameMode == null) return false;
		// Picked here first, so the highlight and the preview answer the click immediately; the packet
		// then tells the station, whose own answer follows and overrides.
		if (!menu.clickMenuButton(minecraft.player, index)) return false;
		minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_STONECUTTER_SELECT_RECIPE));
		return true;
	}

	public boolean mouseDragged(int topPos, double mouseY) {
		if (!scrolling || offscreenRows() <= 0) return false;
		dragScroll(topPos, mouseY);
		return true;
	}

	public void mouseReleased() {
		scrolling = false;
	}

	public boolean mouseScrolled(int leftPos, int topPos, double mouseX, double mouseY, double deltaY) {
		int offscreen = offscreenRows();
		if (offscreen <= 0 || !(onGrid(leftPos, topPos, mouseX, mouseY) || onScrollbar(leftPos, topPos, mouseX, mouseY))) {
			return false;
		}
		// One notch is one row, as it is in the stonecutter: the fraction moves by a row's worth.
		setScroll(scrollOffs - (float) (deltaY / offscreen));
		return true;
	}

	/** Maps a cursor height on the bar to a fraction, with the thumb's middle under the cursor. */
	private void dragScroll(int topPos, double mouseY) {
		ScreenStyle.Selection panel = menu.gui().selection;
		int travel = panel.height() - SCROLLER_HEIGHT;
		if (travel <= 0) return;
		setScroll((float) ((mouseY - scrollbarY(topPos, panel) - SCROLLER_HEIGHT / 2.0) / travel));
	}

	/**
	 * Moves the grid to a fraction of the way down the list. The fraction is kept as it is given, so the
	 * thumb follows the cursor smoothly, while the rows themselves land on whole rows.
	 */
	private void setScroll(float offs) {
		scrollOffs = Math.clamp(offs, 0.0F, 1.0F);
		startIndex = (int) (scrollOffs * offscreenRows() + 0.5F) * menu.gui().selection.columns;
	}

	/** How many rows of choices sit below the grid. */
	private int offscreenRows() {
		ScreenStyle.Selection panel = menu.gui().selection;
		int rows = (visible.size() + panel.columns - 1) / panel.columns;
		return Math.max(0, rows - panel.rows);
	}

	/**
	 * Works out what the material in the station could become. A stonecutter shows nothing until there is
	 * stone in it, and this is the same rule: a recipe appears once every slot it needs holds the right
	 * item, whether or not there is yet enough of it.
	 */
	private List<ProcessingGuiPayload.Choice> filterChoices() {
		if (!menu.selection() || menu.choices().isEmpty()) return List.of();
		List<ProcessingGuiPayload.Choice> matching = new ArrayList<>();
		for (ProcessingGuiPayload.Choice choice : menu.choices()) {
			if (choice.inputs().isEmpty()) continue;
			boolean matches = true;
			for (int slot = 0; slot < choice.inputs().size() && matches; slot++) {
				matches = slot < menu.inputSlots()
						&& choice.inputs().get(slot).matchesItem(menu.slots.get(slot).getItem());
			}
			if (matches) matching.add(choice);
		}
		return matching;
	}

	/** Whether the station holds enough of the material for this choice, not merely the right kind. */
	private boolean affordable(ProcessingGuiPayload.Choice choice) {
		for (int slot = 0; slot < choice.inputs().size(); slot++) {
			if (slot >= menu.inputSlots() || !choice.inputs().get(slot).satisfiedBy(menu.slots.get(slot).getItem())) {
				return false;
			}
		}
		return true;
	}

	private boolean onGrid(int leftPos, int topPos, double mouseX, double mouseY) {
		if (visible.isEmpty()) return false;
		ScreenStyle.Selection panel = menu.gui().selection;
		return mouseX >= leftPos + panel.x && mouseX < leftPos + panel.x + panel.width()
				&& mouseY >= topPos + panel.y && mouseY < topPos + panel.y + panel.height();
	}

	private boolean onScrollbar(int leftPos, int topPos, double mouseX, double mouseY) {
		if (offscreenRows() <= 0) return false;
		ScreenStyle.Selection panel = menu.gui().selection;
		int x = scrollbarX(leftPos, panel), y = scrollbarY(topPos, panel);
		return mouseX >= x && mouseX < x + SCROLLER_WIDTH && mouseY >= y && mouseY < y + panel.height();
	}

	/**
	 * @return the recipe's own index — the number the station knows it by, not its place in the grid,
	 *         which moves as the material changes — or -1 when the cursor is not on a filled button
	 */
	private int choiceAt(int leftPos, int topPos, double mouseX, double mouseY) {
		if (!onGrid(leftPos, topPos, mouseX, mouseY)) return -1;
		ScreenStyle.Selection panel = menu.gui().selection;
		int column = (int) ((mouseX - (leftPos + panel.x)) / ScreenStyle.Selection.BUTTON_WIDTH);
		int row = (int) ((mouseY - (topPos + panel.y)) / ScreenStyle.Selection.BUTTON_HEIGHT);
		int index = startIndex + row * panel.columns + column;
		return index >= 0 && index < visible.size() ? visible.get(index).index() : -1;
	}

	private int scrollbarX(int leftPos, ScreenStyle.Selection panel) {
		return leftPos + panel.x + panel.width() + 3;
	}

	private int scrollbarY(int topPos, ScreenStyle.Selection panel) {
		return topPos + panel.y;
	}
}
