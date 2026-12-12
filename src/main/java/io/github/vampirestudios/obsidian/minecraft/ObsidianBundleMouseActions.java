package io.github.vampirestudios.obsidian.minecraft;

import io.github.vampirestudios.obsidian.minecraft.obsidian.BundleItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.client.gui.ItemSlotMouseAction;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundSelectBundleItemPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2i;

@Environment(EnvType.CLIENT)
public class ObsidianBundleMouseActions implements ItemSlotMouseAction {
	private final Minecraft minecraft;
	private final ScrollWheelHandler scrollWheelHandler;
	private final ItemSlotMouseAction fallback;

	public ObsidianBundleMouseActions(Minecraft minecraft, ItemSlotMouseAction fallback) {
		this.minecraft = minecraft;
		this.scrollWheelHandler = new ScrollWheelHandler();
		this.fallback = fallback;
	}

	private static boolean ours(ItemStack stack) {
		return stack.getItem() instanceof BundleItem;
	}

	@Override
	public boolean matches(Slot slot) {
		return ours(slot.getItem()) || fallback.matches(slot);
	}

	@Override
	public boolean onMouseScrolled(double d, double e, int i, ItemStack itemStack) {
		if (!ours(itemStack)) return fallback.onMouseScrolled(d, e, i, itemStack);
		int j = BundleItem.getNumberOfItemsToShow(itemStack);
		if (j == 0) {
			return false;
		} else {
			Vector2i vector2i = this.scrollWheelHandler.onMouseScroll(d, e);
			int k = vector2i.y == 0 ? -vector2i.x : vector2i.y;
			if (k != 0) {
				int l = BundleItem.getSelectedItem(itemStack);
				int m = ScrollWheelHandler.getNextScrollWheelSelection((double) k, l, j);
				if (l != m) {
					this.toggleSelectedBundleItem(itemStack, i, m);
				}
			}

			return true;
		}
	}

	@Override
	public void onStopHovering(Slot slot) {
		if (!ours(slot.getItem())) {
			fallback.onStopHovering(slot);
			return;
		}
		this.unselectedBundleItem(slot.getItem(), slot.index);
	}

	@Override
	public void onSlotClicked(Slot slot, ContainerInput containerInput) {
		if (!ours(slot.getItem())) {
			fallback.onSlotClicked(slot, containerInput);
			return;
		}
		if (containerInput == ContainerInput.QUICK_MOVE || containerInput == ContainerInput.SWAP) {
			this.unselectedBundleItem(slot.getItem(), slot.index);
		}
	}

	private void toggleSelectedBundleItem(ItemStack itemStack, int i, int j) {
		if (this.minecraft.getConnection() != null && j < BundleItem.getNumberOfItemsToShow(itemStack)) {
			ClientPacketListener clientPacketListener = this.minecraft.getConnection();
			BundleItem.toggleSelectedItem(itemStack, j);
			clientPacketListener.send(new ServerboundSelectBundleItemPacket(i, j));
		}
	}

	public void unselectedBundleItem(ItemStack itemStack, int i) {
		this.toggleSelectedBundleItem(itemStack, i, -1);
	}
}
