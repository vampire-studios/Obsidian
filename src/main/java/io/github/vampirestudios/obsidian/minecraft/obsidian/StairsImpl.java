package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

public class StairsImpl extends StairBlock {

	public Block block;

	public StairsImpl(Block block, Properties settings) {
		super(resolveBaseState(block), settings);
		this.block = block;
	}

	private static BlockState resolveBaseState(Block block) {
		if (block.information != null) {
			if (block.information.id != null && BuiltInRegistries.BLOCK.containsKey(block.information.id)) {
				return BuiltInRegistries.BLOCK.getValue(block.information.id).defaultBlockState();
			}
			if (block.information.parentBlock != null && BuiltInRegistries.BLOCK.containsKey(block.information.parentBlock)) {
				return BuiltInRegistries.BLOCK.getValue(block.information.parentBlock).defaultBlockState();
			}
		}
		return Blocks.STONE.defaultBlockState();
	}

	@Override
	public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
		return block.information.getBlockSettings() != null ? !block.information.getBlockSettings().translucent ? 0.2F : 1.0F : super.getShadeBrightness(state, world, pos);
	}

	@Override
	public boolean propagatesSkylightDown(BlockState state) {
		return block.information.getBlockSettings() != null ? block.information.getBlockSettings().translucent : super.propagatesSkylightDown(state);
	}
}