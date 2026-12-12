package io.github.vampirestudios.obsidian.mixins.client;

import io.github.vampirestudios.obsidian.minecraft.ObsidianBundleMouseActions;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ItemSlotMouseAction;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin {

	@Shadow
	@Final
	@Mutable
	private ItemSlotMouseAction itemSlotMouseAction;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void obsidian$bundleActions(Slot slot, Minecraft minecraft, int containerWidth, int leftPos, int topPos,
	                                    SlotWidget.TooltipProvider tooltipProvider, CallbackInfo ci) {
		this.itemSlotMouseAction = new ObsidianBundleMouseActions(minecraft, this.itemSlotMouseAction);
	}
}
