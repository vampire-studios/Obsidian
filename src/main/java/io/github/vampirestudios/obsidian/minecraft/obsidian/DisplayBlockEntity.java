package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

/**
 * A block that shows the items put on it, one per declared showcase slot. It holds single items, is
 * closed to hoppers, and reports how many of its slots are filled — enough for a pedestal to open a
 * door once the right thing is placed on it.
 */
public class DisplayBlockEntity extends SlottedBlockEntity {

	public DisplayBlockEntity(Identifier id, BlockPos pos, BlockState state, Block definition) {
		super(id, pos, state, definition);
	}

	public List<Block.Behaviour.Showcase> displays() {
		return definition.behaviour.showcase == null ? List.of() : definition.behaviour.showcase;
	}

	@Override
	protected String defaultNameKey() {
		return "container.obsidian.display";
	}

	@Override
	protected int slotCount() {
		return definition.behaviour.showcase == null ? 0 : definition.behaviour.showcase.size();
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return slot >= 0 && slot < getContainerSize() && SlottedBlockLogic.accepts(displays().get(slot), stack);
	}

	/** A display is arranged by hand, never piped into. */
	@Override
	public int[] getSlotsForFace(Direction face) {
		return new int[0];
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
		return false;
	}

	@Override
	public int comparatorOutput() {
		int filled = 0;
		for (int slot = 0; slot < getContainerSize(); slot++) {
			if (!getItem(slot).isEmpty()) filled++;
		}
		return filled == 0 ? 0 : Math.max(1, filled * 15 / getContainerSize());
	}

	@Override
	public void setChanged() {
		super.setChanged();
		// What is on show is what the client renders, so every change has to reach it.
		if (level != null && !level.isClientSide()) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(),
					net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
			notifyComparators();
			refreshLight();
		}
	}

	/**
	 * A pedestal holding a torch should light the room. The pack opts in by declaring the {@code lit}
	 * property, exactly as a station does, and the block's own blockstate decides what that looks like.
	 */
	private void refreshLight() {
		BlockState state = getBlockState();
		if (!state.hasProperty(BlockStateProperties.LIT)) return;
		boolean lit = holdsLight();
		if (state.getValue(BlockStateProperties.LIT) == lit) return;
		level.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, lit),
				net.minecraft.world.level.block.Block.UPDATE_ALL);
	}

	private boolean holdsLight() {
		for (int slot = 0; slot < getContainerSize(); slot++) {
			if (getItem(slot).getItem() instanceof BlockItem blockItem
					&& blockItem.getBlock().defaultBlockState().getLightEmission() > 0) {
				return true;
			}
		}
		return false;
	}
}
