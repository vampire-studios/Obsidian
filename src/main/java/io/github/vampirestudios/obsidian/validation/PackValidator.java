package io.github.vampirestudios.obsidian.validation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.menu.CustomMenuConfig;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.world.Pattern;
import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import io.github.vampirestudios.obsidian.configPack.AddonPackSource;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ContainerLogic;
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
		// An item's, a block's or a crate block's: the same format wherever it is written.
		if (json.has("menu_config") && json.get("menu_config").isJsonObject()) {
			validateMenuConfig(file, json.getAsJsonObject("menu_config"));
		}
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
			if (behaviour.has("processing") || behaviour.has("showcase") || behaviour.has("container")) {
				// Bind only the new behaviours: unrelated adapters may resolve registries or templates.
				Block block = new Block();
				block.block_type = string(json, "block_type", "block");
				block.behaviour = BaseGson.GSON.fromJson(behaviour, Block.Behaviour.class);
				SlottedBlockLogic.validate(block);
				if (block.behaviour.container != null && behaviour.getAsJsonObject("container").has("gui")) {
					guiFields(file, behaviour.getAsJsonObject("container").getAsJsonObject("gui"), "container.gui");
					// Reports a preset that names nothing, and anything the look places outside the screen.
					ContainerLogic.strictStyle(block.behaviour.container,
							ContainerLogic.slotCount(block.behaviour.container));
				}
				if (block.behaviour.processing != null) {
					JsonObject processing = behaviour.getAsJsonObject("processing");
					fields(file, processing, Set.of("type", "input_slots", "output_slots", "speed", "requires_fuel", "recipes", "fuels",
							"recipe_selection", "selection_mode",
							"keep_progress", "working_sound", "finished_sound", "sound_interval", "working_particle",
							"comparator", "gui", "automation", "redstone"), "behaviour.processing");
					if (processing.has("automation")) fields(file, object(processing, "automation"),
							Set.of("enabled", "top", "bottom", "front", "back", "left", "right"), "processing.automation");
					// A station whose recipes all come from data packs leaves the list out.
					JsonArray declared = processing.has("recipes") && processing.get("recipes").isJsonArray()
							? processing.getAsJsonArray("recipes") : new JsonArray();
					for (JsonElement value : declared) {
						// A recipe named by id or tag is a string, with no fields of its own to check here.
						if (!value.isJsonObject()) continue;
						JsonObject recipe = value.getAsJsonObject();
						fields(file, recipe, Set.of("id", "input", "inputs", "result", "results", "output", "ticks", "experience"), "recipe");
						// A singular names one entry, and a plural may be one entry too rather than a list.
						for (JsonElement input : entries(recipe, "inputs", "input")) {
							if (input.isJsonObject()) fields(file, input.getAsJsonObject(), Set.of("item", "id", "tag", "count"), "recipe input");
						}
						for (JsonElement result : entries(recipe, "results", "result", "output")) {
							if (result.isJsonObject()) {
								fields(file, result.getAsJsonObject(), Set.of("id", "item", "count", "components", "chance"), "recipe result");
							}
						}
					}
					for (var recipe : block.behaviour.processing.recipeList()) {
						for (var input : recipe.inputs) {
							item(file, input.item);
						}
						for (var result : recipe.results) {
							if (result != null) item(file, result.itemId());
						}
					}
					for (var fuel : block.behaviour.processing.fuels) {
						item(file, fuel.item);
						item(file, fuel.remainder == null ? null : fuel.remainder.itemId());
					}
					if (processing.has("fuels")) {
						for (JsonElement fuel : processing.getAsJsonArray("fuels")) {
							if (fuel.isJsonObject()) fields(file, fuel.getAsJsonObject(),
									Set.of("item", "id", "tag", "ticks", "speed_multiplier", "remainder"), "fuel");
						}
					}
					if (processing.has("gui")) {
						guiFields(file, processing.getAsJsonObject("gui"), "processing.gui");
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
					fields(file, offering.getAsJsonObject(), Set.of("key", "slot", "id", "item", "tag", "count", "consume"), "offering");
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
						// Not written on the station is not the same as missing: it may be named from a recipe file,
						// inherited from a template, or added by a data pack, none of which can be seen from here.
						if (!recipeFound) warning(file, context + " objective " + objective.id + ": recipe " + objective.recipe
								+ " is not written on " + station.file() + "; make sure a recipe file, template or data pack gives the station a recipe with that id");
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

	/** A recipe's entries under a plural or any of its singulars, a lone entry counting as a list of one. */
	private static List<JsonElement> entries(JsonObject recipe, String plural, String... singulars) {
		List<JsonElement> entries = new ArrayList<>();
		List<String> names = new ArrayList<>(List.of(singulars));
		names.add(plural);
		for (String name : names) {
			JsonElement written = recipe.get(name);
			if (written == null) continue;
			if (written.isJsonArray()) written.getAsJsonArray().forEach(entries::add);
			else entries.add(written);
		}
		return entries;
	}

	private static String string(JsonObject object, String key, String fallback) {
		return object.has(key) ? object.get(key).getAsString() : fallback;
	}

	/**
	 * Checks a crate or custom menu: its own fields, its loot pool, and the look it opens in. Written on items,
	 * on blocks and on crate blocks, all in the same shape.
	 */
	private void validateMenuConfig(Path file, JsonObject menu) {
		fields(file, menu, Set.of("title", "rows", "loot_pool", "gui", "storage"), "menu_config");
		if (menu.has("storage")) {
			if (menu.get("storage").isJsonObject()) {
				fields(file, menu.getAsJsonObject("storage"), Set.of("scope", "key"), "menu_config.storage");
			}
			// Reports a scope that is neither player nor shared, and a key that is not an id.
			BaseGson.GSON.fromJson(menu.get("storage"), io.github.vampirestudios.obsidian.api.obsidian.menu.MenuStorage.class);
			if (menu.has("loot_pool")) {
				warning(file, "menu_config has a loot_pool, which makes it a crate; a crate keeps nothing, so its storage is ignored");
			}
		}

		int rows = menu.has("rows") && menu.get("rows").isJsonPrimitive() ? menu.get("rows").getAsInt() : 3;
		if (rows < 1 || rows > 9) {
			warning(file, "menu_config.rows is " + rows + "; it is clamped to 1-9, so the menu will not be the size asked for");
		}
		int slots = Math.clamp(rows, 1, 9) * 9;

		if (menu.has("gui")) {
			guiFields(file, menu.getAsJsonObject("gui"), "menu_config.gui");
			CustomMenuConfig config = BaseGson.GSON.fromJson(menu, CustomMenuConfig.class);
			// Reports a preset that names nothing, and anything the look places outside the screen.
			config.style().validate(slots, ScreenStyle.WIDTH, ScreenStyle.containerHeight(slots));
		}
		if (!menu.has("loot_pool") || !menu.get("loot_pool").isJsonObject()) return;

		JsonObject pool = menu.getAsJsonObject("loot_pool");
		fields(file, pool, Set.of("mode", "rolls", "unique", "consume", "entries", "reveal_ticks", "reveal_sound",
				"reward_slots", "reveal_order", "open_sound", "finish_sound", "loot_table", "preview_items"),
				"menu_config.loot_pool");

		for (JsonElement entry : pool.has("entries") && pool.get("entries").isJsonArray()
				? pool.getAsJsonArray("entries") : new JsonArray()) {
			if (entry.isJsonObject()) {
				fields(file, entry.getAsJsonObject(), Set.of("item", "weight", "chance", "min_count", "max_count",
						"reveal_sound"), "menu_config.loot_pool entry");
			}
		}

		if (pool.has("reward_slots") && pool.get("reward_slots").isJsonArray()) {
			for (JsonElement slot : pool.getAsJsonArray("reward_slots")) {
				int index = slot.isJsonPrimitive() ? slot.getAsInt() : -1;
				if (index < 0 || index >= slots) {
					warning(file, "menu_config.loot_pool.reward_slots names slot " + index + ", which is outside a "
							+ rows + "-row menu; that reward falls back to the next free slot");
				}
			}
		}
		if (pool.has("loot_table") && pool.has("entries") && pool.get("entries").isJsonArray()
				&& !pool.getAsJsonArray("entries").isEmpty()) {
			warning(file, "menu_config.loot_pool names a loot_table, so its entries are never rolled");
		}
	}

	/**
	 * Checks the field names of a screen style, wherever one is written — a station's {@code gui}, a container
	 * block's, a crate's — since every screen Obsidian draws takes the same fields.
	 *
	 * @param where what to call it in a report, such as {@code "processing.gui"}
	 */
	private void guiFields(Path file, JsonObject gui, String where) {
		fields(file, gui, Set.of("preset", "style", "title", "show_labels", "frame", "bevel", "large_result", "colors", "textures", "progress", "fuel_gauge", "slots",
				"book_button", "recipe_book", "selection", "frames", "slot_styles", "labels", "text_shadow",
				"selection_markers", "cost_marker", "size", "inventory", "animation"), where);
		if (gui.has("size")) {
			fields(file, gui.getAsJsonObject("size"), Set.of("width", "height"), where + ".size");
		}
		if (gui.has("inventory")) {
			fields(file, gui.getAsJsonObject("inventory"), Set.of("x", "y"), where + ".inventory");
		}
		if (gui.has("animation")) {
			fields(file, gui.getAsJsonObject("animation"), Set.of("waiting", "landing", "landing_millis",
					"cycle_millis", "ring"), where + ".animation");
		}
		if (gui.has("frames")) {
			fields(file, gui.getAsJsonObject("frames"), Set.of("panel", "slot", "button"), where + ".frames");
		}
		if (gui.has("slot_styles")) {
			JsonObject styles = gui.getAsJsonObject("slot_styles");
			fields(file, styles, Set.of("input", "fuel", "output", "inventory", "contents"), where + ".slot_styles");
			for (var style : styles.entrySet()) {
				fields(file, style.getValue().getAsJsonObject(), Set.of("border", "edge", "fill", "texture", "large_texture", "empty_icon"),
						where + ".slot_styles." + style.getKey());
			}
		}
		if (gui.has("labels")) {
			JsonObject labels = gui.getAsJsonObject("labels");
			fields(file, labels, Set.of("inputs", "result", "fuel"), where + ".labels");
			for (var label : labels.entrySet()) {
				if (!label.getValue().isJsonNull()) fields(file, label.getValue().getAsJsonObject(), Set.of("x", "y"),
						where + ".labels." + label.getKey());
			}
		}
		if (gui.has("slots") && gui.get("slots").isJsonArray()) {
			for (JsonElement slot : gui.getAsJsonArray("slots")) {
				fields(file, slot.getAsJsonObject(), Set.of("x", "y"), where + ".slots");
			}
		}
		if (gui.has("colors")) {
			fields(file, gui.getAsJsonObject("colors"), Set.of("border", "panel", "slot_border", "slot",
					"text", "progress_track", "progress_fill", "fuel", "panel_edge", "slot_edge", "text_secondary",
					"button", "button_hovered", "button_selected", "fuel_track", "button_selected_hovered",
					"selection_outline", "button_unavailable", "cost_available", "cost_unavailable", "panel_highlight"), where + ".colors");
		}
		if (gui.has("textures")) {
			fields(file, gui.getAsJsonObject("textures"), Set.of("panel", "slot", "large_slot", "recess",
					"progress", "progress_empty", "fuel", "fuel_empty", "button", "button_hovered",
					"button_selected", "scroller", "scroller_disabled", "button_selected_hovered", "button_unavailable"), where + ".textures");
		}
		for (String bar : List.of("progress", "fuel_gauge")) {
			if (gui.has(bar)) {
				fields(file, gui.getAsJsonObject(bar), Set.of("x", "y", "width", "height"), where + "." + bar);
			}
		}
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
