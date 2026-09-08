package io.github.vampirestudios.obsidian.configPack;

import io.github.vampirestudios.obsidian.Obsidian;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipFile;

/** A discovered pack and the real directory used by file-based content readers. */
public record AddonPackSource(Path origin, Path root) {

	/** Prefix for in-progress extractions, so a crashed launch leaves something prune can recognise. */
	private static final String STAGING_PREFIX = "extract-";

	public static AddonPackSource open(Path path, Path cacheDirectory) throws IOException {
		Path origin = path.toAbsolutePath().normalize();
		if (Files.isDirectory(origin)) return new AddonPackSource(origin, origin);
		if (!Files.isRegularFile(origin) || !origin.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
			throw new IOException("Expected a pack directory or ZIP: " + origin);
		}

		Path cache = cacheDirectory.toAbsolutePath().normalize();
		Files.createDirectories(cache);
		Path root = cache.resolve(fingerprint(origin));
		if (!Files.isDirectory(root)) {
			// Publish only complete extractions. A failed ZIP must never become a usable cache entry.
			Path staging = Files.createTempDirectory(cache, STAGING_PREFIX);
			boolean published = false;
			try {
				extract(origin, staging);
				Files.move(staging, root);
				published = true;
			} finally {
				// Never let cleanup throw: it would mask the extraction failure that caused it.
				if (!published) deleteRecursively(staging);
			}
		}
		return new AddonPackSource(origin, root);
	}

	/**
	 * Deletes every cache entry that no live pack resolved to, including staging directories left
	 * behind by a crashed extraction. Without this the cache grows by one directory per pack edit.
	 */
	public static void pruneCache(Path cacheDirectory, Set<Path> liveRoots) {
		Path cache = cacheDirectory.toAbsolutePath().normalize();
		if (!Files.isDirectory(cache)) return;

		Set<Path> live = new HashSet<>();
		for (Path liveRoot : liveRoots) live.add(liveRoot.toAbsolutePath().normalize());

		List<Path> entries;
		try (var stream = Files.list(cache)) {
			entries = stream.toList();
		} catch (IOException e) {
			Obsidian.LOGGER.warn("Could not read the pack cache at {}", cache, e);
			return;
		}

		for (Path entry : entries) {
			if (!Files.isDirectory(entry) || live.contains(entry.toAbsolutePath().normalize())) continue;
			Obsidian.LOGGER.info("Removing stale pack cache entry {}", entry.getFileName());
			deleteRecursively(entry);
		}
	}

	/** Where {@link #open} would put this archive, without extracting anything. */
	public static Path cachedRoot(Path archive, Path cacheDirectory) throws IOException {
		Path origin = archive.toAbsolutePath().normalize();
		return cacheDirectory.toAbsolutePath().normalize().resolve(fingerprint(origin));
	}

	public String defaultFolderName() {
		String name = origin.getFileName().toString();
		return Files.isDirectory(origin) ? name : name.substring(0, name.length() - 4);
	}

	/**
	 * Identifies an archive by path, size and modification time rather than by hashing its bytes.
	 * Hashing every pack on every launch costs a full read of each archive to almost always conclude
	 * that nothing changed; an edited archive gets a new fingerprint, and so a new cache directory.
	 */
	private static String fingerprint(Path path) throws IOException {
		String identity = path + "|" + Files.size(path) + "|" + Files.getLastModifiedTime(path).toMillis();
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(identity.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is unavailable", e);
		}
	}

	private static void deleteRecursively(Path path) {
		if (!Files.exists(path)) return;
		try (var paths = Files.walk(path)) {
			for (Path entry : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(entry);
		} catch (IOException | UncheckedIOException e) {
			Obsidian.LOGGER.warn("Could not delete {}", path, e);
		}
	}

	private static void extract(Path archive, Path target) throws IOException {
		try (ZipFile zip = new ZipFile(archive.toFile())) {
			var entries = zip.entries();
			while (entries.hasMoreElements()) {
				var entry = entries.nextElement();
				String name = entry.getName().replace('\\', '/');
				// Reject drive paths and alternate data streams as well as traversal, on every OS.
				if (name.isBlank() || name.startsWith("/") || name.contains(":")) {
					throw new IOException("Invalid ZIP entry: " + entry.getName());
				}
				Path resolved = target.resolve(name).normalize();
				if (!resolved.startsWith(target) || resolved.equals(target)) {
					throw new IOException("ZIP entry escapes its pack: " + entry.getName());
				}
				if (entry.isDirectory()) {
					Files.createDirectories(resolved);
				} else {
					Files.createDirectories(resolved.getParent());
					// Two entries writing one path would otherwise surface as a bare FileAlreadyExistsException.
					if (Files.exists(resolved)) throw new IOException("Duplicate ZIP entry: " + entry.getName());
					try (var input = zip.getInputStream(entry)) {
						Files.copy(input, resolved);
					}
				}
			}
		}
	}
}
