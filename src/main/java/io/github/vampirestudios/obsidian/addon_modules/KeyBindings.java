package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.KeyBinding;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

/**
 * Loads a pack's key bindings on both sides. The server needs the definition to know what a press does;
 * the client turns the same definition into an entry on the controls screen once it starts up.
 */
public class KeyBindings implements AddonModule {

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		KeyBinding keyBinding = AddonFormats.read(addon, file, KeyBinding.class);
		if (keyBinding == null) return;

		Identifier bindingId = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
		try {
			keyBinding.id = bindingId;
			register(ContentRegistries.KEY_ABILITIES, "key_binding", bindingId, keyBinding);
		} catch (Exception e) {
			failedRegistering("key_binding", file.getName(), e);
		}
	}

	@Override
	public String getType() {
		return "key_binding";
	}
}
