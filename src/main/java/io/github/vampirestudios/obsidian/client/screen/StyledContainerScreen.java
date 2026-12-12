package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.obsidian.StyledContainerMenu;
import io.github.vampirestudios.obsidian.network.StyledContainerPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A container screen drawn from a {@link ScreenStyle}: the same panel, frames, slot wells and textures a
 * processing station uses, on a chest-shaped menu, at whatever size the style asks for.
 *
 * <p>A crate's menu is also animated here. A slot the crate is going to fill shows that it is waiting, and the
 * moment the real reward arrives it lands in the style's {@link ScreenStyle.Animation} manner. The server
 * decides, places and paces every reward — the screen only animates what it is given, so a slow connection
 * shows the waiting for longer rather than showing anything untrue.
 */
public class StyledContainerScreen extends AbstractContainerScreen<StyledContainerMenu> {

	/** How far the ring spreads past the slot as it fades. */
	private static final int RING_SPREAD = 5;
	/** How far above its slot a dropping reward starts. */
	private static final int DROP_HEIGHT = 12;

	private final StyledContainerPayload.@Nullable Reveal reveal;
	/** The pool's items, built once: the same list the reveal named, as stacks to draw. */
	private final List<ItemStack> candidates = new ArrayList<>();
	/** Which of the container's own slots each {@link Slot} is, so a slot knows what it is waiting for. */
	private final Map<Slot, Integer> contentSlots = new IdentityHashMap<>();
	/** When each container slot was first seen holding something, for the landing. */
	private final long[] landedAt;
	private final boolean[] filled;
	/** When this screen opened, for the opening animation. */
	private final long openedAt = Util.getMillis();

	public StyledContainerScreen(StyledContainerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title,
				menu.style().width(ScreenStyle.WIDTH),
				menu.style().height(ScreenStyle.containerHeight(menu.slotCount())));
		// Where vanilla puts it on a screen of this height, so the caption sits above the player's slots.
		this.inventoryLabelY = this.imageHeight - 94;
		this.reveal = menu.reveal();
		this.landedAt = new long[menu.slotCount()];
		this.filled = new boolean[menu.slotCount()];

		if (reveal != null) {
			for (Identifier id : reveal.candidates()) {
				Item item = BuiltInRegistries.ITEM.getValue(id);
				ItemStack stack = new ItemStack(item);
				if (!stack.isEmpty()) candidates.add(stack);
			}
		}
	}

	@Override
	protected void init() {
		super.init();
		ScreenSkin.checkSprites(menu.style());
		contentSlots.clear();
		for (int index = 0; index < menu.slotCount(); index++) {
			contentSlots.put(menu.slots.get(index), index);
		}
		if (Util.getMillis() - openedAt < 200L) ScreenSkin.playOpenSound(menu.style());
	}

	@Override
	protected void updateSlotWidgets() {
		List<SlotWidget> widgets = new ArrayList<>();
		for (Slot slot : menu.slots) widgets.add(new AnimatedSlot(slot));
		setSlotWidgets(widgets);
	}

	/** Everything the panel is made of is drawn under the opening transform; tooltips are not, so they stay put. */
	@Override
	public void extractContents(GuiGraphicsExtractor graphics) {
		ScreenSkin.beginOpen(graphics, menu.style(), openedAt, width / 2, height / 2);
		super.extractContents(graphics);
		ScreenSkin.endOpen(graphics);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		Component decoration = ScreenSkin.decorationTooltip(font, menu.style(), leftPos, topPos, mouseX, mouseY);
		if (decoration != null) graphics.setTooltipForNextFrame(font, decoration, mouseX, mouseY);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		trackLandings();

		ScreenStyle style = menu.style();
		ScreenSkin.panel(graphics, style, leftPos, topPos, imageWidth, imageHeight);

		for (int index = 0; index < menu.slots.size(); index++) {
			Slot slot = menu.slots.get(index);
			ScreenStyle.SlotStyle role = index < menu.slotCount()
					? style.slotStyles.contents
					: style.slotStyles.inventory;
			ScreenSkin.slotWell(graphics, style, role, leftPos + slot.x, topPos + slot.y, false, !slot.hasItem());
		}

		ScreenSkin.decorations(graphics, font, style, leftPos, topPos);
	}

	/**
	 * A reward appearing is the only thing the screen has to notice: the server places it, and the slot going
	 * from empty to full is what starts the landing.
	 */
	private void trackLandings() {
		long now = Util.getMillis();
		for (int index = 0; index < menu.slotCount(); index++) {
			boolean holding = !menu.slots.get(index).getItem().isEmpty();
			if (holding && !filled[index]) landedAt[index] = now;
			filled[index] = holding;
		}
	}

	private final class AnimatedSlot extends SlotWidget {
		private AnimatedSlot(Slot slot) {
			super(slot, StyledContainerScreen.this.minecraft, imageWidth, leftPos, topPos,
					SlotWidget.defaultTooltip(StyledContainerScreen.this.minecraft));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
			Slot slot = slot();
			Integer index = contentSlots.get(slot);
			int reward = reveal == null || !reveal.animates() || index == null ? -1 : reveal.rewardAt(index);
			if (reward < 0) {
				super.extractWidgetRenderState(graphics);
				return;
			}

			int x = getX() + 1;
			int y = getY() + 1;
			ScreenStyle.Animation animation = menu.style().animation;
			long now = Util.getMillis();

			if (!filled[index]) {
				waiting(graphics, animation, x, y, reward, now);
				return;
			}

			// A rarer reward lands over a little longer, and rings in its own colour.
			long duration = (long) (animation.landingMillis * rarityScale(slot.getItem()));
			long since = now - landedAt[index];
			if (animation.landing == ScreenStyle.Animation.Landing.NONE || duration <= 0 || since >= duration) {
				super.extractWidgetRenderState(graphics);
				return;
			}

			landing(graphics, animation, slot.getItem(), x, y, since / (float) duration,
					() -> super.extractWidgetRenderState(graphics));
		}
	}

	/** How much longer than usual a reward of this rarity lands over. */
	private static float rarityScale(ItemStack stack) {
		return switch (stack.getRarity()) {
			case UNCOMMON -> 1.15F;
			case RARE -> 1.35F;
			case EPIC -> 1.6F;
			default -> 1.0F;
		};
	}

	/** The ring a reward lands in: its rarity's colour, or the screen's own fill colour for a common one. */
	private int ringColour(ItemStack stack) {
		return switch (stack.getRarity()) {
			case UNCOMMON -> 0xFFFF55;
			case RARE -> 0x55FFFF;
			case EPIC -> 0xFF55FF;
			default -> ScreenSkin.colour(menu.style().colors.progressFill);
		};
	}

	/** What a slot shows while its reward is still on its way. */
	private void waiting(GuiGraphicsExtractor graphics, ScreenStyle.Animation animation, int x, int y,
	                     int reward, long now) {
		switch (animation.waiting) {
			case CYCLE -> {
				if (candidates.isEmpty()) return;
				// Offset per reward so several waiting slots do not cycle in lockstep.
				int frame = (int) ((now / animation.cycleMillis + reward) % candidates.size());
				graphics.item(candidates.get(frame), x, y);
				graphics.fill(x, y, x + 16, y + 16, 0x99101010);
			}
			case PULSE -> {
				double phase = (now % (animation.cycleMillis * 8L)) / (double) (animation.cycleMillis * 8L);
				int alpha = (int) (0x30 + 0x50 * (0.5 - 0.5 * Math.cos(phase * Math.PI * 2)));
				graphics.fill(x, y, x + 16, y + 16, alpha << 24);
			}
			case HIDDEN -> {
			}
		}
	}

	/** How a reward is drawn over the {@code landingMillis} after it arrives. {@code progress} runs 0 to 1. */
	private void landing(GuiGraphicsExtractor graphics, ScreenStyle.Animation animation, ItemStack stack,
	                     int x, int y, float progress, Runnable drawSlot) {
		float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
		float centreX = x + 8.0F;
		float centreY = y + 8.0F;

		graphics.pose().pushMatrix();
		switch (animation.landing) {
			case BOUNCE -> {
				// Lands large and settles back to size.
				float scale = 1.0F + 0.6F * (1.0F - progress) * (1.0F - progress);
				graphics.pose().translate(centreX, centreY);
				graphics.pose().scale(scale, scale);
				graphics.pose().translate(-centreX, -centreY);
			}
			case DROP -> graphics.pose().translate(0.0F, -DROP_HEIGHT * (1.0F - eased));
			case SPIN -> {
				float scale = 1.0F + 0.5F * (1.0F - eased);
				graphics.pose().translate(centreX, centreY);
				graphics.pose().rotate((1.0F - eased) * (float) Math.PI * 2.0F);
				graphics.pose().scale(scale, scale);
				graphics.pose().translate(-centreX, -centreY);
			}
			case FLASH, NONE -> {
			}
		}
		drawSlot.run();
		graphics.pose().popMatrix();

		if (animation.landing == ScreenStyle.Animation.Landing.FLASH) {
			int flash = (int) ((1.0F - progress) * 180.0F) << 24 | 0xFFFFFF;
			graphics.fill(x, y, x + 16, y + 16, flash);
		}

		if (animation.ring) {
			int fade = (int) ((1.0F - progress) * 255.0F) << 24;
			int colour = fade | (ringColour(stack) & 0xFFFFFF);
			int spread = 1 + (int) (progress * RING_SPREAD);
			ScreenSkin.outline(graphics, x - spread, y - spread, 16 + spread * 2, 16 + spread * 2, colour);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		ScreenSkin.titles(graphics, font, menu.style(), title, playerInventoryTitle,
				titleLabelX, titleLabelY, inventoryLabelX, inventoryLabelY);
	}
}
