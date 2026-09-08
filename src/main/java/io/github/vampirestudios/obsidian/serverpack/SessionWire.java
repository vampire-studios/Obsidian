package io.github.vampirestudios.obsidian.serverpack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Bounded transfer of prepared definitions and assets; never contains executable pack scripts. */
public final class SessionWire {
	public static final int VERSION = 2;
	public static final int CHUNK_BYTES = 8192;
	public static final int MAX_BYTES = PreparedSessionPack.MAX_BYTES;
	public static final int MAX_CHUNKS = (MAX_BYTES + CHUNK_BYTES - 1) / CHUNK_BYTES;
	private SessionWire() { }
	public record RegistryIds(Map<Identifier, Integer> blocks, Map<Identifier, Integer> items, Map<Identifier, Integer> states) {
		public RegistryIds {
			blocks = Map.copyOf(blocks);
			items = Map.copyOf(items);
			states = Map.copyOf(states);
		}
	}
	public record Snapshot(List<PreparedSessionPack> packs, RegistryIds registryIds) { }

	public static byte[] encode(List<PreparedSessionPack> packs, RegistryIds ids) throws IOException {
		Map<String, byte[]> files = new TreeMap<>();
		JsonObject manifest = new JsonObject(); manifest.addProperty("protocol", VERSION);
		JsonArray packInfos = new JsonArray();
		for (var pack : packs) {
			JsonObject info = new JsonObject();
			info.addProperty("id", pack.id()); info.addProperty("version", pack.version()); info.addProperty("name", pack.name());
			packInfos.add(info);
			for (var entry : pack.files().entrySet()) {
				if (files.putIfAbsent(entry.getKey(), entry.getValue()) != null) throw new IOException("Duplicate transfer path " + entry.getKey());
			}
		}
		manifest.add("packs", packInfos);
		manifest.add("blocks", encodeIds(ids.blocks()));
		manifest.add("items", encodeIds(ids.items()));
		manifest.add("states", encodeIds(ids.states()));
		files.put("manifest.json", manifest.toString().getBytes(StandardCharsets.UTF_8));
		long total = files.values().stream().mapToLong(bytes -> bytes.length).sum();
		if (total > MAX_BYTES || files.size() > PreparedSessionPack.MAX_FILES) throw new IOException("Session content exceeds transfer limits");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
			for (var entry : files.entrySet()) {
				ZipEntry file = new ZipEntry(entry.getKey()); file.setTime(0);
				zip.putNextEntry(file); zip.write(entry.getValue()); zip.closeEntry();
			}
		}
		if (bytes.size() > MAX_BYTES) throw new IOException("Compressed session exceeds transfer limit");
		return bytes.toByteArray();
	}

	public static Snapshot decode(byte[] bundle) throws IOException {
		if (bundle.length > MAX_BYTES) throw new IOException("Oversized session bundle");
		Map<String, byte[]> files = new TreeMap<>();
		int total = 0;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bundle))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				if (entry.isDirectory()) throw new IOException("Unexpected directory in session transfer");
				byte[] bytes = zip.readNBytes(MAX_BYTES - total + 1); total += bytes.length;
				if (total > MAX_BYTES || files.size() >= PreparedSessionPack.MAX_FILES) throw new IOException("Expanded session exceeds transfer limits");
				if (files.putIfAbsent(entry.getName(), bytes) != null) throw new IOException("Duplicate session transfer entry");
			}
		}
		byte[] manifestBytes = files.remove("manifest.json");
		if (manifestBytes == null) throw new IOException("Missing session manifest");
		try {
			JsonObject manifest = JsonParser.parseString(new String(manifestBytes, StandardCharsets.UTF_8)).getAsJsonObject();
			if (manifest.get("protocol").getAsInt() != VERSION) throw new IOException("Unsupported session protocol");
			List<PreparedSessionPack> packs = new ArrayList<>();
			Set<String> namespaces = new HashSet<>();
			for (var element : manifest.getAsJsonArray("packs")) {
				JsonObject info = element.getAsJsonObject();
				String id = info.get("id").getAsString();
				if (!namespaces.add(id)) throw new IOException("Duplicate manifest namespace " + id);
				Map<String, byte[]> packFiles = new TreeMap<>();
				for (String path : new ArrayList<>(files.keySet())) {
					if (path.startsWith("assets/" + id + "/") || path.startsWith("content/" + id + "/")) packFiles.put(path, files.remove(path));
				}
				packs.add(PreparedSessionPack.fromFiles(id, info.get("version").getAsString(), info.get("name").getAsString(), packFiles));
			}
			if (!files.isEmpty()) throw new IOException("Unclaimed or unsupported transfer files: " + files.keySet());
			RegistryIds ids = new RegistryIds(decodeIds(manifest, "blocks"), decodeIds(manifest, "items"), decodeIds(manifest, "states"));
			packs.sort(Comparator.comparing(PreparedSessionPack::id));
			return new Snapshot(List.copyOf(packs), ids);
		} catch (RuntimeException e) {
			throw new IOException("Invalid session manifest: " + e.getMessage(), e);
		}
	}

	private static JsonObject encodeIds(Map<Identifier, Integer> ids) {
		JsonObject result = new JsonObject();
		ids.entrySet().stream().sorted(Comparator.comparing(e -> e.getKey().toString()))
				.forEach(entry -> result.addProperty(entry.getKey().toString(), entry.getValue()));
		return result;
	}

	private static Map<Identifier, Integer> decodeIds(JsonObject manifest, String kind) {
		Map<Identifier, Integer> ids = new HashMap<>();
		manifest.getAsJsonObject(kind).entrySet().forEach(entry -> {
			Identifier id = Identifier.parse(entry.getKey());
			int value = entry.getValue().getAsBigDecimal().intValueExact();
			if (ids.putIfAbsent(id, value) != null) throw new IllegalArgumentException("Duplicate " + kind + " ID " + id);
		});
		return ids;
	}

	public static String hash(byte[] data) {
		try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
		catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
	}
}
