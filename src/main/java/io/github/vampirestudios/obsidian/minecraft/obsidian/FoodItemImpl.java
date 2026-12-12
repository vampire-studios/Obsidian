package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.ItemStackSpec;
import io.github.vampirestudios.obsidian.api.obsidian.item.FoodItem;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class FoodItemImpl extends ItemImpl {

	/** Narrows {@link ItemImpl#item} to the food declaration; assigned separately because it shadows it. */
	public FoodItem item;

	public FoodItemImpl(FoodItem item, Properties settings) {
		super(item, settings);
		this.item = item;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
		ItemStack result = super.finishUsingItem(stack, world, user);

		ItemStackSpec returnItem = item.food_information != null ? item.food_information.returnItem : null;

		if (result.isEmpty()) {
			return returnItem != null ? returnItem.stack(world.registryAccess()) : ItemStack.EMPTY;
		}

		// Eating one out of a stack leaves the rest, so the container has to be handed over separately.
		if (returnItem != null && user instanceof Player playerEntity && !playerEntity.getAbilities().instabuild) {
			ItemStack itemStack = returnItem.stack(world.registryAccess());
			if (!itemStack.isEmpty() && !playerEntity.getInventory().add(itemStack)) {
				playerEntity.drop(itemStack, false, Prediction.PREDICTED);
			}
		}

		return result;
	}
}
