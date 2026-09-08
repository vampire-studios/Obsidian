/*
package io.github.vampirestudios.obsidian.mixins.client;

import io.github.vampirestudios.obsidian.client.serverpack.SessionClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.configuration.ClientboundSelectKnownPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Run before RRE's HEAD injection freezes extensions. Replay only when registration and assets are ready.
@Mixin(value = ClientConfigurationPacketListenerImpl.class, priority = 2000)
public abstract class SessionConfigurationMixin extends ClientCommonPacketListenerImpl {
	protected SessionConfigurationMixin(Minecraft client, Connection connection, CommonListenerCookie cookie) {
		super(client, connection, cookie);
	}

	@Inject(method = "handleSelectKnownPacks", at = @At("HEAD"), cancellable = true)
	private void obsidian$awaitSession(ClientboundSelectKnownPacks packet, CallbackInfo ci) {
		if (SessionClient.gateRemote(() -> ((ClientConfigurationPacketListenerImpl) (Object) this).handleSelectKnownPacks(packet),
				error -> this.connection.disconnect(Component.literal("Obsidian server content failed: " + error.getMessage()))))
			ci.cancel();
	}
}
*/
