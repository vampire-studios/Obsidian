/*
package io.github.vampirestudios.obsidian.mixins.client;

import io.github.vampirestudios.obsidian.client.serverpack.SessionClient;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientHandshakePacketListenerImpl.class)
public abstract class SessionHandshakeMixin {
	@Shadow
	@Final
	private Connection connection;

	@Inject(method = "handleLoginFinished", at = @At("HEAD"))
	private void obsidian$beginSession(ClientboundLoginFinishedPacket packet, CallbackInfo ci) {
		SessionClient.begin(connection);
	}
}
*/
