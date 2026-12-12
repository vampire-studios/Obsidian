package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingPreset;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

/** A pack's own kinds of station, which a block names with {@code type} the way it names a built-in one. */
public class ProcessingPresets implements AddonModule {

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		ProcessingPreset preset = AddonFormats.read(addon, file, ProcessingPreset.class);
		try {
			if (preset == null) return;
			Identifier identifier = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
			register(ContentRegistries.PROCESSING_PRESET, "processing_preset", identifier, preset);
		} catch (Exception e) {
			failedRegistering("processing_preset", file.getName(), e);
		}
	}

	@Override
	public String getType() {
		return "processing/preset";
	}

}
