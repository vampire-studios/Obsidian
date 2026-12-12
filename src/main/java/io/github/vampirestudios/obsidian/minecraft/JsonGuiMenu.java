package io.github.vampirestudios.obsidian.minecraft;

import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.api.obsidian.ui.GUI;
import io.github.vampirestudios.obsidian.minecraft.menu.ScratchContainer;
import io.github.vampirestudios.obsidian.network.JsonGuiPayload;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The menu behind a pack-defined screen — the {@code gui} format. Its slots are the ones the definition
 * places, with the player's own below them, and it is drawn from the definition's
 * {@link ScreenStyle} like every other screen Obsidian draws.
 *
 * <p>A screen with no slots is a perfectly good menu: a dialog of buttons and labels still needs a menu to
 * exist, so that the server knows which screen a click came from.
 */
public class JsonGuiMenu extends AbstractContainerMenu {

	private final GUI gui;
	private final ScreenStyle style;
	private final Container container;
	/** How many slots are the screen's own, the rest being the player's. */
	private final int slotCount;

	public JsonGuiMenu(MenuType<?> menuType, int id, Inventory inventory, Container container, GUI gui) {
		super(menuType, id);
		this.gui = gui;
		this.style = gui.resolvedStyle();
		this.container = container;
		this.slotCount = gui.slots == null ? 0 : gui.slots.length;
		// Paired with the stopOpen in removed(), as every other container menu here does.
		container.startOpen(inventory.player);

		for (int index = 0; index < slotCount; index++) {
			GUI.Slot slot = gui.slots[index];
			if (slot == null) continue;
			this.addSlot(filtered(container, index, slot));
		}

		ScreenStyle.Position at = style.inventoryStart(style.height(gui.textureHeight));
		this.addStandardInventorySlots(inventory, at.x, at.y);
	}

	/** The client's half, built from the definition the server sent with the open-screen packet. */
	public static JsonGuiMenu client(int id, Inventory inventory, JsonGuiPayload payload) {
		GUI gui = payload.gui();
		int slots = gui.slots == null ? 0 : gui.slots.length;
		return new JsonGuiMenu(OMenus.JSON_GUI, id, inventory, new SimpleContainer(Math.max(slots, 1)), gui);
	}

	/**
	 * One of the screen's slots. A {@code filtered} slot takes only the item it names, which both halves of
	 * the menu enforce, so the client does not offer a placement the server will undo.
	 */
	private static Slot filtered(Container container, int index, GUI.Slot declared) {
		if (!"filtered".equals(declared.type) || declared.filter == null) {
			return new Slot(container, index, declared.x, declared.y, Slot.Section.CONTAINER);
		}
		return new Slot(container, index, declared.x, declared.y, Slot.Section.CONTAINER) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return declared.filter.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
			}
		};
	}

	/** The definition this screen was opened from, which is also where its widgets and events live. */
	public GUI gui() {
		return gui;
	}

	/** How this screen is drawn. */
	public ScreenStyle style() {
		return style;
	}

	@Override
	public boolean stillValid(Player player) {
		return container.stillValid(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		if (slotCount == 0) return ItemStack.EMPTY;

		ItemStack clicked = ItemStack.EMPTY;
		Slot slot = this.slots.get(slotIndex);
		if (slot != null && slot.hasItem()) {
			ItemStack stack = slot.getItem();
			clicked = stack.copy();
			if (slotIndex < slotCount) {
				if (!this.moveItemStackTo(stack, slotCount, this.slots.size(), true)) return ItemStack.EMPTY;
			} else if (!this.moveItemStackTo(stack, 0, slotCount, false)) {
				return ItemStack.EMPTY;
			}

			if (stack.isEmpty()) {
				slot.setByPlayer(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}
		}
		return clicked;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		// A screen that keeps nothing has slots that last only as long as it is open, like a crafting grid's — so
		// whatever the player left in them goes back to them rather than vanishing with the menu. A screen with
		// storage leaves its contents where they are, in the store.
		if (container instanceof ScratchContainer) clearContainer(player, container);
		container.stopOpen(player);
	}
}
