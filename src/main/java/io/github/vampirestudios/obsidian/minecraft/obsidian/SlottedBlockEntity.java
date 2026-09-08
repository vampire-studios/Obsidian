package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.utils.Utils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A block whose item slots are declared by its pack rather than by a container size: the slots of a
 * {@link DisplayBlockEntity} are the ones it shows, and the slots of a {@link ProcessingBlockEntity}
 * are its inputs, fuel and output. Their inventory is the source of truth for rendering, for pattern
 * offerings and for comparators, so it lives here rather than in either subclass.
 */
public abstract class SlottedBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {

	protected final Block definition;
	private NonNullList<ItemStack> items;
	/** The last reading handed to comparators, so only real changes cost a neighbour update. */
	private int lastSignal = -1;

	protected SlottedBlockEntity(Identifier id, BlockPos pos, BlockState state, Block definition) {
		super(BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(Utils.appendToPath(id, "_be")), pos, state);
		this.definition = definition;
		this.items = NonNullList.withSize(slotCount(), ItemStack.EMPTY);
	}

	/** How many slots this block declares. Read during construction, so it must not touch instance state. */
	protected abstract int slotCount();

	/** What a comparator beside this block reads. */
	public abstract int comparatorOutput();

	public Block definition() {
		return definition;
	}

	@Override
	public int getContainerSize() {
		return items.size();
	}

	@Override
	protected NonNullList<ItemStack> getItems() {
		return items;
	}

	@Override
	protected void setItems(NonNullList<ItemStack> items) {
		this.items = items;
	}

	@Override
	protected Component getDefaultName() {
		return definition.information.name == null
				? Component.translatable(defaultNameKey())
				: definition.information.name.getName("block", definition.information.id);
	}

	/** Used only by a pack that declared no name of its own; it still has to read as the right thing. */
	protected abstract String defaultNameKey();

	/** Only a station opens a menu; a display is used by clicking it. */
	@Override
	protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
		return null;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		items = NonNullList.withSize(slotCount(), ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, items);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, items);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, net.minecraft.core.Direction face) {
		return canPlaceItem(slot, stack);
	}

	// Contents are scattered by BlockEntity.preRemoveSideEffects, which vanilla already calls for every
	// Container block entity — there is nothing to do on removal here.

	/**
	 * Tells neighbouring comparators only when the reading they would show has actually changed, so a
	 * station whose progress moves every tick does not cost a neighbour update every tick.
	 */
	protected void notifyComparators() {
		if (level == null || level.isClientSide()) return;
		int signal = comparatorOutput();
		if (signal == lastSignal) return;
		lastSignal = signal;
		level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
	}
}
