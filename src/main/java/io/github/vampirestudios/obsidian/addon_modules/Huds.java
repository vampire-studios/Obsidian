package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.ui.HUD;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

/**
 * Loads a pack's HUD definitions. They are data on both sides; only the client goes on to draw them,
 * through {@code PackHud}.
 */
public class Huds implements AddonModule {

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		HUD hud = AddonFormats.read(addon, file, HUD.class);
		if (hud == null) return;

		Identifier hudId = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
		try {
			hud.id = hudId;
			register(ContentRegistries.HUDS, "hud", hudId, hud);
		} catch (Exception e) {
			failedRegistering("hud", file.getName(), e);
		}
	}

	@Override
	public String getType() {
		return "client/hud";
	}
}
