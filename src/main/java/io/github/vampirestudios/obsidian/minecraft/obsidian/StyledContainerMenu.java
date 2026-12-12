package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.menu.ScratchContainer;
import io.github.vampirestudios.obsidian.network.StyledContainerPayload;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A plain store of slots — a chest, a crate — drawn by Obsidian rather than by vanilla, so that it can take a
 * {@link ScreenStyle} like every other screen Obsidian draws.
 *
 * <p>Its shape is vanilla's: a grid of nine across, or a hopper's row of five, with the player's inventory
 * below. A pack that places its slots itself is followed instead, so both sides agree on where the slots are.
 */
public class StyledContainerMenu extends AbstractContainerMenu {

	private final Container container;
	private final int slotCount;
	private final ScreenStyle style;
	/** Only the client's half has this: what a crate is about to reveal, for the screen to animate. */
	private final StyledContainerPayload.@Nullable Reveal reveal;

	public StyledContainerMenu(MenuType<?> menuType, int id, Inventory inventory, Container container,
	                           int slotCount, ScreenStyle style) {
		this(menuType, id, inventory, container, slotCount, style, null, false);
	}

	public StyledContainerMenu(MenuType<?> menuType, int id, Inventory inventory, Container container,
	                           int slotCount, ScreenStyle style, StyledContainerPayload.@Nullable Reveal reveal) {
		this(menuType, id, inventory, container, slotCount, style, reveal, false);
	}

	/**
	 * @param takeOnly whether the container's own slots refuse items being put in, which is what a crate the
	 *                 player claims from needs: they may take the rewards out but not push anything back
	 */
	public StyledContainerMenu(MenuType<?> menuType, int id, Inventory inventory, Container container,
	                           int slotCount, ScreenStyle style, StyledContainerPayload.@Nullable Reveal reveal,
	                           boolean takeOnly) {
		super(menuType, id);
		this.reveal = reveal;
		checkContainerSize(container, slotCount);
		this.container = container;
		this.slotCount = slotCount;
		this.style = style;
		container.startOpen(inventory.player);

		// A pack's own positions only when there is one per slot; a short or holey list would leave slots
		// unreachable, so the default arrangement stands in.
		List<ScreenStyle.Position> positions = style.slots != null && style.slots.size() == slotCount
				&& !style.slots.contains(null) ? style.slots : ScreenStyle.containerDefaults(slotCount).slots;
		for (int slot = 0; slot < slotCount; slot++) {
			ScreenStyle.Position at = positions.get(slot);
			this.addSlot(takeOnly ? new Slot(container, slot, at.x, at.y, Slot.Section.CONTAINER) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return false;
				}
			} : new Slot(container, slot, at.x, at.y, Slot.Section.CONTAINER));
		}

		// The panel can be taller than its rows need, so the player's slots follow the style rather than the rows.
		ScreenStyle.Position at = style.inventory != null
				? style.inventory
				: new ScreenStyle.Position(8, ScreenStyle.containerInventoryTop(slotCount));
		this.addStandardInventorySlots(inventory, at.x, at.y);
	}

	/** The client's half, built from what the block sent with the open-screen packet. */
	public static StyledContainerMenu client(int id, Inventory inventory, StyledContainerPayload payload) {
		return new StyledContainerMenu(OMenus.STYLED_CONTAINER, id, inventory,
				new SimpleContainer(payload.slots()), payload.slots(), payload.style(), payload.reveal());
	}

	/** What a crate is about to reveal, or null on a container that simply holds things. */
	public StyledContainerPayload.@Nullable Reveal reveal() {
		return reveal;
	}

	/** How this screen is drawn. */
	public ScreenStyle style() {
		return style;
	}

	/** How many slots are the container's own, the rest being the player's. */
	public int slotCount() {
		return slotCount;
	}

	@Override
	public boolean stillValid(Player player) {
		return container.stillValid(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		ItemStack clicked = ItemStack.EMPTY;
		Slot slot = this.slots.get(slotIndex);
		if (slot != null && slot.hasItem()) {
			ItemStack stack = slot.getItem();
			clicked = stack.copy();
			// Out of the container into the player's inventory, or the other way about.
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
		// A menu that keeps nothing hands what is left in it back, rather than letting it vanish with the menu.
		if (container instanceof ScratchContainer) clearContainer(player, container);
		container.stopOpen(player);
	}
}
