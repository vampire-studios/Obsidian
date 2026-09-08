package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A {@link BlockImpl} whose definition declares item slots, built only for blocks that need them.
 *
 * <p>It exists as its own class so that {@code BlockImpl} does not have to implement {@link EntityBlock}
 * — every ordinary Obsidian block would otherwise be asked for a block entity on every placement.
 */
public class SlottedBlockImpl extends BlockImpl implements EntityBlock {
	private final Identifier id;

	public SlottedBlockImpl(Identifier id, Block block, Properties properties) {
		super(block, properties);
		this.id = id;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return SlottedBlockLogic.isProcessing(block)
				? new ProcessingBlockEntity(id, pos, state, block)
				: new DisplayBlockEntity(id, pos, state, block);
	}

	/** Only a station has anything to do on its own; a display changes when someone touches it. */
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || !SlottedBlockLogic.isProcessing(block)) {
			return null;
		}
		return (world, pos, current, entity) -> {
			if (entity instanceof ProcessingBlockEntity station) {
				ProcessingBlockEntity.tick(world, pos, current, station);
			}
		};
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return SlottedBlockLogic.comparatorOutput(level, pos);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		InteractionResult handled = super.useWithoutItem(state, level, pos, player, hit);
		if (handled != InteractionResult.PASS) {
			return handled;
		}
		return SlottedBlockLogic.use(level, pos, player, InteractionHand.MAIN_HAND, hit);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		// Let the inherited empty-hand path enforce locks, seating and ordinary block events once.
		if (hand == InteractionHand.OFF_HAND) {
			return InteractionResult.PASS;
		}
		return useWithoutItem(state, level, pos, player, hit);
	}
}
