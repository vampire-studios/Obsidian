package io.github.vampirestudios.obsidian.mixins.client;

import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

@Mixin(RecipeCollection.class)
public interface ProcessingRecipeCollectionAccessor {
	/** Vanilla counts items independently; processing also requires each counted input to fit one slot. */
	@Accessor("craftable") Set<RecipeDisplayId> obsidian$craftable();
}
