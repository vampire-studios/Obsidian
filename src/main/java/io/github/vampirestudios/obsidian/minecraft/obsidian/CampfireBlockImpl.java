package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jspecify.annotations.Nullable;

public class CampfireBlockImpl extends CampfireBlock {
	public CampfireBlockImpl(Block.@Nullable CampfireProperties campfireProperties, BlockBehaviour.Properties properties) {
		super(
				campfireProperties == null || campfireProperties.emits_particles,
				campfireProperties != null ? campfireProperties.fire_damage : 1,
				applyCampfireLight(campfireProperties, properties)
		);
	}

	private static BlockBehaviour.Properties applyCampfireLight(Block.@Nullable CampfireProperties campfireProperties,
	                                                            BlockBehaviour.Properties properties) {
		int litLuminance = campfireProperties != null && campfireProperties.luminance > 0 ? campfireProperties.luminance : 15;
		return properties.lightLevel(state -> state.getValue(CampfireBlock.LIT) ? litLuminance : 0);
	}
}
