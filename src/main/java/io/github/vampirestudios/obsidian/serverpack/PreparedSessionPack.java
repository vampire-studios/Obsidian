package io.github.vampirestudios.obsidian.serverpack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.vampirestudios.obsidian.configPack.AddonPackSource;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Definitions and authored assets, prepared without constructing or registering game objects. */
public record PreparedSessionPack(String id, String version, String name,
		List<SessionDefinition> definitions, Map<String, byte[]> files) {
	public static final int MAX_BYTES = 32 * 1024 * 1024;
	public static final int MAX_FILES = 8192;

	public static PreparedSessionPack read(AddonPackSource source, ObsidianAddonInfo info) throws IOException {
		if (info.version != ObsidianAddonLoader.SCHEMA_VERSION || info.addon == null
				|| !"obsidian".equals(info.addon.format)) throw new IOException("Session pack requires schema 5 and obsidian format");
		if ((info.requires != null && !info.requires.isEmpty()) || (info.breaks != null && !info.breaks.isEmpty())
				|| (info.optional != null && !info.optional.isEmpty())) {
			throw new IOException("Session pack dependency maps are not supported in this slice");
		}
		String id = info.addon.id;
		validateId(id);
		Map<String, byte[]> files = new TreeMap<>();
		int total = 0;
		try (var paths = Files.walk(source.root())) {
			for (Path file : paths.sorted().toList()) {
				if (Files.isSymbolicLink(file)) throw new IOException("Session packs cannot contain symbolic links: " + file);
				if (Files.isDirectory(file)) continue;
				String path = source.root().relativize(file).toString().replace('\\', '/');
				if (path.startsWith("addon.info.") && !path.contains("/")) continue;
				if (path.equals("pack.mcmeta") || path.equals("pack.png") || path.equals("README.md") || path.equals("LICENSE")) continue;
				validatePath(id, path);
				if (Files.size(file) > MAX_BYTES - total) throw new IOException("Session pack exceeds 32 MiB");
				byte[] bytes;
				if (path.startsWith("content/")) {
					if (!AddonFormats.isSupported(file.toFile())) throw new IOException("Unsupported definition format: " + path);
					JsonObject json = AddonFormats.readObject(null, file.toFile());
					path = path.substring(0, path.lastIndexOf('/') + 1) + AddonFormats.baseName(file.toFile()) + ".json";
					bytes = json.toString().getBytes(StandardCharsets.UTF_8);
				} else {
					try (var input = Files.newInputStream(file)) { bytes = input.readNBytes(MAX_BYTES - total + 1); }
				}
				total += bytes.length;
				if (total > MAX_BYTES || files.size() >= MAX_FILES) throw new IOException("Session pack size/file limit exceeded");
				if (files.putIfAbsent(path, bytes) != null) throw new IOException("Duplicate session file: " + path);
			}
		}
		return fromFiles(id, info.addon.version == null ? "1.0.0" : info.addon.version,
				info.addon.name == null ? id : info.addon.name, files);
	}

	public static PreparedSessionPack fromFiles(String id, String version, String name, Map<String, byte[]> files) {
		validateId(id);
		List<SessionDefinition> definitions = new ArrayList<>();
		Set<Identifier> blocks = new HashSet<>();
		Set<Identifier> items = new HashSet<>();
		for (var entry : new TreeMap<>(files).entrySet()) {
			String path = entry.getKey();
			validatePath(id, path);
			if (!path.startsWith("content/")) continue;
			String[] parts = path.split("/");
			if (!parts[3].endsWith(".json")) throw new IllegalArgumentException("Wire definitions must be JSON: " + path);
			Identifier identifier = Identifier.fromNamespaceAndPath(id, parts[3].substring(0, parts[3].length() - 5));
			SessionDefinition.Kind kind = parts[2].equals("block") ? SessionDefinition.Kind.BLOCK : SessionDefinition.Kind.ITEM;
			try {
				SessionDefinition definition = SessionDefinition.parse(kind, identifier,
						JsonParser.parseString(new String(entry.getValue(), StandardCharsets.UTF_8)).getAsJsonObject());
				if (kind == SessionDefinition.Kind.BLOCK && !blocks.add(identifier)) throw new IllegalArgumentException("Duplicate block " + identifier);
				if ((kind == SessionDefinition.Kind.ITEM || definition.hasItem()) && !items.add(identifier)) {
					throw new IllegalArgumentException("Duplicate item/block item " + identifier);
				}
				definitions.add(definition);
			} catch (RuntimeException e) {
				throw new IllegalArgumentException(path + ": " + e.getMessage(), e);
			}
		}
		definitions.sort(Comparator.comparing((SessionDefinition d) -> d.kind().name()).thenComparing(d -> d.id().toString()));
		return new PreparedSessionPack(id, version, name, List.copyOf(definitions), Collections.unmodifiableMap(new TreeMap<>(files)));
	}

	private static void validateId(String id) {
		if (id == null || !id.matches("[a-z0-9_.-]+") || id.equals("minecraft") || id.equals("obsidian")) {
			throw new IllegalArgumentException("Invalid or reserved session namespace: " + id);
		}
	}

	private static void validatePath(String id, String path) {
		String[] parts = path.split("/", -1);
		if (Arrays.stream(parts).anyMatch(p -> p.isEmpty() || p.equals(".") || p.equals(".."))
				|| path.contains("\\") || path.contains(":")) throw new IllegalArgumentException("Invalid session path: " + path);
		boolean asset = parts.length >= 4 && parts[0].equals("assets") && parts[1].equals(id);
		boolean definition = parts.length == 4 && parts[0].equals("content") && parts[1].equals(id)
				&& (parts[2].equals("block") || parts[2].equals("item"));
		if (!asset && !definition) throw new IllegalArgumentException("Unsupported session file: " + path
				+ " (only plain item/block definitions and assets in the pack namespace are supported)");
		if (asset) Identifier.fromNamespaceAndPath(id, String.join("/", Arrays.copyOfRange(parts, 2, parts.length)));
	}
}
