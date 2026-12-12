package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.item.ObsidianItemHolder;
import io.github.vampirestudios.obsidian.api.obsidian.item.ShieldItem;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public class ShieldItemImpl extends net.minecraft.world.item.ShieldItem implements ObsidianItemHolder {

	public ShieldItem item;

	public ShieldItemImpl(ShieldItem shieldItem, Item.Properties settings) {
		super(buildProperties(shieldItem, settings));
		this.item = shieldItem;
	}

	private static Item.Properties buildProperties(ShieldItem shieldItem, Item.Properties settings) {
		settings.equippableUnswappable(EquipmentSlot.OFFHAND);

		Identifier air = Identifier.withDefaultNamespace("air");
		if (shieldItem.repairItem != null && !shieldItem.repairItem.equals(air)
				&& BuiltInRegistries.ITEM.containsKey(shieldItem.repairItem)) {
			settings.repairable(BuiltInRegistries.ITEM.getValue(shieldItem.repairItem));
		}

		float disableCooldownScale = shieldItem.cooldownTicks > 0 ? shieldItem.cooldownTicks / 100.0F : 1.0F;
		Holder<SoundEvent> blockSound = resolveSound(shieldItem.blockSound, SoundEvents.SHIELD_BLOCK);
		Holder<SoundEvent> breakSound = resolveSound(shieldItem.breakSound, SoundEvents.SHIELD_BREAK);

		settings.delayedComponent(
				DataComponents.BLOCKS_ATTACKS,
				context -> new BlocksAttacks(
						0.25F,
						disableCooldownScale,
						List.of(new BlocksAttacks.DamageReduction(90.0F, Optional.empty(), 0.0F, 1.0F)),
						new BlocksAttacks.ItemDamageFunction(3.0F, 1.0F, 1.0F),
						Optional.of(context.getOrThrow(DamageTypeTags.BYPASSES_SHIELD)),
						Optional.of(blockSound),
						Optional.of(breakSound)
				)
		);
		settings.component(DataComponents.BREAK_SOUND, breakSound);
		return ItemImpl.applyComponents(shieldItem, settings);
	}

	private static Holder<SoundEvent> resolveSound(Identifier id, Holder<SoundEvent> fallback) {
		if (id == null) return fallback;
		return BuiltInRegistries.SOUND_EVENT.get(ResourceKey.create(Registries.SOUND_EVENT, id))
				.<Holder<SoundEvent>>map(ref -> ref)
				.orElse(fallback);
	}

	@Override
	public io.github.vampirestudios.obsidian.api.obsidian.item.Item obsidianItem() {
		return item;
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		var glint = item.information.getItemSettings().hasEnchantmentGlint;
		return glint != null ? glint.orElse(super.isFoil(stack)) : super.isFoil(stack);
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext tooltipContext, TooltipDisplay tooltipDisplay, Consumer<Component> consumer, TooltipFlag tooltipFlag) {
		item.addLore(consumer);
	}
}
