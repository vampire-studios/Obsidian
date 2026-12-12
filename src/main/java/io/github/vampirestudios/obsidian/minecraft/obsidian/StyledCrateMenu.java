package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.CrateReveal;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A styled container showing the rewards a crate rolled, revealed at the crate's own pace and handed over
 * once, when the menu closes.
 *
 * <p>A {@code PREVIEW} crate rejects every click, so its menu is purely a display. A {@code CLAIM} crate lets
 * the player take the rewards out themselves — its slots refuse anything being put back in — and still hands
 * over whatever is left when the menu closes.
 *
 * <p>The styled counterpart of {@link io.github.vampirestudios.obsidian.minecraft.CrateMenu}, which does the
 * same on vanilla's chest screen for a {@code PREVIEW} crate that asks for no look of its own. Only the server
 * holds this class; the client builds the plain {@link StyledContainerMenu} from the packet.
 */
public class StyledCrateMenu extends StyledContainerMenu {

	private final Player viewer;
	private final CrateReveal reveal;
	/** Whether the player takes the rewards themselves, rather than the menu being a display. */
	private final boolean claim;

	public StyledCrateMenu(MenuType<?> menuType, int id, Inventory inventory, SimpleContainer contents,
	                       int slotCount, ScreenStyle style, CrateReveal reveal, boolean claim) {
		super(menuType, id, inventory, contents, slotCount, style, null, true);
		this.viewer = inventory.player;
		this.reveal = reveal;
		this.claim = claim;
	}

	/** Called for the viewer every tick, which is what paces the reveal. */
	@Override
	public void broadcastChanges() {
		reveal.tick(viewer);
		super.broadcastChanges();
	}

	@Override
	public void clicked(int slotIndex, int buttonNum, ContainerInput containerInput, Player player) {
		if (claim) {
			super.clicked(slotIndex, buttonNum, containerInput, player);
			return;
		}
		if (!player.level().isClientSide()) this.sendAllDataToRemote();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return claim ? super.quickMoveStack(player, index) : ItemStack.EMPTY;
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
		return claim && super.canTakeItemForPickAll(stack, slot);
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		reveal.grant(player);
	}
}
