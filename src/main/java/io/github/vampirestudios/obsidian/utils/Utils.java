package io.github.vampirestudios.obsidian.utils;

import io.github.vampirestudios.obsidian.*;
import io.github.vampirestudios.obsidian.configPack.*;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ContactInformation;
import net.fabricmc.loader.api.metadata.ModEnvironment;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.ModMetadataParser;
import net.fabricmc.loader.impl.metadata.ParseMetadataException;
import net.fabricmc.loader.impl.metadata.VersionOverrides;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Array;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class Utils {
	public static String elementsDirPath(ResourceKey<? extends Registry<?>> resourceKey) {
		return resourceKey.identifier().getPath();
	}

	public static void registerAddon(File legacyInfoFile, File newInfoFile, Optional<File> fabricModJson, String defaultFolderName) throws IOException {
		Path packRoot = newInfoFile.toPath().toAbsolutePath().getParent();
		if (legacyInfoFile.exists()) {
			LegacyObsidianAddonInfo obsidianAddonInfo = AddonFormats.read(legacyInfoFile, LegacyObsidianAddonInfo.class);
			if (obsidianAddonInfo == null) throw new IOException("Empty addon info: " + legacyInfoFile);
			// Before validation: an old pack should report its schema, not fail on fields this schema added.
			if (obsidianAddonInfo.addonVersion != ObsidianAddonLoader.SCHEMA_VERSION) {
				Obsidian.LOGGER.info("Found incompatible obsidian addon: {} with a version of {}", legacyInfoFile, obsidianAddonInfo.addonVersion);
				return;
			}
			validateNamespace(obsidianAddonInfo.namespace, legacyInfoFile);
			if (obsidianAddonInfo.folderName == null || obsidianAddonInfo.folderName.isBlank()) obsidianAddonInfo.folderName = defaultFolderName;
			if (obsidianAddonInfo.displayName == null || obsidianAddonInfo.displayName.isBlank()) obsidianAddonInfo.displayName = obsidianAddonInfo.namespace;
			// Not addonVersion: that is the schema version, which would report "5" as the mod version.
			if (obsidianAddonInfo.version == null || obsidianAddonInfo.version.isBlank()) obsidianAddonInfo.version = "1.0.0";
			if (obsidianAddonInfo.authors == null) obsidianAddonInfo.authors = List.of();
			LegacyObsidianAddon obsidianAddon = new LegacyObsidianAddon(obsidianAddonInfo, legacyInfoFile);
			if (!ObsidianAddonLoader.OBSIDIAN_ADDONS.containsKey(Const.id(obsidianAddonInfo.namespace))) {
				Obsidian.registerInRegistry(ObsidianAddonLoader.OBSIDIAN_ADDONS, obsidianAddonInfo.namespace, obsidianAddon);
				Obsidian.LOGGER.info("Registering obsidian addon: {}", obsidianAddonInfo.displayName);
			} else {
				Obsidian.LOGGER.warn("Skipping duplicate addon {} from {}: already registered from {}",
						obsidianAddonInfo.namespace, legacyInfoFile, registeredOrigin(obsidianAddonInfo.namespace));
				return;
			}

			if (fabricModJson.isPresent()) {
				try (var input = Files.newInputStream(fabricModJson.get().toPath())) {
					FabricLoaderInterface.addMod(FabricLoaderImpl.INSTANCE, FabricLoaderInterface.createPlain(
							packRoot,
							ModMetadataParser.parseMetadata(input, packRoot.toString(),
									Collections.emptyList(), new VersionOverrides(), new DependencyOverrides(FabricLoader.getInstance().getConfigDir()), false),
							false,
							Collections.emptyList()
					));
				} catch (ParseMetadataException e) {
					throw new RuntimeException(e);
				}
			} else {
				try {
					FabricLoaderInterface.addMod(FabricLoaderImpl.INSTANCE, FabricLoaderInterface.createPlain(
							packRoot,
							new V1ModMetadata(
									obsidianAddonInfo.namespace,
									Version.parse(obsidianAddonInfo.version),
									List.of(),
									ModEnvironment.UNIVERSAL,
									Map.of(),
									List.of(),
									List.of(),
									null,
									List.of(),
									false,
									obsidianAddonInfo.displayName,
									obsidianAddonInfo.description,
									obsidianAddonInfo.getAuthors(),
									List.of(),
									ContactInformation.EMPTY,
									List.of(),
									V1ModMetadata.NO_ICON,
									Map.of(),
									Map.of()
							), false,
							List.of()
					));
				} catch (VersionParsingException ignored) {
				}
			}
		} else if (newInfoFile.exists()) {
			ObsidianAddonInfo obsidianAddonInfo = AddonFormats.read(newInfoFile, ObsidianAddonInfo.class);
			if (obsidianAddonInfo == null || obsidianAddonInfo.addon == null) throw new IOException("Missing addon object: " + newInfoFile);
			// Before validation: an old pack should report its schema, not fail on fields this schema added.
			if (obsidianAddonInfo.version != ObsidianAddonLoader.SCHEMA_VERSION) {
				Obsidian.LOGGER.info("Found incompatible obsidian addon: {} with a version of {}", newInfoFile, obsidianAddonInfo.version);
				return;
			}
			validateNamespace(obsidianAddonInfo.addon.id, newInfoFile);
			if (obsidianAddonInfo.addon.folderName == null || obsidianAddonInfo.addon.folderName.isBlank()) obsidianAddonInfo.addon.folderName = defaultFolderName;
			if (obsidianAddonInfo.addon.name == null || obsidianAddonInfo.addon.name.isBlank()) obsidianAddonInfo.addon.name = obsidianAddonInfo.addon.id;
			if (obsidianAddonInfo.addon.version == null || obsidianAddonInfo.addon.version.isBlank()) obsidianAddonInfo.addon.version = "1.0.0";
			if (obsidianAddonInfo.addon.authors == null) obsidianAddonInfo.addon.authors = List.of();
			ObsidianAddon obsidianAddon = new ObsidianAddon(obsidianAddonInfo, newInfoFile);
			if (!ObsidianAddonLoader.OBSIDIAN_ADDONS.containsKey(Const.id(obsidianAddonInfo.addon.id))) {
				Obsidian.registerInRegistry(ObsidianAddonLoader.OBSIDIAN_ADDONS, obsidianAddonInfo.addon.id, obsidianAddon);
				Obsidian.LOGGER.info("Registering obsidian addon: {}", obsidianAddonInfo.addon.name);
			} else {
				Obsidian.LOGGER.warn("Skipping duplicate addon {} from {}: already registered from {}",
						obsidianAddonInfo.addon.id, newInfoFile, registeredOrigin(obsidianAddonInfo.addon.id));
				return;
			}

			if (fabricModJson.isPresent()) {
				try (var input = Files.newInputStream(fabricModJson.get().toPath())) {
					FabricLoaderInterface.addMod(FabricLoaderImpl.INSTANCE, FabricLoaderInterface.createPlain(
							packRoot,
							ModMetadataParser.parseMetadata(input, packRoot.toString(),
									Collections.emptyList(), new VersionOverrides(), new DependencyOverrides(FabricLoader.getInstance().getConfigDir()), false),
							false,
							List.of()
					));
				} catch (ParseMetadataException e) {
					throw new RuntimeException(e);
				}
			} else {
				try {
					FabricLoaderInterface.addMod(FabricLoaderImpl.INSTANCE, FabricLoaderInterface.createPlain(
							packRoot,
							new V1ModMetadata(
									obsidianAddonInfo.addon.id,
									Version.parse(obsidianAddonInfo.addon.version),
									List.of(),
									ModEnvironment.UNIVERSAL,
									Map.of(),
									List.of(),
									List.of(),
									null,
									List.of(),
									false,
									obsidianAddonInfo.addon.name,
									obsidianAddonInfo.addon.description,
									obsidianAddonInfo.addon.getAuthors(),
									List.of(),
									ContactInformation.EMPTY,
									List.of(),
									V1ModMetadata.NO_ICON,
									Map.of(),
									Map.of()
							), false,
							List.of()
					));
				} catch (VersionParsingException ignored) {
				}
			}
		}

	}

	/** Names the pack that already claimed a namespace, so a conflict identifies both sides. */
	private static String registeredOrigin(String namespace) {
		var existing = ObsidianAddonLoader.OBSIDIAN_ADDONS.getValue(Const.id(namespace));
		if (existing == null) return "an unknown pack";
		File file = existing.getFile();
		return file == null ? "an unknown pack" : file.toString();
	}

	private static void validateNamespace(String namespace, File infoFile) throws IOException {
		if (namespace == null || !namespace.matches("[a-z0-9_.-]+")) {
			throw new IOException("Invalid addon namespace in " + infoFile + ": " + namespace);
		}
	}

	public static Identifier appendToPath(Identifier identifier, String suffix) {
		return Identifier.fromNamespaceAndPath(identifier.getNamespace(), identifier.getPath() + suffix);
	}

	public static Identifier prependToPath(Identifier identifier, String prefix) {
		return Identifier.fromNamespaceAndPath(identifier.getNamespace(), prefix + identifier.getPath());
	}

	public static Identifier appendAndPrependToPath(Identifier identifier, String prefix, String suffix) {
		return Identifier.fromNamespaceAndPath(identifier.getNamespace(), prefix + identifier.getPath() + suffix);
	}

	public static <T> T[] stripNulls(T[] arr) {
		int i = 0;
		for (T t : arr) {
			if (t != null) {
				i++;
			}
		}
		//noinspection unchecked
		T[] newArr = (T[]) Array.newInstance(arr.getClass().getComponentType(), i);
		i = 0;
		for (T t : arr) {
			if (t != null) {
				newArr[i] = t;
				i++;
			}
		}
		return newArr;
	}

}
