package io.github.vampirestudios.obsidian.serverpack;

import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Immutable resource snapshot. Closing a reload's wrapper does not destroy the session's bytes. */
public final class SessionResources extends AbstractPackMetadataResources implements PackResources {
	private final Map<String, byte[]> files;

	public SessionResources(List<PreparedSessionPack> packs) {
		super(new PackLocationInfo("obsidian/session", Component.literal("Obsidian server content"), PackSource.BUILT_IN, Optional.empty()));
		Map<String, byte[]> files = new TreeMap<>();
		for (var pack : packs) {
			pack.files().forEach((path, bytes) -> { if (path.startsWith("assets/")) files.put(path, bytes); });
			for (var definition : pack.definitions()) {
				String base = "assets/" + pack.id() + "/";
				if (definition.kind() == SessionDefinition.Kind.BLOCK) {
					JsonObject variant = new JsonObject();
					variant.addProperty("model", definition.model().toString());
					JsonObject variants = new JsonObject(); variants.add("", variant);
					JsonObject state = new JsonObject(); state.add("variants", variants);
					files.putIfAbsent(base + "blockstates/" + definition.id().getPath() + ".json", bytes(state));
					if (definition.hasItem()) {
						// This slice's plain blocks drop their block item; advanced loot remains unsupported.
						String loot = "{\"type\":\"minecraft:block\",\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\""
								+ definition.id() + "\"}],\"conditions\":[{\"condition\":\"minecraft:survives_explosion\"}]}]}";
						files.put("data/" + pack.id() + "/loot_table/blocks/" + definition.id().getPath() + ".json", loot.getBytes(StandardCharsets.UTF_8));
					}
				}
				if (definition.kind() == SessionDefinition.Kind.ITEM || definition.hasItem()) {
					JsonObject model = new JsonObject(); model.addProperty("type", "minecraft:model");
					model.addProperty("model", definition.itemModel().toString());
					JsonObject item = new JsonObject(); item.add("model", model);
					files.putIfAbsent(base + "items/" + definition.id().getPath() + ".json", bytes(item));
				}
			}
		}
		this.files = Collections.unmodifiableMap(files);
	}

	private static byte[] bytes(JsonObject json) { return json.toString().getBytes(StandardCharsets.UTF_8); }
	private IoSupplier<InputStream> resource(String path) {
		byte[] bytes = files.get(path);
		return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
	}
	@Override public IoSupplier<InputStream> getRootResource(String... paths) { return null; }
	@Override public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
		return resource(type.getDirectory() + "/" + id.getNamespace() + "/" + id.getPath());
	}
	@Override public void listResources(PackType type, String namespace, String prefix, PackResources.ResourceOutput output) {
		String root = type.getDirectory() + "/" + namespace + "/";
		files.keySet().stream().filter(path -> path.startsWith(root + prefix)).forEach(path ->
				output.accept(Identifier.fromNamespaceAndPath(namespace, path.substring(root.length())), resource(path)));
	}

	@Override public Set<String> getNamespaces(PackType type) {
		Set<String> namespaces = new HashSet<>();
		files.keySet().stream().filter(path -> path.startsWith(type.getDirectory() + "/"))
				.forEach(path -> namespaces.add(path.split("/", 3)[1]));
		return namespaces;
	}
	@Override public void close() { }
}
