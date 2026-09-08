/*
package io.github.vampirestudios.obsidian.mixins.client;

import com.nerjal.registry_shenanigans.RegistryShenanigans;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.client.serverpack.SessionClient;
import io.github.vampirestudios.obsidian.serverpack.SessionPacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(value = Minecraft.class, priority = 2000)
public abstract class MinecraftSessionMixin {
	@Inject(method = "doWorldLoad", at = @At("HEAD"), cancellable = true)
	private void obsidian$awaitLocalAssets(LevelStorageSource.LevelStorageAccess storage, PackRepository repository,
	                                       WorldStem stem, Optional<GameRules> rules, boolean newWorld, CallbackInfo ci) {
		Minecraft client = (Minecraft) (Object) this;
		Runnable discard = () -> {
			stem.close();
			try {
				storage.close();
			} catch (Exception error) {
				Obsidian.LOGGER.warn("Failed to close abandoned world storage", error);
			}
		};
		if (SessionClient.gateLocal(() -> client.doWorldLoad(storage, repository, stem, rules, newWorld), error -> {
			Obsidian.LOGGER.error("Cannot load Obsidian session resources", error);
			discard.run();
			client.disconnect(new AlertScreen(() -> client.gui.setScreen(new TitleScreen()),
					Component.literal("Obsidian session content failed"), Component.literal(String.valueOf(error.getMessage()))), false, true);
		}, discard)) ci.cancel();
	}

	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
	private void obsidian$discardSession(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo ci) {
		// RRE marks the internal disconnect used when entering an integrated world; its new entries must survive it.
		if (RegistryShenanigans.SKIP.get() != Boolean.TRUE) SessionPacks.cleanup();
	}
}
*/
