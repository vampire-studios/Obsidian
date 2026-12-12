package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

/** One station recipe, in a file of its own, named from a station's {@code recipes}. */
public class ProcessingRecipeEntries implements AddonModule {

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		ProcessingSettings.Recipe recipe = AddonFormats.read(addon, file, ProcessingSettings.Recipe.class);
		try {
			if (recipe == null) return;
			Identifier identifier = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
			// A recipe in its own file is already named by that file, so writing the name twice is not
			// asked for — but a file that does name itself keeps what it wrote.
			if (recipe.id == null || recipe.id.isBlank()) recipe.id = identifier.toString();
			register(ContentRegistries.PROCESSING_RECIPE, "processing_recipe", identifier, recipe);
		} catch (Exception e) {
			failedRegistering("processing_recipe", file.getName(), e);
		}
	}

	@Override
	public String getType() {
		return "processing/recipe";
	}

}
