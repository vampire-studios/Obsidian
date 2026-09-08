package io.github.vampirestudios.obsidian.validation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.world.Pattern;
import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import io.github.vampirestudios.obsidian.configPack.AddonPackSource;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import io.github.vampirestudios.obsidian.minecraft.obsidian.SlottedBlockLogic;
import io.github.vampirestudios.obsidian.serverpack.PreparedSessionPack;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Read-only checks over local source files. Never registers content or executes pack scripts. */
public final class PackValidator {
	private static final long MAX_DEFINITION_BYTES = 4 * 1024 * 1024;
	private static final int MAX_FILES = 100_000;

	public enum Severity {
		ERROR,
		WARNING
	}

	public record Issue(Severity severity, Path file, String message) {
	}

	/** Captured by the caller before background work starts; no live registry iteration in the worker. */
	public record Environment(Set<Identifier> items, Set<Identifier> blocks, Set<Identifier> assets,
	                          Set<String> modules, Map<String, String> mods, Path cache) {
	}

	public record Report(int packs, int definitions, List<Issue> issues) {
	}

	private record Pack(Path root, Path metadata, String id, String version, JsonObject info,
	                    boolean session, String format) {
	}

	private record Definition(Pack pack, Path file, String module, String id, JsonObject json) {
	}

	private record Asset(Path file, String path, JsonObject json) {
	}

	private final Environment environment;
	private final List<Issue> issues = new ArrayList<>();
	private final List<Pack> packs = new ArrayList<>();
	private final List<Definition> definitions = new ArrayList<>();
	private final List<Asset> authoredAssets = new ArrayList<>();
	private final Set<Identifier> items;
	private final Set<Identifier> blocks;
	private final Set<Identifier> assets;

	private PackValidator(Environment environment) {
		this.environment = environment;
		items = new HashSet<>(environment.items());
		blocks = new HashSet<>(environment.blocks());
		assets = new HashSet<>(environment.assets());
	}

	public static Report validate(Path directory, Environment environment) {
		PackValidator validator = new PackValidator(environment);
		validator.scan(directory);
		return new Report(validator.packs.size(), validator.definitions.size(), validator.issues.stream()
				.sorted(Comparator.comparing(Issue::severity).thenComparing(issue -> issue.file().toString())
						.thenComparing(Issue::message))
				.toList());
	}

	private void scan(Path directory) {
		try (var entries = Files.list(directory)) {
			for (Path entry : entries.sorted().toList()) {
				try {
					Path root = entry;
					if (Files.isRegularFile(entry) && entry.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
						root = AddonPackSource.cachedRoot(entry, environment.cache());
						if (!Files.isDirectory(root)) {
							warning(entry, "ZIP has no current extracted copy. Load it at startup before validating its contents.");
							continue;
						}
					}
					if (Files.isDirectory(root)) {
						discover(root);
					}
				} catch (Exception exception) {
					error(entry, exception);
				}
			}
		} catch (IOException exception) {
			error(directory, exception);
		}

		Map<String, Pack> namespaces = new HashMap<>();
		for (Pack pack : packs) {
			Pack previous = namespaces.putIfAbsent(pack.id(), pack);
			if (previous != null) {
				error(pack.metadata(), "Duplicate namespace " + pack.id() + "; also declared in " + previous.metadata());
			}
			index(pack);
		}
		Map<String, Path> declarations = new HashMap<>();
		for (Definition definition : definitions) {
			String key = definition.module() + ":" + definition.id();
			Path previous = declarations.putIfAbsent(key, definition.file());
			if (previous != null) {
				error(definition.file(), "Duplicate definition " + definition.id() + "; also declared in " + previous);
			}
			try {
				validateDefinition(definition);
			} catch (Exception exception) {
				error(definition.file(), exception);
			}
			validateEventReferences(definition.file(), definition.json());
		}
		for (Asset asset : authoredAssets) {
			try {
				validateAsset(asset);
			} catch (Exception exception) {
				error(asset.file(), exception);
			}
		}
		for (Pack pack : packs) {
			dependencies(pack, namespaces);
			if (pack.session()) {
				try {
					PreparedSessionPack.read(new AddonPackSource(pack.root(), pack.root()),
							BaseGson.GSON.fromJson(pack.info(), ObsidianAddonInfo.class));
				} catch (Exception exception) {
					error(pack.metadata(), exception);
				}
			}
		}
	}

	private void discover(Path root) throws IOException {
		Path metadata = metadata(root);
		if (metadata == null) {
			try (var children = Files.list(root)) {
				List<Path> candidates = children.filter(Files::isDirectory)
						.filter(path -> metadata(path) != null).toList();
				if (candidates.size() == 1) {
					warning(root, "Pack is wrapped in an extra directory: " + candidates.getFirst().getFileName());
					root = candidates.getFirst();
					metadata = metadata(root);
				}
			}
		}
		if (metadata == null) {
			warning(root, "No addon.info metadata found; this directory is not loaded as a pack.");
			return;
		}
		JsonObject info = readObject(metadata);
		boolean legacy = metadata.getFileName().toString().equals("addon.info.pack");
		JsonObject addon = legacy ? info : info.getAsJsonObject("addon");
		if (addon == null) {
			throw new IllegalArgumentException("Missing addon object");
		}
		String id = string(addon, legacy ? "namespace" : "id", "");
		if (!id.matches("[a-z0-9_.-]+")) {
			throw new IllegalArgumentException("Invalid or missing addon namespace: " + id);
		}
		String schemaField = legacy ? "addonVersion" : "version";
		if (!info.has(schemaField) || info.get(schemaField).getAsInt() != ObsidianAddonLoader.SCHEMA_VERSION) {
			error(metadata, "Unsupported schema; current loader requires " + ObsidianAddonLoader.SCHEMA_VERSION);
		}
		packs.add(new Pack(root, metadata, id, string(addon, "version", "1.0.0"), info,
				!legacy && info.has("server_sync") && info.get("server_sync").getAsBoolean(),
				legacy ? "obsidian" : string(addon, "format", "obsidian")));
	}

	private static Path metadata(Path root) {
		Path legacy = root.resolve("addon.info.pack");
		if (Files.isRegularFile(legacy)) {
			return legacy;
		}
		Path modern = AddonFormats.resolve(root.toFile(), "addon.info").toPath();
		return Files.isRegularFile(modern) ? modern : null;
	}

	private void index(Pack pack) {
		if (!pack.format().equals("obsidian")) {
			warning(pack.metadata(), "Content checks currently cover Obsidian format; " + pack.format() + " was not checked.");
			return;
		}
		try (var stream = Files.walk(pack.root())) {
			List<Path> paths = stream.limit(MAX_FILES + 1L).toList();
			if (paths.size() > MAX_FILES) {
				error(pack.root(), "Validation stopped: pack exceeds " + MAX_FILES + " filesystem entries.");
				return;
			}
			for (Path path : paths) {
				if (Files.isSymbolicLink(path)) {
					warning(path, "Symbolic link was not followed by validation.");
					continue;
				}
				if (!Files.isRegularFile(path)) {
					continue;
				}
				String relative = pack.root().relativize(path).toString().replace('\\', '/');
				try {
					if (relative.startsWith("assets/")) {
						String[] parts = relative.split("/", 3);
						if (parts.length == 3) {
							assets.add(Identifier.fromNamespaceAndPath(parts[1], parts[2]));
							if (relative.endsWith(".json") || relative.endsWith(".mcmeta")) {
								authoredAssets.add(new Asset(path, parts[2], readObject(path)));
							}
						}
						continue;
					}
					String prefix = "content/" + pack.id() + "/";
					if (!relative.startsWith(prefix)) {
						if (relative.startsWith("content/")) {
							warning(path, "Content is outside the pack's namespace directory and will not be loaded.");
						}
						continue;
					}
					if (!AddonFormats.isSupported(path.toFile())) {
						warning(path, "Unsupported content extension; the loader skips this file.");
						continue;
					}
					if (relative.lastIndexOf('/') < prefix.length()) {
						warning(path, "Content needs a module directory such as item/ or block/.");
						continue;
					}
					String module = relative.substring(prefix.length(), relative.lastIndexOf('/'));
					if (!environment.modules().contains(module)) {
						warning(path, "No active content loader for directory " + module);
						continue;
					}
					JsonObject json = readObject(path);
					Identifier id = Identifier.fromNamespaceAndPath(pack.id(), AddonFormats.baseName(path.toFile()));
					definitions.add(new Definition(pack, path, module, id.toString(), json));
					if (module.equals("block")) {
						blocks.add(id);
						JsonObject info = object(json, "information");
						if (!info.has("has_item") || info.get("has_item").getAsBoolean()) {
							items.add(id);
						}
					} else if (module.equals("item")) {
						items.add(id);
					}
				} catch (Exception exception) {
					error(path, exception);
				}
			}
		} catch (IOException exception) {
			error(pack.root(), exception);
		}
	}

	private void validateDefinition(Definition definition) {
		JsonObject json = definition.json();
		Path file = definition.file();
		if (definition.module().equals("world/event")) {
			validateWorldEvent(file, json);
		}
		if (definition.module().equals("world/portal")) {
			fields(file, json, Set.of("block", "portal_block", "frame", "ignition", "dimension",
					"return_dimension", "scale", "delay", "confusion", "sound", "min_width", "max_width",
					"min_height", "max_height", "stability", "one_way", "uses", "free_standing"), "portal");
			Portal portal = BaseGson.GSON.fromJson(json, Portal.class);
			block(file, portal.block);
			block(file, portal.frame);
			item(file, portal.ignition);
			if (portal.block == null) {
				error(file, "Portal is missing the required block");
			}
			if (portal.frame == null) {
				error(file, "Portal is missing the required frame");
			}
			if (portal.dimension == null) {
				error(file, "Portal is missing the required dimension");
			}
			if (portal.freeStanding != null) {
				fields(file, object(json, "free_standing"), Set.of("width", "height", "texture", "billboard",
						"full_bright", "link_back", "open_ticks", "close_ticks", "break_ticks",
						"particle", "open_particle", "close_particle", "break_particle",
						"open_sound", "close_sound", "break_sound", "ambient_sound"), "portal.free_standing");
				try {
					portal.freeStanding.validate();
				} catch (RuntimeException exception) {
					error(file, exception.getMessage());
				}
				if (portal.freeStanding.texture == null) {
					warning(file, "free_standing portal has no texture and will be invisible");
				} else {
					Identifier texture = portal.freeStanding.texture;
					if (!assets.contains(Identifier.fromNamespaceAndPath(texture.getNamespace(),
							"textures/" + texture.getPath() + ".png"))) {
						warning(file, "Portal texture is absent from pack files and loaded resources: " + texture);
					}
				}
			}
			if (portal.uses < 0) {
				error(file, "portal.uses cannot be negative");
			}
			if (portal.oneWay && portal.freeStanding != null && portal.freeStanding.linkBack) {
				warning(file, "one_way portals build nothing on the far side, so free_standing.link_back does nothing");
			}
			if (portal.stability != null) {
				JsonObject stability = object(json, "stability");
				fields(file, stability, Set.of("max", "initial", "decay", "interval", "collapse_block", "variants"),
						"portal.stability");
				block(file, portal.stability.collapseBlock);
				if (stability.has("variants") && stability.get("variants").isJsonArray()) {
					for (JsonElement value : stability.getAsJsonArray("variants")) {
						JsonObject variant = value.getAsJsonObject();
						fields(file, variant, Set.of("threshold", "block"), "portal.stability.variant");
					}
				}
				if (portal.stability.variants != null) {
					for (Portal.Stability.Variant variant : portal.stability.variants) {
						if (variant != null) block(file, variant.block);
					}
				}
			}
		}
		if (definition.module().equals("block")) {
			JsonObject behaviour = object(json, "behaviour");
			if (behaviour.has("processing") || behaviour.has("showcase")) {
				// Bind only the new behaviours: unrelated adapters may resolve registries or templates.
				Block block = new Block();
				block.block_type = string(json, "block_type", "block");
				block.behaviour = BaseGson.GSON.fromJson(behaviour, Block.Behaviour.class);
				SlottedBlockLogic.validate(block);
				if (block.behaviour.processing != null) {
					JsonObject processing = behaviour.getAsJsonObject("processing");
					fields(file, processing, Set.of("type", "input_slots", "speed", "requires_fuel", "recipes", "fuels",
							"keep_progress", "working_sound", "finished_sound", "sound_interval", "working_particle",
							"comparator", "gui", "automation", "redstone"), "behaviour.processing");
					if (processing.has("automation")) fields(file, object(processing, "automation"),
							Set.of("enabled", "top", "bottom", "front", "back", "left", "right"), "processing.automation");
					for (JsonElement value : processing.getAsJsonArray("recipes")) {
						JsonObject recipe = value.getAsJsonObject();
						fields(file, recipe, Set.of("id", "inputs", "output", "ticks", "experience"), "recipe");
						for (JsonElement input : recipe.getAsJsonArray("inputs")) {
							fields(file, input.getAsJsonObject(), Set.of("item", "tag", "count"), "recipe input");
						}
						fields(file, recipe.getAsJsonObject("output"), Set.of("item", "count"), "recipe output");
					}
					for (var recipe : block.behaviour.processing.recipes) {
						for (var input : recipe.inputs) {
							item(file, input.item);
						}
						item(file, recipe.output.item);
					}
					for (var fuel : block.behaviour.processing.fuels) {
						item(file, fuel.item);
						item(file, fuel.remainder);
					}
					if (processing.has("fuels")) {
						for (JsonElement fuel : processing.getAsJsonArray("fuels")) {
							fields(file, fuel.getAsJsonObject(), Set.of("item", "ticks", "remainder"), "fuel");
						}
					}
					if (processing.has("gui")) {
						JsonObject gui = processing.getAsJsonObject("gui");
						fields(file, gui, Set.of("title", "show_labels", "colors", "progress", "fuel_gauge", "slots"), "processing.gui");
						if (gui.has("slots") && gui.get("slots").isJsonArray()) {
							for (JsonElement slot : gui.getAsJsonArray("slots")) {
								fields(file, slot.getAsJsonObject(), Set.of("x", "y"), "processing.gui.slots");
							}
						}
						if (gui.has("colors")) {
							fields(file, gui.getAsJsonObject("colors"), Set.of("border", "panel", "slot_border", "slot",
									"text", "progress_track", "progress_fill", "fuel"), "processing.gui.colors");
						}
						for (String bar : List.of("progress", "fuel_gauge")) {
							if (gui.has(bar)) {
								fields(file, gui.getAsJsonObject(bar), Set.of("x", "y", "width", "height"), "processing.gui." + bar);
							}
						}
					}
				}
				if (block.behaviour.showcase != null) {
					for (JsonElement slot : behaviour.getAsJsonArray("showcase")) {
						fields(file, slot.getAsJsonObject(), Set.of("offset", "scale", "rotation", "rotation_degrees",
								"type", "filter_items", "filter_tags", "filterItems", "filterTags",
								"place_sound", "take_sound"), "showcase");
					}
					for (var slot : block.behaviour.showcase) {
						if (slot.filterItems != null) {
							slot.filterItems.forEach(id -> item(file, id));
						}
					}
				}
			}
		}
		if (definition.module().equals("world/pattern")) {
			fields(file, json, Set.of("name", "pattern", "keys", "anchor", "activator", "consume_activator",
					"consume_pattern", "replace_with", "rotate", "cost", "offerings", "events", "feedback_particles"), "pattern");
			Pattern pattern = BaseGson.GSON.fromJson(json, Pattern.class);
			pattern.validate();
			validatePatternShape(file, pattern);
			if (json.has("offerings")) {
				for (JsonElement offering : json.getAsJsonArray("offerings")) {
					fields(file, offering.getAsJsonObject(), Set.of("key", "slot", "item", "tag", "count", "consume"), "offering");
				}
			}
			item(file, pattern.activator);
			for (var offering : pattern.offerings) {
				item(file, offering.item);
			}
			if (pattern.keys != null) {
				for (String reference : pattern.keys.values()) {
					if (reference != null && !reference.startsWith("#")) {
						Identifier id = Identifier.parse(reference);
						if (!blocks.contains(id)) {
							error(file, "Unknown pattern block " + id);
						}
					}
				}
			}
		}
		JsonObject rendering = object(json, "rendering");
		for (String key : List.of("model", "item_model")) {
			JsonElement model = rendering.get(key);
			if (model != null && model.isJsonPrimitive() && model.getAsJsonPrimitive().isString()) {
				Identifier id = Identifier.parse(model.getAsString());
				Identifier resource = Identifier.fromNamespaceAndPath(id.getNamespace(), "models/" + id.getPath() + ".json");
				if (!assets.contains(resource)) {
					warning(file, "Model is absent from pack files and currently loaded resources: " + id);
				}
			}
		}
	}

	/**
	 * Checks a world event's own settings. Stages, waves and rewards are left to the loader: they are
	 * deeply nested and already reject what they cannot use.
	 */
	private void validateWorldEvent(Path file, JsonObject json) {
		fields(file, json, Set.of("name", "bar", "radius", "stages", "cancel_when_empty", "time_limit",
				"unique", "cooldown", "fail_when", "rewards", "events", "start_when", "arena", "persist"), "event");
		var event = BaseGson.GSON.fromJson(json, io.github.vampirestudios.obsidian.api.obsidian.world.WorldEvent.class);
		event.validateObjectives();
		for (int index = 0; index < event.stages.size(); index++) {
			var stage = event.stages.get(index);
			JsonObject stageJson = json.getAsJsonArray("stages").get(index).getAsJsonObject();
			String context = "stages[" + index + "]";
			fields(file, stageJson, Set.of("name", "advance_when", "until", "on_enter", "on_exit", "wave", "repeat", "bar"), context);
			if (stage.advanceWhen == null) continue;
			JsonObject advance = object(stageJson, stageJson.has("advance_when") ? "advance_when" : "until");
			fields(file, advance, Set.of("duration", "kills", "wave_cleared", "cleared", "objectives"), context + ".advance_when");
			for (int objectiveIndex = 0; objectiveIndex < stage.advanceWhen.objectives.size(); objectiveIndex++) {
				var objective = stage.advanceWhen.objectives.get(objectiveIndex);
				JsonObject value = advance.getAsJsonArray("objectives").get(objectiveIndex).getAsJsonObject();
				Set<String> allowed = new HashSet<>(Set.of("id", "type", "x", "y", "z"));
				switch (objective.type) {
					case DELIVERY -> allowed.addAll(Set.of("item", "tag", "count"));
					case HOLD_AREA -> allowed.addAll(Set.of("ticks", "radius", "min_players", "continuous"));
					case ACTIVATE_PATTERN -> allowed.addAll(Set.of("pattern", "count", "radius"));
					case PROCESSING -> allowed.addAll(Set.of("station", "recipe", "count", "radius"));
				}
				fields(file, value, allowed, context + ".objectives[" + objectiveIndex + "] (" + objective.id + ")");
				item(file, objective.item);
				if (objective.pattern != null && !definitionExists("world/pattern", objective.pattern))
					error(file, context + " objective " + objective.id + ": unknown pattern " + objective.pattern);
				if (objective.type == io.github.vampirestudios.obsidian.api.obsidian.world.EventObjective.Type.PROCESSING) {
					block(file, objective.station);
					Definition station = definitions.stream().filter(candidate -> candidate.module().equals("block")
							&& candidate.id().equals(objective.station.toString())).findFirst().orElse(null);
					if (station == null) error(file, context + " objective " + objective.id + ": station needs an Obsidian block definition");
					else {
						JsonObject processing = object(object(station.json(), "behaviour"), "processing");
						boolean recipeFound = processing.has("recipes") && processing.get("recipes").isJsonArray()
								&& java.util.stream.StreamSupport.stream(processing.getAsJsonArray("recipes").spliterator(), false)
								.anyMatch(recipe -> recipe.isJsonObject() && objective.recipe.equals(string(recipe.getAsJsonObject(), "id", "")));
						if (!recipeFound) {
							if (station.json().has("template")) warning(file, context + " objective " + objective.id
									+ ": recipe may be inherited; check template for " + objective.recipe);
							else error(file, context + " objective " + objective.id + ": recipe " + objective.recipe
									+ " is absent from " + station.file());
						}
					}
				}
			}
		}

		if (json.has("start_when")) {
			JsonObject when = object(json, "start_when");
			fields(file, when, Set.of("dimensions", "biomes", "time_of_day", "weather", "min_players",
					"check_interval", "chance"), "event.start_when");
			weather(file, when, "start_when");
			if (when.has("time_of_day")) {
				fields(file, object(when, "time_of_day"), Set.of("min", "max"), "event.start_when.time_of_day");
			}
			if (when.has("chance")) {
				double chance = when.get("chance").getAsDouble();
				if (chance <= 0 || chance > 1) error(file, "start_when.chance must be above 0 and at most 1");
			}
			if (when.has("check_interval") && when.get("check_interval").getAsInt() < 1) {
				error(file, "start_when.check_interval must be at least 1 tick");
			}
		}

		if (json.has("arena")) {
			JsonObject arena = object(json, "arena");
			fields(file, arena, Set.of("weather", "sealed", "leeway"), "event.arena");
			weather(file, arena, "arena");
		}
	}

	private void validatePatternShape(Path file, Pattern pattern) {
		if (pattern.isEmpty() || pattern.keys == null) {
			error(file, "Pattern needs a non-empty shape and keys object");
			return;
		}
		Set<String> used = new HashSet<>();
		for (var layer : pattern.pattern) {
			if (layer == null) continue;
			for (String row : layer) {
				if (row == null) continue;
				for (char key : row.toCharArray()) {
					if (key != ' ' && key != '_') used.add(String.valueOf(key));
				}
			}
		}
		for (String key : used) if (!pattern.keys.containsKey(key))
			error(file, "Pattern uses '" + key + "' with no keys entry; add the required block id or #tag");
		if (used.isEmpty()) error(file, "Pattern needs at least one block cell to click");
		if (pattern.anchor != null && (pattern.anchor.length() != 1 || !used.contains(pattern.anchor)))
			error(file, "anchor must name one non-empty cell used in the shape");
		block(file, pattern.replaceWith);
		if (pattern.cost != null) {
			if (pattern.cost.experienceLevels < 0) error(file, "cost.experience_levels cannot be negative");
			if (pattern.cost.items == null) error(file, "cost.items must be a list");
			else for (var cost : pattern.cost.items) {
				if (cost == null || cost.item == null || cost.count < 1) error(file, "Every cost item needs an item id and positive count");
				else item(file, cost.item);
			}
		}
		for (var offering : pattern.offerings) {
			String blockId = pattern.keys.get(offering.key);
			if (blockId == null || blockId.startsWith("#")) continue;
			Definition display = definitions.stream().filter(candidate -> candidate.module().equals("block")
					&& candidate.id().equals(blockId)).findFirst().orElse(null);
			if (display == null) {
				error(file, "Offering key '" + offering.key + "' needs an Obsidian display block; " + blockId + " has no definition");
				continue;
			}
			JsonObject behavior = object(display.json(), "behaviour");
			JsonElement slots = behavior.get("showcase");
			if (slots == null && display.json().has("template")) continue;
			if (behavior.has("processing") || slots == null || !slots.isJsonArray() || offering.slot >= slots.getAsJsonArray().size()) {
				error(file, "Offering key '" + offering.key + "' requests display slot " + offering.slot
						+ "; declare that showcase slot in " + display.file());
			}
		}
	}

	private void weather(Path file, JsonObject owner, String context) {
		if (!owner.has("weather")) return;
		String value = string(owner, "weather", "ANY");
		if (!Set.of("ANY", "CLEAR", "RAIN", "THUNDER").contains(value)) {
			error(file, context + ".weather must be ANY, CLEAR, RAIN or THUNDER");
		}
	}

	private void validateAsset(Asset asset) {
		if (asset.path().startsWith("models/")) {
			JsonObject model = asset.json();
			if (model.has("parent")) {
				String parent = model.get("parent").getAsString();
				if (!parent.startsWith("builtin/") && !parent.startsWith("minecraft:builtin/")) {
					assetReference(asset.file(), parent, "models/", ".json");
				}
			}
			for (JsonElement texture : object(model, "textures").asMap().values()) {
				if (texture.isJsonPrimitive() && !texture.getAsString().startsWith("#")) {
					assetReference(asset.file(), texture.getAsString(), "textures/", ".png");
				}
			}
		} else if (asset.path().startsWith("blockstates/") || asset.path().startsWith("items/")) {
			modelReferences(asset.file(), asset.json());
		}
	}

	private void modelReferences(Path file, JsonElement element) {
		if (element.isJsonObject()) {
			for (var entry : element.getAsJsonObject().entrySet()) {
				JsonElement value = entry.getValue();
				if (entry.getKey().equals("model") && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
					assetReference(file, value.getAsString(), "models/", ".json");
				} else {
					modelReferences(file, value);
				}
			}
		} else if (element.isJsonArray()) {
			for (JsonElement child : element.getAsJsonArray()) {
				modelReferences(file, child);
			}
		}
	}

	private void assetReference(Path file, String reference, String directory, String extension) {
		Identifier id = Identifier.parse(reference);
		Identifier resource = Identifier.fromNamespaceAndPath(id.getNamespace(), directory + id.getPath() + extension);
		if (!assets.contains(resource)) {
			warning(file, "Resource is absent from pack files and currently loaded resources: " + resource);
		}
	}

	private void dependencies(Pack pack, Map<String, Pack> namespaces) {
		for (String kind : List.of("requires", "breaks", "optional")) {
			if (!pack.info().has(kind)) {
				continue;
			}
			try {
				for (JsonElement group : pack.info().getAsJsonArray(kind)) {
					for (var entry : group.getAsJsonObject().entrySet()) {
						JsonObject rule = entry.getValue().getAsJsonObject();
						String type = string(rule, "type", "ADDON");
						if (!type.equals("ADDON") && !type.equals("MOD")) {
							throw new IllegalArgumentException("Dependency type must be MOD or ADDON");
						}
						Pack dependency = namespaces.get(entry.getKey());
						String version = type.equals("MOD") ? environment.mods().get(entry.getKey())
								: dependency == null ? null : dependency.version();
						VersionPredicate predicate = VersionPredicate.parse(string(rule, "version", "*"));
						boolean matches = version != null && predicate.test(Version.parse(version));
						if (kind.equals("requires") && !matches || kind.equals("breaks") && matches) {
							error(pack.metadata(), "Unsatisfied " + kind + " dependency " + entry.getKey() + " (found " + version + ")");
						} else if (kind.equals("optional") && version != null && !matches) {
							warning(pack.metadata(), "Optional dependency has an incompatible version: " + entry.getKey());
						}
					}
				}
			} catch (Exception exception) {
				error(pack.metadata(), kind + ": " + exception.getMessage());
			}
		}
	}

	private static JsonObject readObject(Path file) throws IOException {
		if (Files.size(file) > MAX_DEFINITION_BYTES) {
			throw new IOException("Definition exceeds validation's 4 MiB limit");
		}
		return AddonFormats.readObject(null, file.toFile());
	}

	private static JsonObject object(JsonObject parent, String key) {
		return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
	}

	private static String string(JsonObject object, String key, String fallback) {
		return object.has(key) ? object.get(key).getAsString() : fallback;
	}

	private void fields(Path file, JsonObject object, Set<String> allowed, String context) {
		for (String field : object.keySet()) {
			if (!allowed.contains(field)) {
				warning(file, "Unknown " + context + " field: " + field);
			}
		}
	}

	private void item(Path file, Identifier id) {
		if (id != null && !items.contains(id)) {
			error(file, "Unknown item " + id);
		}
	}

	private void block(Path file, Identifier id) {
		if (id != null && !blocks.contains(id)) {
			error(file, "Unknown block " + id);
		}
	}

	private void validateEventReferences(Path file, JsonElement element) {
		if (element.isJsonObject()) {
			JsonObject object = element.getAsJsonObject();
			if (object.has("action") && object.get("action").isJsonPrimitive()
					&& object.get("action").getAsJsonPrimitive().isString()) {
				String action = object.get("action").getAsString();
				if (Set.of("start_event", "advance_event", "stop_event").contains(action)) {
					if (!object.has("event") || !object.get("event").isJsonPrimitive()) {
						error(file, "Event action \"" + action + "\" is missing its event id");
					} else {
						String rawEvent = object.get("event").getAsString();
						try {
							Identifier event = Identifier.parse(rawEvent);
							if (!definitionExists("world/event", event)) {
								error(file, "Unknown world event " + event);
							}
						} catch (Exception exception) {
							error(file, "Invalid world event id " + rawEvent);
						}
					}
				} else if (action.equals("open_portal")) {
					if (!object.has("portal") || !object.get("portal").isJsonPrimitive()) {
						error(file, "open_portal action is missing its portal id");
					} else {
						String rawPortal = object.get("portal").getAsString();
						try {
							Identifier portal = Identifier.parse(rawPortal);
							if (!definitionExists("world/portal", portal)) {
								error(file, "Unknown portal " + portal);
							}
						} catch (Exception exception) {
							error(file, "Invalid portal id " + rawPortal);
						}
					}
				} else if (action.equals("set_portal_stability") && (!object.has("value")
						|| !object.get("value").isJsonPrimitive() || !object.get("value").getAsJsonPrimitive().isNumber())) {
					error(file, "set_portal_stability action needs a numeric value");
				}
			}
			for (JsonElement child : object.asMap().values()) {
				validateEventReferences(file, child);
			}
		} else if (element.isJsonArray()) {
			for (JsonElement child : element.getAsJsonArray()) {
				validateEventReferences(file, child);
			}
		}
	}

	private boolean definitionExists(String module, Identifier id) {
		String expected = id.toString();
		return definitions.stream().anyMatch(definition -> definition.module().equals(module)
				&& definition.id().equals(expected));
	}

	private void error(Path file, Exception exception) {
		error(file, exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
	}

	private void error(Path file, String message) {
		issues.add(new Issue(Severity.ERROR, file, message));
	}

	private void warning(Path file, String message) {
		issues.add(new Issue(Severity.WARNING, file, message));
	}
}
