package io.github.vampirestudios.obsidian.mixins;

import net.minecraft.world.inventory.RecipeBookType;
import org.spongepowered.asm.mixin.Mixin;

/** Runtime enum initialization; the matching class-tweaker declaration supplies the development stub. */
@Mixin(RecipeBookType.class)
public enum ProcessingRecipeBookTypeMixin {
	OBSIDIAN_PROCESSING
}
