/*
package io.github.vampirestudios.obsidian.serverpack;

import com.nerjal.registry_shenanigans.LocalExtensionRegisterHelper;
import com.nerjal.registry_shenanigans.RemoteExtensionRegisterHelper;
import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.configPack.AddonPackSource;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.*;
import java.util.function.IntPredicate;

*/
/** Owns only session content. Startup addon registries and their event handlers are never reused. *//*

public final class SessionPacks {
	private static final Map<String, PreparedSessionPack> LOCAL = new TreeMap<>();
	private static final List<String> PREPARATION_ERRORS = new ArrayList<>();
	private static final Map<Identifier, Block> BLOCKS = new LinkedHashMap<>();
	private static final Map<Identifier, Item> ITEMS = new LinkedHashMap<>();
	private static volatile List<PreparedSessionPack> active = List.of();
	private static volatile SessionResources assets;
	private static volatile SessionResources localData;
	private static Runnable clientCleanup = () -> { };

	private SessionPacks() { }

	public static void prepareLocal(AddonPackSource source, ObsidianAddonInfo info) {
		try {
			PreparedSessionPack pack = PreparedSessionPack.read(source, info);
			if (LOCAL.putIfAbsent(pack.id(), pack) != null) throw new IllegalArgumentException("Duplicate session pack " + pack.id());
			localData = new SessionResources(List.copyOf(LOCAL.values()));
			Obsidian.LOGGER.info("Prepared session pack {} ({} definitions)", pack.id(), pack.definitions().size());
		} catch (Exception e) {
			String message = source.origin() + ": " + e.getMessage();
			PREPARATION_ERRORS.add(message);
			Obsidian.LOGGER.error("Invalid session pack {}", message, e);
		}
	}

	public static List<PreparedSessionPack> localPacks() {
		if (!PREPARATION_ERRORS.isEmpty()) throw new IllegalStateException("Invalid Obsidian session packs:\n" + String.join("\n", PREPARATION_ERRORS));
		long bytes = 1024;
		int files = 1;
		for (var pack : LOCAL.values()) {
			// Reserve space for the wire manifest's registry and state IDs before constructing objects.
			bytes += pack.files().values().stream().mapToLong(value -> value.length).sum()
					+ 512L + pack.definitions().size() * 256L;
			files += pack.files().size();
		}
		if (bytes > SessionWire.MAX_BYTES || files > PreparedSessionPack.MAX_FILES) throw new IllegalStateException("Combined session packs exceed transfer limits");
		return List.copyOf(LOCAL.values());
	}
	public static List<PreparedSessionPack> activePacks() { return active; }
	public static synchronized Map<Identifier, Block> blocks() { return Map.copyOf(BLOCKS); }
	public static synchronized Map<Identifier, Item> items() { return Map.copyOf(ITEMS); }
	public static SessionResources assets() { return assets; }
	public static SessionResources localData() { return localData; }
	public static void onClientCleanup(Runnable action) { clientCleanup = action; }

	public static void activateLocal(List<PreparedSessionPack> packs, LocalExtensionRegisterHelper helper) {
		activate(packs, new Registration() {
			@Override public void block(ResourceKey<Block> key, Block block) { helper.registerExtensionBlockHelper(key, block); }
			@Override public void item(ResourceKey<Item> key, Item item) { helper.registerExtension(Registries.ITEM, key, item); }
			@Override public Item.Properties itemProperties() { return helper.extensionItemProperties(); }
		}, null);
	}

	public static void activateRemote(List<PreparedSessionPack> packs, RemoteExtensionRegisterHelper helper,
			SessionWire.RegistryIds ids) {
		Objects.requireNonNull(ids, "Remote registry IDs");
		activate(packs, new Registration() {
			@Override public void block(ResourceKey<Block> key, Block block) {
				helper.registerExtensionBlockHelper(key, block, ids.blocks().get(key.identifier()), ids.states().get(key.identifier()));
			}
			@Override public void item(ResourceKey<Item> key, Item item) {
				helper.registerExtension(Registries.ITEM, key, item, ids.items().get(key.identifier()));
			}
			@Override public Item.Properties itemProperties() { return helper.extensionItemProperties(); }
		}, ids);
	}

	private interface Registration {
		void block(ResourceKey<Block> key, Block block);
		void item(ResourceKey<Item> key, Item item);
		Item.Properties itemProperties();
	}

	*/
/** Validate the entire batch before constructing intrusive-holder objects. *//*

	private static synchronized void activate(List<PreparedSessionPack> packs, Registration registration,
			SessionWire.RegistryIds serverIds) {
		if (!active.isEmpty()) throw new IllegalStateException("Previous Obsidian session was not cleaned up");
		Set<String> namespaces = new HashSet<>();
		Set<Identifier> blockIds = new HashSet<>();
		Set<Identifier> itemIds = new HashSet<>();
		for (var pack : packs) {
			if (!namespaces.add(pack.id()) || ObsidianAddonLoader.OBSIDIAN_ADDONS.containsKey(Const.id(pack.id()))) {
				throw new IllegalArgumentException("Session namespace conflicts with an installed pack: " + pack.id());
			}
			for (var definition : pack.definitions()) {
				Identifier id = definition.id();
				if (definition.kind() == SessionDefinition.Kind.BLOCK) {
					if (!blockIds.add(id) || BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalArgumentException("Block already exists: " + id);
				}
				if (definition.kind() == SessionDefinition.Kind.ITEM || definition.hasItem()) {
					if (!itemIds.add(id) || BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalArgumentException("Item already exists: " + id);
				}
			}
		}
		if (serverIds != null) {
			validateIds("block", serverIds.blocks(), blockIds,
					id -> BuiltInRegistries.BLOCK.get(id).isPresent());
			validateIds("item", serverIds.items(), itemIds,
					id -> BuiltInRegistries.ITEM.get(id).isPresent());
			validateIds("block-state", serverIds.states(), blockIds, id -> Block.BLOCK_STATE_REGISTRY.byId(id) != null);
		}
		active = List.copyOf(packs);
		for (var pack : packs) {
			for (var definition : pack.definitions()) {
				Identifier id = definition.id();
				Block block = null;
				if (definition.kind() == SessionDefinition.Kind.BLOCK) {
					var key = ResourceKey.create(Registries.BLOCK, id);
					var properties = BlockBehaviour.Properties.of().setId(key)
							.destroyTime(definition.hardness()).explosionResistance(definition.resistance())
							.lightLevel(_ -> definition.luminance());
					if (!definition.collidable()) properties.noCollision();
					block = new Block(properties);
					registration.block(key, block);
					BLOCKS.put(id, block);
				}
				if (definition.kind() == SessionDefinition.Kind.ITEM || definition.hasItem()) {
					var key = ResourceKey.create(Registries.ITEM, id);
					var properties = registration.itemProperties().setId(key).stacksTo(definition.stackSize())
							.component(DataComponents.ITEM_NAME, Component.literal(definition.name()));
					Item item = block == null ? new Item(properties) : new BlockItem(block, properties);
					registration.item(key, item);
					ITEMS.put(id, item);
					if (item instanceof BlockItem blockItem) blockItem.registerBlocks(Item.BY_BLOCK, item);
				}
			}
		}
		assets = packs.isEmpty() ? null : new SessionResources(packs);
	}

	private static void validateIds(String kind, Map<Identifier, Integer> ids, Set<Identifier> expected, IntPredicate occupied) {
		if (!ids.keySet().equals(expected)) throw new IllegalArgumentException("Server " + kind + " manifest does not match definitions");
		Set<Integer> seen = new HashSet<>();
		for (var entry : ids.entrySet()) {
			int id = entry.getValue();
			if (id < 0 || id > 1_000_000 || !seen.add(id) || occupied.test(id)) {
				throw new IllegalArgumentException("Conflicting/invalid server " + kind + " ID for " + entry.getKey());
			}
		}
	}

	*/
/** RRE purges the registry entries; Obsidian removes the extra references it owns. *//*

	public static void cleanup() {
		synchronized (SessionPacks.class) {
			BLOCKS.values().forEach(Item.BY_BLOCK::remove);
			BLOCKS.clear();
			ITEMS.clear();
			active = List.of();
			assets = null;
		}
		// Never acquire the client assembly lock while holding the registration lock.
		clientCleanup.run();
	}
}
*/
