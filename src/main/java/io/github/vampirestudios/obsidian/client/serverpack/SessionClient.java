/*
package io.github.vampirestudios.obsidian.client.serverpack;

import com.nerjal.registry_shenanigans.ClientConfiguration;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.serverpack.SessionPacks;
import io.github.vampirestudios.obsidian.serverpack.SessionWire;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

*/
/** Connection-scoped assembly and a gate that completes only after registration and asset reload. *//*

@Environment(EnvType.CLIENT)
public final class SessionClient {
	private static long generation;
	private static Object connection;
	private static Object collector;
	private static String hash;
	private static byte[] bundle;
	private static boolean[] chunks;
	private static int received;
	private static boolean assembled;
	private static boolean localReloadStarted;
	private static boolean resourcesInstalled;
	private static boolean cleanupReloadQueued;
	private static CompletableFuture<Void> ready = CompletableFuture.completedFuture(null);

	private SessionClient() { }
	public static void init() { SessionPacks.onClientCleanup(SessionClient::clear); }

	public static synchronized void begin(Connection next) {
		if (connection == next) return;
		connection = next;
		if (!next.isMemoryConnection()) clear();
	}

	public static synchronized void receive(FriendlyByteBuf buffer, ClientConfiguration configuration) {
		if (buffer.readVarInt() != SessionWire.VERSION) throw new IllegalArgumentException("Unsupported Obsidian session protocol");
		String incomingHash = buffer.readUtf(64);
		int size = buffer.readVarInt();
		int index = buffer.readVarInt();
		byte[] fragment = buffer.readByteArray(SessionWire.CHUNK_BYTES);
		if (!incomingHash.matches("[0-9a-f]{64}") || size <= 0 || size > SessionWire.MAX_BYTES) throw new IllegalArgumentException("Invalid session transfer header");
		int count = (size + SessionWire.CHUNK_BYTES - 1) / SessionWire.CHUNK_BYTES;
		if (index < 0 || index >= count || fragment.length != Math.min(SessionWire.CHUNK_BYTES, size - index * SessionWire.CHUNK_BYTES)) {
			throw new IllegalArgumentException("Invalid session fragment length/index");
		}
		if (hash == null) {
			hash = incomingHash; collector = configuration.collector();
			bundle = new byte[size]; chunks = new boolean[count];
			ready = new CompletableFuture<>();
		}
		if (!hash.equals(incomingHash) || collector != configuration.collector() || bundle.length != size) {
			throw new IllegalArgumentException("Conflicting session transfer");
		}
		int offset = index * SessionWire.CHUNK_BYTES;
		if (chunks[index]) {
			if (!Arrays.equals(fragment, Arrays.copyOfRange(bundle, offset, offset + fragment.length))) throw new IllegalArgumentException("Conflicting duplicate fragment");
			return;
		}
		System.arraycopy(fragment, 0, bundle, offset, fragment.length);
		chunks[index] = true;
		if (++received != count) return;
		assembled = true;
		if (!SessionWire.hash(bundle).equals(hash)) throw new IllegalArgumentException("Session content hash mismatch");
		final SessionWire.Snapshot snapshot;
		try { snapshot = SessionWire.decode(bundle); }
		catch (IOException e) { throw new IllegalArgumentException(e.getMessage(), e); }
		long token = generation;
		CompletableFuture<Void> completion = ready;
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (!isCurrent(token)) return;
			try {
				SessionPacks.activateRemote(snapshot.packs(), configuration, snapshot.registryIds());
				resourcesInstalled = SessionPacks.assets() != null;
				CompletableFuture<Void> reload = resourcesInstalled ? client.reloadResourcePacks() : CompletableFuture.completedFuture(null);
				reload.whenComplete((_, error) -> {
					if (error == null) completion.complete(null);
					else {
						Obsidian.LOGGER.error("Failed to reload Obsidian session assets", error);
						completion.completeExceptionally(error);
					}
				});
			} catch (Exception e) {
				Obsidian.LOGGER.error("Failed to activate Obsidian session content", e);
				completion.completeExceptionally(e);
			}
		});
	}

	*/
/** Called before vanilla replies to known-pack selection, which gates the rest of configuration. *//*

	public static synchronized boolean gateRemote(Runnable resume, Consumer<Throwable> fail) {
		if (hash != null && !assembled) ready.completeExceptionally(new IllegalStateException("Incomplete Obsidian session transfer"));
		return gate(resume, fail, () -> { });
	}

	*/
/** Integrated worlds do not receive RRE packets; reload after their world-load registration. *//*

	public static synchronized boolean gateLocal(Runnable resume, Consumer<Throwable> fail, Runnable discard) {
		if (!localReloadStarted && SessionPacks.assets() != null) {
			localReloadStarted = true; resourcesInstalled = true;
			ready = Minecraft.getInstance().reloadResourcePacks().thenApply(_ -> null);
		}
		return gate(resume, fail, discard);
	}

	private static boolean gate(Runnable resume, Consumer<Throwable> fail, Runnable discard) {
		if (ready.isDone() && !ready.isCompletedExceptionally()) return false;
		long token = generation;
		ready.orTimeout(120, TimeUnit.SECONDS).whenComplete((_, error) -> Minecraft.getInstance().execute(() -> {
			if (!isCurrent(token)) { discard.run(); return; }
			if (error == null) resume.run(); else fail.accept(error);
		}));
		return true;
	}

	private static synchronized boolean isCurrent(long token) { return token == generation; }

	private static synchronized void clear() {
		long token = ++generation;
		ready.cancel(false);
		ready = CompletableFuture.completedFuture(null);
		hash = null; collector = null; bundle = null; chunks = null; received = 0; assembled = false;
		localReloadStarted = false;
		boolean reload = resourcesInstalled || cleanupReloadQueued; resourcesInstalled = false;
		cleanupReloadQueued = reload;
		if (reload) Minecraft.getInstance().execute(() -> {
			if (!isCurrent(token)) return;
			cleanupReloadQueued = false;
			Minecraft.getInstance().reloadResourcePacks().exceptionally(error -> {
				Obsidian.LOGGER.error("Failed to reload resources after session cleanup", error); return null;
			});
		});
	}
}
*/
