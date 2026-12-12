package io.github.vampirestudios.obsidian.addon_modules;

import com.google.gson.JsonObject;
import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStylePreset;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

/** A pack's own looks for any screen Obsidian draws, which a screen names with {@code gui.preset}. */
public class ScreenStyles implements AddonModule {

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		JsonObject json = AddonFormats.read(addon, file, JsonObject.class);
		try {
			if (json == null) return;
			Identifier identifier = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
			register(ContentRegistries.SCREEN_STYLE, "screen_style", identifier, ScreenStylePreset.of(json));
		} catch (Exception e) {
			failedRegistering("screen_style", file.getName(), e);
		}
	}

	@Override
	public String getType() {
		return "screen/style";
	}

}
