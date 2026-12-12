package io.github.vampirestudios.obsidian.minecraft;

import eu.pb4.placeholders.api.parsers.TagParser;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.api.obsidian.ui.GUI;
import io.github.vampirestudios.obsidian.client.CustomButton;
import io.github.vampirestudios.obsidian.client.screen.ScreenSkin;
import io.github.vampirestudios.obsidian.network.GuiClickPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/**
 * A screen a pack defined in {@code gui}: its panel and slots drawn from the shared {@link ScreenStyle}, and
 * its widgets built from the definition.
 *
 * <p>A button sends its own name to the server, which runs the actions that screen lists under
 * {@code events} — so what a button does is the pack's, decided server-side, and the click carries no
 * instructions of its own.
 */
public class JsonGui extends AbstractContainerScreen<JsonGuiMenu> {

	private final GUI gui;
	/** The look this screen is drawn in, worked out once as it opens. */
	private final ScreenStyle style;
	/** When this screen opened, for the opening animation. */
	private final long openedAt = Util.getMillis();

	public JsonGui(JsonGuiMenu menu, Inventory inv, Component title) {
		super(menu, inv, title);
		this.gui = menu.gui();
		this.style = menu.style();
		this.imageWidth = style.width(gui.textureWidth);
		this.imageHeight = style.height(gui.textureHeight);
		this.inventoryLabelY = this.imageHeight - 94;
	}

	@Override
	protected void init() {
		super.init();
		buildWidgets();
		ScreenSkin.checkSprites(style);
		if (Util.getMillis() - openedAt < 200L) ScreenSkin.playOpenSound(style);
	}

	/**
	 * Builds the definition's widgets. Positions are the panel's own, so a screen is laid out against its
	 * panel rather than against whatever window the player happens to have.
	 */
	private void buildWidgets() {
		if (gui.widgets == null) return;
		for (GUI.Widget widget : gui.widgets) {
			if (widget == null || widget.position == null) continue;

			int width = widget.position.width;
			int height = widget.position.height;
			int x = leftPos + widget.position.x;
			int y = topPos + widget.position.y;
			// Written like every other name in a pack, tags and all: "<gold>Accept".
			Component text = widget.text == null || widget.text.isEmpty()
					? Component.empty()
					: TagParser.QUICK_TEXT.parseNode(widget.text).toComponent();

			switch (widget.type == null ? "" : widget.type) {
				case "button" -> createButton(text, width, height, x, y, widget);
				case "string" -> this.addRenderableWidget(
						new StringWidget(x, y, width, height, text, this.font));
				default -> {
				}
			}
		}
	}

	private void createButton(Component text, int width, int height, int x, int y, GUI.Widget widget) {
		Button.OnPress onPress = _ -> press(widget);
		switch (widget.buttonType == null ? "basic" : widget.buttonType) {
			case "image" -> this.addRenderableWidget(widget.hasText
					? new ImageButton(x, y, width, height, widget.widgetSprites, onPress, text)
					: new ImageButton(x, y, width, height, widget.widgetSprites, onPress));
			case "text" -> this.addRenderableWidget(
					new PlainTextButton(x, y, width, height, text, onPress, this.font));
			default -> this.addRenderableWidget(CustomButton.builder1(text, onPress)
					.widgetSprites(widget.widgetSprites)
					.bounds(x, y, width, height)
					.build());
		}
	}

	/** Tells the server which widget was pressed. What that does is the screen's own business, server-side. */
	private void press(GUI.Widget widget) {
		if (widget.id == null || widget.id.isEmpty() || preview()) return;
		ClientPlayNetworking.send(new GuiClickPayload(menu.containerId, widget.id));
	}

	/**
	 * Whether this screen is only being looked at: {@code /opengui} builds a menu the server never opened, so
	 * the player's own menu is still something else.
	 *
	 * <p>Nothing in a preview may be clicked. Its menu id is not one the server handed out, so a click would
	 * reach whatever menu really holds that id — the player's own inventory, for id 0.
	 */
	private boolean preview() {
		return minecraft == null || minecraft.player == null || minecraft.player.containerMenu != menu;
	}

	@Override
	protected void slotClicked(SlotWidget slot, int slotId, int buttonNum, ContainerInput containerInput) {
		if (preview()) return;
		super.slotClicked(slot, slotId, buttonNum, containerInput);
	}

	/** Everything the panel is made of is drawn under the opening transform; tooltips are not, so they stay put. */
	@Override
	public void extractContents(GuiGraphicsExtractor graphics) {
		ScreenSkin.beginOpen(graphics, style, openedAt, width / 2, height / 2);
		super.extractContents(graphics);
		ScreenSkin.endOpen(graphics);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		// A screen that names its own panel texture keeps drawing it; the style takes over only where it says so.
		if (gui.texture != null && style.textures.panel == null) {
			graphics.blitSprite(GuiPipeline.TEXTURED, gui.texture, leftPos, topPos, imageWidth, imageHeight);
		} else {
			ScreenSkin.panel(graphics, style, leftPos, topPos, imageWidth, imageHeight);
		}

		for (Slot slot : menu.slots) {
			ScreenSkin.slotWell(graphics, style, style.slotStyles.contents,
					leftPos + slot.x, topPos + slot.y, false, !slot.hasItem());
		}

		ScreenSkin.decorations(graphics, font, style, leftPos, topPos);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		ScreenSkin.titles(graphics, font, style, title, playerInventoryTitle,
				titleLabelX, titleLabelY, inventoryLabelX, inventoryLabelY);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		Component decoration = ScreenSkin.decorationTooltip(font, style, leftPos, topPos, mouseX, mouseY);
		if (decoration != null) graphics.setTooltipForNextFrame(font, decoration, mouseX, mouseY);
	}
}
