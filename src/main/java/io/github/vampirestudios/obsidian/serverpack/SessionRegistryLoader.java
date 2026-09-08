/*
package io.github.vampirestudios.obsidian.serverpack;

import com.nerjal.registry_shenanigans.*;
import io.github.vampirestudios.obsidian.client.serverpack.SessionClient;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class SessionRegistryLoader implements RegistryExtensionLoader {
	@Override public void addRegistryExtensionValues(RegistryContext context) {
		SessionPacks.activateLocal(SessionPacks.localPacks(), context);
	}

	@Override public void writeValues(EntryCollector receiver) {
		Map<Identifier, Integer> blocks = new HashMap<>();
		Map<Identifier, Integer> items = new HashMap<>();
		Map<Identifier, Integer> states = new HashMap<>();
		SessionPacks.blocks().forEach((id, block) -> {
			blocks.put(id, BuiltInRegistries.BLOCK.getId(block));
			states.put(id, receiver.getFirstStateIdForBlock(block));
		});
		SessionPacks.items().forEach((id, item) -> items.put(id, BuiltInRegistries.ITEM.getId(item)));
		try {
			byte[] bundle = SessionWire.encode(SessionPacks.activePacks(), new SessionWire.RegistryIds(blocks, items, states));
			String hash = SessionWire.hash(bundle);
			int count = (bundle.length + SessionWire.CHUNK_BYTES - 1) / SessionWire.CHUNK_BYTES;
			// RRE may reorder entries when packing them. Every fragment is independently indexed.
			for (int index = 0; index < count; index++) {
				int start = index * SessionWire.CHUNK_BYTES;
				FriendlyByteBuf buffer = receiver.newEntryBuffer();
				buffer.writeVarInt(SessionWire.VERSION);
				buffer.writeUtf(hash, 64);
				buffer.writeVarInt(bundle.length);
				buffer.writeVarInt(index);
				buffer.writeByteArray(Arrays.copyOfRange(bundle, start, Math.min(bundle.length, start + SessionWire.CHUNK_BYTES)));
			}
		} catch (IOException e) { throw new UncheckedIOException("Cannot send Obsidian session content", e); }
	}

	@Override public void collectValues(FriendlyByteBuf buffer, ClientConfiguration configuration) {
		SessionClient.receive(buffer, configuration);
	}

	@Override public void cleanup(CleanupReceiver receiver) { SessionPacks.cleanup(); }
}
*/
