package io.github.vampirestudios.obsidian.api;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.sounds.BlockSoundSet;

import java.util.Map;

public class VanillaSoundEvents {
	private static final Map<String, String> LEGACY_ALIASES = ImmutableMap.<String, String>builder()
			.put("slime", "slime_block")
			.put("honey", "honey_block")
			.put("coral", "coral_block")
			.put("bone", "bone_block")
			.put("netherite", "netherite_block")
			.put("amethyst", "amethyst_block")
			.put("nether_stem", "stem")
			.put("weeping_vines_low_pitch", "weeping_vines")
			.put("decorated_pot_shatter", "decorated_pot_cracked")
			.build();

	public static final Identifier EMPTY = Identifier.withDefaultNamespace("empty");

	public static void init() {
		/* nothing to do */
	}

	public static boolean isEmpty(Identifier soundSet) {
		return EMPTY.equals(soundSet);
	}

	public static ResourceKey<BlockSoundSet> get(Identifier soundSet) {
		if (soundSet.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
			String path = LEGACY_ALIASES.getOrDefault(soundSet.getPath(), soundSet.getPath());
			return key(Identifier.withDefaultNamespace(path));
		}
		return key(soundSet);
	}

	public static ResourceKey<BlockSoundSet> key(Identifier id) {
		return ResourceKey.create(Registries.BLOCK_SOUND_SET, id);
	}
}
