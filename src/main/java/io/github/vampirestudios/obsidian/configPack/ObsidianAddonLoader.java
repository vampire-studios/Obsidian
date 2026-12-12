package io.github.vampirestudios.obsidian.configPack;

import com.google.common.base.Joiner;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.RegistryHelper;
import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.scripting.ScriptManager;
import io.github.vampirestudios.obsidian.api.scripting.ScriptParser;
import io.github.vampirestudios.obsidian.api.scripting.ScriptParser.ParamDef;
import io.github.vampirestudios.obsidian.network.ContentPackSyncManager;
import io.github.vampirestudios.obsidian.network.ContentPackSyncNetworking;
import io.github.vampirestudios.obsidian.registry.Registries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import io.github.vampirestudios.obsidian.utils.Utils;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.*;
import net.minecraft.commands.arguments.coordinates.*;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

public class ObsidianAddonLoader {
	public static final File OBSIDIAN_ADDON_DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("obsidian_addons").toFile();
	public static final File SERVER_OBSIDIAN_ADDON_DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("server_obsidian_addons").toFile();
	public static final Registry<IAddonPack> OBSIDIAN_ADDONS = FabricRegistryBuilder.create(IAddonPack.class, Const.id("obsidian_addons")).buildAndRegister();
	public static final int SCHEMA_VERSION = 5;
	private static final Map<String, ScriptManager> managers = new HashMap<>();
	private static final Map<String, io.github.vampirestudios.obsidian.scripting.std.ObsPackRuntime> OBS_PACKS = new HashMap<>();
	public static RegistryHelper REGISTRY_HELPER;

	public static void loadDefaultObsidianAddons() {
		if (!OBSIDIAN_ADDON_DIRECTORY.exists())
			createObsidianAddonsFolder();
		if (!SERVER_OBSIDIAN_ADDON_DIRECTORY.exists())
			SERVER_OBSIDIAN_ADDON_DIRECTORY.mkdirs();
	}

	/**
	 * Metadata discovery for the existing sync receiver; this does not initialize late registry content.
	 * Do not call at startup: cached packs belong to their server session, not every world.
	 */
	public static void loadServerObsidianAddons() {
		discoverPacks(SERVER_OBSIDIAN_ADDON_DIRECTORY);
	}

	private static void discoverPacks(File directory) {
		File[] entries = directory.listFiles();
		if (entries == null) return;
		Arrays.sort(entries, Comparator.comparing(File::getName));

		Path cacheDirectory = cacheDirectoryFor(directory);
		Set<Path> liveRoots = new HashSet<>();
		for (File entry : entries) {
			AddonPackSource source = register(entry, "addon.info.pack", "addon.info.json", cacheDirectory);
			if (source != null) liveRoots.add(source.root());
		}
		AddonPackSource.pruneCache(cacheDirectory, liveRoots);
	}

	/**
	 * Each pack directory gets its own cache subdirectory. The addon and server-sync directories are
	 * scanned at different times, so a shared cache would let one prune the other's live entries.
	 */
	private static Path cacheDirectoryFor(File sourceDirectory) {
		return FabricLoader.getInstance().getGameDir().resolve(".obsidian").resolve("pack-cache")
				.resolve(sourceDirectory.getName());
	}

	/** Returns the resolved pack source, or null when nothing usable was extracted. */
	public static AddonPackSource register(File file, String legacyFile, String newFile, Path cacheDirectory) {
		if (!file.isDirectory() && !(file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".zip"))) return null;
		AddonPackSource source;
		try {
			source = AddonPackSource.open(file.toPath(), cacheDirectory);
		} catch (Exception e) {
			Obsidian.LOGGER.error("Failed to open obsidian addon from {}", file, e);
			return null;
		}
		try {
			File root = source.root().toFile();
			File legacyPackInfoFile = new File(root, legacyFile);
			File newPackInfoFile = AddonFormats.resolve(root, AddonFormats.baseName(newFile));
			if (!legacyPackInfoFile.isFile() && !newPackInfoFile.isFile()) {
				File nested = findNestedPackRoot(root, legacyFile, newFile);
				if (nested == null) {
					Obsidian.LOGGER.warn("Skipping addon {}: no addon info file at the pack root", source.origin());
					// Still live: the extraction succeeded, so keep it rather than redoing it every launch.
					return source;
				}
				Obsidian.LOGGER.warn("Addon {} is wrapped in an extra '{}' directory; loading from inside it. "
						+ "Put the info file at the pack root instead.", source.origin(), nested.getName());
				root = nested;
				legacyPackInfoFile = new File(root, legacyFile);
				newPackInfoFile = AddonFormats.resolve(root, AddonFormats.baseName(newFile));
			}
			if (!legacyPackInfoFile.isFile()) {
				ObsidianAddonInfo info = AddonFormats.read(newPackInfoFile, ObsidianAddonInfo.class);
				if (info != null && info.serverSync) {
					Obsidian.LOGGER.warn("Ignoring disabled server_sync flag for addon {}; loading it as a normal addon", source.origin());
				}
			}
			File fabricModJson = new File(root, "fabric.mod.json");
			Utils.registerAddon(legacyPackInfoFile, newPackInfoFile,
					fabricModJson.isFile() ? Optional.of(fabricModJson) : Optional.empty(), source.defaultFolderName());
		} catch (Exception e) {
			Obsidian.LOGGER.error("Failed to load obsidian addon from {}", file, e);
		}
		return source;
	}

	/**
	 * Handles the common packaging mistake of zipping a pack together with its enclosing folder.
	 * Only a single unambiguous directory qualifies, so a genuine pack root is never second-guessed.
	 */
	private static File findNestedPackRoot(File root, String legacyFile, String newFile) {
		File[] children = root.listFiles();
		if (children == null) return null;
		File onlyDirectory = null;
		for (File child : children) {
			String name = child.getName();
			// Archive tools add these next to the wrapper directory; they do not make the root ambiguous.
			if (name.startsWith(".") || name.equals("__MACOSX") || name.equals("Thumbs.db")) continue;
			if (!child.isDirectory() || onlyDirectory != null) return null;
			onlyDirectory = child;
		}
		if (onlyDirectory == null) return null;
		boolean hasInfo = new File(onlyDirectory, legacyFile).isFile()
				|| AddonFormats.resolve(onlyDirectory, AddonFormats.baseName(newFile)).isFile();
		return hasInfo ? onlyDirectory : null;
	}

	private static List<Path> findObsRoots(Path packRoot, String namespace) {
		List<Path> roots = new ArrayList<>();
		// preferred canonical folder names (pick your favorite and remove others)
		Path r1 = packRoot.resolve("obs");
		Path r2 = packRoot.resolve("scripts");
		Path r3 = packRoot.resolve("content").resolve(namespace).resolve("obs");
		if (java.nio.file.Files.isDirectory(r1)) roots.add(r1);
		if (java.nio.file.Files.isDirectory(r2)) roots.add(r2);
		if (java.nio.file.Files.isDirectory(r3)) roots.add(r3);
		return roots;
	}

	public static void loadObsidianAddons() {
		ContentPackSyncManager.reset();
		discoverPacks(OBSIDIAN_ADDON_DIRECTORY);

		String moduleText;
		if (OBSIDIAN_ADDONS.keySet().size() > 1) {
			moduleText = "Loading {} obsidian addons:";
		} else {
			moduleText = "Loading {} obsidian addon:";
		}

		Obsidian.LOGGER.info(moduleText, OBSIDIAN_ADDONS.keySet().size());

		for (IAddonPack pack : OBSIDIAN_ADDONS) {
			String name;
			String folderName;
			String id;
			String format;
			String version;
			if (pack.getConfigPackInfo() instanceof LegacyObsidianAddonInfo legacyObsidianAddonInfo) {
				name = legacyObsidianAddonInfo.displayName;
				folderName = legacyObsidianAddonInfo.folderName;
				id = legacyObsidianAddonInfo.namespace;
				format = "obsidian";
				if (legacyObsidianAddonInfo.version != null && !legacyObsidianAddonInfo.version.isEmpty()) {
					version = legacyObsidianAddonInfo.version;
				} else {
					version = String.valueOf(legacyObsidianAddonInfo.addonVersion);
				}
			} else {
				ObsidianAddonInfo addonInfo = (ObsidianAddonInfo) pack.getConfigPackInfo();
				name = addonInfo.addon.name;
				folderName = addonInfo.addon.folderName;
				id = addonInfo.addon.id;
				format = addonInfo.addon.format;
				version = addonInfo.addon.version != null ? addonInfo.addon.version : "";
			}

			Obsidian.LOGGER.info(" - {}", name);

			Path packRoot = pack.getFile().toPath().toAbsolutePath().getParent();
			ContentPackSyncManager.registerPack(id, version, format, folderName, packRoot);

			String path = packRoot.resolve("content").resolve(id).toString();
			REGISTRY_HELPER = RegistryHelper.createRegistryHelper(id);

			try {
				Registries.ADDON_MODULE_REGISTRY.forEach(addonModule -> loadAddonModule(pack, new BasicAddonInfo(id, path, format), addonModule));
			} catch (Exception throwable) {
				throwable.printStackTrace();
			}

			ScriptManager mgr = new ScriptManager(packRoot);
			try {
				mgr.loadAll();
				mgr.registerFabricEvents();
				managers.put(id, mgr);
			} catch (IOException _) {
			}

			Path scriptsRoot = packRoot.resolve("scripts");
			if (java.nio.file.Files.isDirectory(scriptsRoot)) {
				var runtime = new io.github.vampirestudios.obsidian.scripting.std.ObsPackRuntime(scriptsRoot);
				try {
					runtime.loadAll();         // parse all *.obs
					runtime.registerEvents();  // hook Fabric events (join)
					runtime.armSchedules();    // start repeating tasks
					runtime.registerCommands();
					OBS_PACKS.put(id, runtime);
					Obsidian.LOGGER.info("Loaded {} .obs scripts for pack '{}'", runtime.scriptCount(), id);
				} catch (Exception ex) {
					Obsidian.LOGGER.error("Failed loading .obs for pack '{}': {}", id, ex.getMessage(), ex);
				}
			} else {
				Obsidian.LOGGER.debug("No .obs scripts folder for pack '{}'", id);
			}
		}

		registerCommands();
//		ContentPackSyncNetworking.initializeServerHandlers();
		// Register all custom commands
		CommandRegistrationCallback.EVENT.register((disp, _, _) -> {
			// for each pack-manager pair
			managers.forEach((_, mgr) -> {
				mgr.commandDefs.forEach((cmdName, def) -> {
					// 1) strip leading slash
					String literal = cmdName.startsWith("/") ? cmdName.substring(1) : cmdName;
					LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(literal);

					// 2) build the argument chain properly
					List<ArgumentBuilder<CommandSourceStack, ?>> nodes = getBuilders(def, root);

					// 3) count leading required (< >) params
					int minArgs = 0;
					for (ParamDef pd : def.params()) {
						if (pd.required()) minArgs++;
						else break;
					}

					// 4) attach executes() to every prefix â‰¥ minArgs
					for (int count = minArgs; count <= nodes.size(); count++) {
						ArgumentBuilder<CommandSourceStack, ?> target =
								(count == 0 ? root : nodes.get(count - 1));
						int finalCount = count;
						target.executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							ServerLevel world = ctx.getSource().getLevel();
							Map<String, String> eventVars = new HashMap<>();

							// extract exactly `finalCount` arguments by name & type
							for (int i = 0; i < finalCount; i++) {
								ParamDef pd = def.params().get(i);
								String name = pd.name();
								String val = switch (pd.type()) {
									case INTEGER, TIME -> String.valueOf(
											IntegerArgumentType.getInteger(ctx, name));
									case FLOAT -> String.valueOf(
											FloatArgumentType.getFloat(ctx, name));
									case BOOL -> String.valueOf(
											BoolArgumentType.getBool(ctx, name));
									case TEXT, WORD -> StringArgumentType.getString(ctx, name);
									case TEAM_COLOR -> TeamColorArgument.getTeamColor(ctx, name).toString();
									case HEX_COLOR -> String.valueOf(HexColorArgument.getHexColor(ctx, name));
									case ENTITY -> {
										var e = EntityArgument.getEntity(ctx, name);
										yield e.getUUID().toString();
									}
									case ENTITIES -> {
										var list = EntityArgument.getEntities(ctx, name);
										yield list.stream()
												.map(e2 -> e2.getUUID().toString())
												.collect(Collectors.joining(","));
									}
									case PLAYER -> {
										var p = EntityArgument.getPlayer(ctx, name);
										yield p.getGameProfile().name();
									}
									case PLAYERS -> {
										var pls = EntityArgument.getPlayers(ctx, name);
										yield pls.stream()
												.map(p2 -> p2.getGameProfile().name())
												.collect(Collectors.joining(","));
									}
									case GAME_MODE -> GameModeArgument.getGameMode(ctx, name).getName();
									case BLOCK_POS -> {
										var bp = BlockPosArgument.getLoadedBlockPos(ctx, name);
										yield bp.getX() + "," + bp.getY() + "," + bp.getZ();
									}
									case UUID -> UuidArgument.getUuid(ctx, name).toString();
									case ROTATION -> {
										var rot = RotationArgument.getRotation(ctx, name)
												.getRotation(ctx.getSource());
										yield rot.x + "," + rot.y;
									}
									case ANGLE -> String.valueOf(
											AngleArgument.getAngle(ctx, name));
									case SWIZZLE -> SwizzleArgument.getSwizzle(ctx, name).toString();
									case VEC2 -> {
										var v2 = Vec2Argument.getVec2(ctx, name);
										yield v2.x + "," + v2.y;
									}
									case VEC3 -> {
										var v3 = Vec3Argument.getVec3(ctx, name);
										yield v3.x + "," + v3.y + "," + v3.z;
									}
								};
								eventVars.put(name, val);
							}

							mgr.runCommand(cmdName, player, world, eventVars);
							return 1;
						});
					}

					// 5) register the command tree
					disp.register(root);
				});
			});
		});
	}

	private static @NotNull List<ArgumentBuilder<CommandSourceStack, ?>> getBuilders(ScriptParser.CommandDef def, LiteralArgumentBuilder<CommandSourceStack> root) {
		List<ArgumentBuilder<CommandSourceStack, ?>> nodes = new ArrayList<>();
		ArgumentBuilder<CommandSourceStack, ?> current = root;
		for (ParamDef pd : def.params()) {
			ArgumentBuilder<CommandSourceStack, ?> child = switch (pd.type()) {
				case INTEGER, TIME -> Commands.argument(pd.name(), IntegerArgument.integer());
				case FLOAT -> Commands.argument(pd.name(), FloatArgument.floatArg());
				case BOOL -> Commands.argument(pd.name(), BooleanArgument.bool());
				case TEXT -> Commands.argument(pd.name(), StringArgument.greedyString());
				case WORD -> Commands.argument(pd.name(), StringArgument.word());
				case TEAM_COLOR -> Commands.argument(pd.name(), TeamColorArgument.teamColor());
				case HEX_COLOR -> Commands.argument(pd.name(), HexColorArgument.hexColor());
				case ENTITY -> Commands.argument(pd.name(), EntityArgument.entity());
				case ENTITIES -> Commands.argument(pd.name(), EntityArgument.entities());
				case PLAYER -> Commands.argument(pd.name(), EntityArgument.player());
				case PLAYERS -> Commands.argument(pd.name(), EntityArgument.players());
				case GAME_MODE -> Commands.argument(pd.name(), GameModeArgument.gameMode());
				case BLOCK_POS -> Commands.argument(pd.name(), BlockPosArgument.blockPos());
				case UUID -> Commands.argument(pd.name(), UuidArgument.uuid());
				case ROTATION -> Commands.argument(pd.name(), RotationArgument.rotation());
				case ANGLE -> Commands.argument(pd.name(), AngleArgument.angle());
				case SWIZZLE -> Commands.argument(pd.name(), SwizzleArgument.swizzle());
				case VEC2 -> Commands.argument(pd.name(), Vec2Argument.vec2());
				case VEC3 -> Commands.argument(pd.name(), Vec3Argument.vec3());
			};

			current.then(child);
			current = child;
			nodes.add(current);
		}
		return nodes;
	}

	private static void registerCommands() {
		CommandRegistrationCallback.EVENT.register((disp, _, _) -> {
			disp.register(Commands.literal("obsidian")
					.then(Commands.literal("reload")
							// /obsidian reload <pack>
							.then(Commands.argument("pack", StringArgument.word())
									.suggests(SuggestionProviders.serverOnly((_, _, builder) -> {
										// manually suggest each key in managers
										managers.keySet().forEach(builder::suggest);
										return builder.buildFuture();
									}))
									.executes(ctx -> {
										String pack = StringArgumentType.getString(ctx, "pack");
										ScriptManager mgr = managers.get(pack);
										if (mgr == null) {
											ctx.getSource()
													.sendFailure(Component.literal("§cUnknown pack: " + pack));
											return 0;
										}
										int count;
										try {
											count = mgr.reload();
										} catch (IOException e) {
											ctx.getSource()
													.sendFailure(Component.literal("Reload failed: " + e.getMessage()));
											return 0;
										}
										var rt = OBS_PACKS.get(pack);
										if (rt != null) {
											try {
												int i = rt.reload();
												ctx.getSource()
														.sendSuccess(() -> Component.literal("Loaded " + i + " .obs scripts for pack '" + pack + "'"), false);
											} catch (IOException e) {
												throw new RuntimeException(e);
											}
										}
										ctx.getSource()
												.sendSuccess(() -> Component.literal("§aReloaded " + count + " scripts in " + pack), false);
										return 1;
									})
							)
							.executes(ctx -> {
								int total = managers.values().stream()
										.mapToInt(m -> {
											try {
												return m.reload();
											} catch (IOException e) {
												return 0;
											}
										})
										.sum();
								OBS_PACKS.values().forEach(rt -> {
									try {
										int i = rt.reload();

										ctx.getSource()
												.sendSuccess(() -> Component.literal("Loaded " + i + " .obs scripts across all pack"), false);
									} catch (Exception ignored) {
									}
								});

								ctx.getSource()
										.sendSuccess(() -> Component.literal("§aReloaded " + total + " scripts across all packs"), false);
								return 1;
							})
					)
					.then(Commands.literal("sync")
							.executes(ctx -> {
								boolean dispatched = ContentPackSyncNetworking.broadcastManifest(ctx.getSource().getServer());
								if (!dispatched) {
									ctx.getSource().sendFailure(Component.literal("§cNo Obsidian content packs are loaded to sync."));
									return 0;
								}
								ctx.getSource().sendSuccess(() -> Component.literal("§aSent active Obsidian content packs to connected players."), false);
								return 1;
							}))
			);
		});
	}

	private static void createObsidianAddonsFolder() {
		OBSIDIAN_ADDON_DIRECTORY.mkdirs();
	}

	public static BlockState getState(net.minecraft.world.level.block.Block block, Map<String, String> jsonProperties) {
		BlockState blockstate = block.defaultBlockState();
		Collection<Property<?>> properties = blockstate.getProperties();
		for (Property property : properties) {
			String propertyName = property.getName();
			if (jsonProperties.containsKey(propertyName)) {
				String valueName = jsonProperties.get(propertyName);
				Optional valueOpt = property.getValue(valueName);
				if (valueOpt.isPresent()) {
					Comparable value = (Comparable) valueOpt.get();
					blockstate = blockstate.setValue(property, value);
				} else {
					Obsidian.LOGGER.error("Property[{}={}] doesn't exist for {}", propertyName, valueName, block);
				}
				jsonProperties.remove(propertyName);
			}
		}
		if (!jsonProperties.isEmpty()) {
			Joiner joiner = Joiner.on(", ");
			Obsidian.LOGGER.error("The following properties do not exist in {}: {}", block, joiner.join(jsonProperties.keySet()));
		}
		return blockstate;
	}

	private static void loadAddonModule(IAddonPack addon, BasicAddonInfo id, AddonModule addonModule) {
		if (Paths.get(id.addonPath(), addonModule.getType()).toFile().exists()) {
			for (File file : Objects.requireNonNull(Paths.get(id.addonPath(), addonModule.getType()).toFile().listFiles())) {
				if (file.isFile()) {
					if (!AddonFormats.isSupported(file)) {
						Obsidian.LOGGER.debug("Skipping {} in module {}: unsupported format", file.getName(), addonModule.getType());
						continue;
					}
					try {
						ContentSources.begin(addon, addonModule.getType(), file);
						addonModule.init(addon, file, id);
					} catch (IOException e) {
						e.printStackTrace();
					} finally {
						ContentSources.end();
					}
				}
			}
		}
	}

	public static <T> T register(Registry<T> list, String type, Identifier name, T idk) {
		if (type != null && !type.isEmpty())
			Obsidian.LOGGER.info("Registered {} {}.", type, name);
		if (list.get(name).isPresent()) return list.getValue(name);
		else {
			T registered = Registry.register(list, name, idk);
			ContentSources.registered(name, idk);
			return registered;
		}
	}

	/**
	 * Whether {@code id} is already taken in a game registry, so the declaration reading it should be
	 * skipped rather than registered.
	 *
	 * <p>Registering over a taken id throws — but by then the block or item has been constructed, and a
	 * constructed one holds a registry entry that nothing can claim. The game refuses to finish freezing
	 * its registries while any of those are left over, so a single duplicate declaration takes the whole
	 * game down at startup instead of failing on its own. Asking first is what keeps it to one failure.
	 *
	 * <p>The usual cause is a pack declaring one name as both a block and an item: the block registers an
	 * item of its own, and the item declaration then finds the id taken.
	 */
	public static boolean alreadyRegistered(Registry<?> registry, Identifier id, String type, String fileName) {
		if (!registry.containsKey(id)) return false;

		Obsidian.LOGGER.error("Skipping {} {}: {} is already registered. Two declarations share this id — "
				+ "a block and an item of the same name will collide, since a block registers an item too.",
				type, fileName, id);
		return true;
	}

	public static void failedRegistering(String type, String name, Exception e) {
		failedRegistering(type, Identifier.tryParse(name), e);
	}

	public static void failedRegistering(String type, Identifier name, Exception e) {
		Obsidian.LOGGER.error("Failed to register {} {}.", type, name);
		Obsidian.LOGGER.error(e.getMessage(), e);
	}

	public net.minecraft.world.level.block.Block register(Identifier name, net.minecraft.world.level.block.Block block, ResourceKey<net.minecraft.world.item.CreativeModeTab> tab) {
		Block block1 = register(name, block, new net.minecraft.world.item.Item.Properties());
		CreativeModeTabEvents.modifyOutputEvent(tab).register(entries -> entries.accept(block1));
		return block1;
	}

	public net.minecraft.world.level.block.Block register(Identifier name, net.minecraft.world.level.block.Block block, net.minecraft.world.item.Item.Properties properties) {
		return register(name, block, new BlockItem(block, properties));
	}

	public net.minecraft.world.level.block.Block register(Identifier name, net.minecraft.world.level.block.Block block, BlockItem item) {
		Registry.register(net.minecraft.core.registries.BuiltInRegistries.BLOCK, name, block);
		Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM, name, item);
		return block;
	}

}
