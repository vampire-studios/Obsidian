package io.github.vampirestudios.obsidian.mixins.client;

import io.github.vampirestudios.obsidian.client.screen.ContentPackEditorScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {

	protected PauseScreenMixin(Component component) {
		super(component);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void obsidian$addContentPackEditorButton(CallbackInfo ci) {
		if (this.minecraft == null || this.minecraft.level == null) {
			return;
		}

		int buttonWidth = 150;
		int x = this.width - buttonWidth - 10;
		int y = this.height - 30;

		this.addRenderableWidget(Button.builder(Component.translatable("menu.obsidian.content_packs"), _ ->
						this.minecraft.gui.setScreen(new ContentPackEditorScreen((Screen) (Object) this)))
				.bounds(x, y, buttonWidth, 20)
				.build());
	}
}
