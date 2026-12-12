package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.world.Trigger;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

public class Triggers implements AddonModule {

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		Trigger trigger = AddonFormats.read(addon, file, Trigger.class);
		if (trigger == null) return;

		Identifier triggerId = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
		try {
			trigger.id = triggerId;
			register(ContentRegistries.TRIGGERS, "trigger", triggerId, trigger);
		} catch (Exception e) {
			failedRegistering("trigger", file.getName(), e);
		}
	}

	@Override
	public String getType() {
		return "world/trigger";
	}
}
