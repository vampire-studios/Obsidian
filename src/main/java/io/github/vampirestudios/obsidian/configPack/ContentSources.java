package io.github.vampirestudios.obsidian.configPack;

import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import net.minecraft.resources.Identifier;
import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Records the source used by successful content registration, including resolved ZIP cache paths. */
public final class ContentSources {
	public record Source(String pack, String module, Path file) {}
	private static final ThreadLocal<Source> LOADING = new ThreadLocal<>();
	private static final Map<String, Source> SOURCES = new ConcurrentHashMap<>();
	private ContentSources() {}

	public static void begin(IAddonPack addon, String module, File file) {
		LOADING.set(new Source(addon.getObsidianDisplayName(), module, file.toPath().toAbsolutePath().normalize()));
	}
	public static void end() { LOADING.remove(); }
	public static void registered(Identifier id, Object definition) {
		Source source = LOADING.get();
		if (source == null || source.module().contains("template")) return;
		String kind = definition instanceof io.github.vampirestudios.obsidian.api.obsidian.block.Block ? "block"
				: definition instanceof io.github.vampirestudios.obsidian.api.obsidian.item.Item ? "item" : null;
		if (kind != null) SOURCES.putIfAbsent(kind + ":" + id, source);
	}
	public static Source find(Identifier id, boolean block) {
		Source source = SOURCES.get((block ? "block:" : "item:") + id);
		// A block's generated item is authored by the block definition.
		return source == null && !block ? SOURCES.get("block:" + id) : source;
	}
}
