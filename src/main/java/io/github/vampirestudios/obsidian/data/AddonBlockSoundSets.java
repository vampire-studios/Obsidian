package io.github.vampirestudios.obsidian.data;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.addon_modules.ContentUtils;
import io.github.vampirestudios.obsidian.api.obsidian.block.CustomSoundGroup;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.vampirestudios.packwright.api.RuntimeResourcePack;
import net.vampirestudios.packwright.api.SidedPackwrightCallback;
import net.vampirestudios.packwright.data.registry.BlockSoundSet;

import java.util.LinkedHashMap;
import java.util.Map;

public final class AddonBlockSoundSets {

	private AddonBlockSoundSets() {
	}

	public static void register() {
		SidedPackwrightCallback.BETWEEN_MODS_AND_USER.register((type, resources) -> {
			if (type != PackType.SERVER_DATA) return;

			Map<Identifier, CustomSoundGroup> groups = new LinkedHashMap<>();
			for (CustomSoundGroup group : ContentRegistries.BLOCK_SOUND_GROUPS) {
				if (group.id != null) groups.put(group.id, group);
			}
			ContentUtils.inlineSoundGroups().forEach(groups::putIfAbsent);
			if (groups.isEmpty()) return;

			RuntimeResourcePack pack = RuntimeResourcePack.create(Obsidian.id("block_sound_sets"));
			groups.forEach((id, group) -> pack.addBlockSoundSet(id, toSoundSet(group)));
			resources.add(pack);

			Obsidian.LOGGER.debug("[Obsidian] Wrote {} block sound set(s)", groups.size());
		});
	}

	private static BlockSoundSet toSoundSet(CustomSoundGroup group) {
		BlockSoundSet set = BlockSoundSet.blockSoundSet();
		if (group.break_sound != null) set.breakSound(group.break_sound);
		if (group.step_sound != null) set.stepSound(group.step_sound);
		if (group.place_sound != null) set.placeSound(group.place_sound);
		if (group.hit_sound != null) set.hitSound(group.hit_sound);
		if (group.fall_sound != null) set.fallSound(group.fall_sound);
		return set;
	}
}
