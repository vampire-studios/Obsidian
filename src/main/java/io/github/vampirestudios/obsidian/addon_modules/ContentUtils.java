package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.VanillaSoundEvents;
import io.github.vampirestudios.obsidian.api.obsidian.block.CustomSoundGroup;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class ContentUtils {
	private static final Map<Identifier, CustomSoundGroup> INLINE_SOUND_GROUPS = Collections.synchronizedMap(new LinkedHashMap<>());

	public static void registerSoundIfNotFound(Identifier sound) {
		if (sound == null) return;
		if (!BuiltInRegistries.SOUND_EVENT.containsKey(sound))
			Obsidian.registerInRegistry(BuiltInRegistries.SOUND_EVENT, sound, SoundEvent.createVariableRangeEvent(sound));
	}

	public static BlockSetType getBlockSetType(Identifier id) {
		io.github.vampirestudios.obsidian.api.obsidian.block.BlockSetType blockSetType = ContentRegistries.BLOCK_SET_TYPES.getValue(id);
		return new BlockSetType(blockSetType.canOpenByHand,
				blockSetType.canOpenByWindCharge,
				blockSetType.canButtonBeActivatedByArrows,
				blockSetType.getPressurePlateSensitivity(),
				getSoundType(blockSetType.soundType),
				getSoundEvent(blockSetType.doorClose),
				getSoundEvent(blockSetType.doorOpen),
				getSoundEvent(blockSetType.trapdoorClose),
				getSoundEvent(blockSetType.trapdoorOpen),
				getSoundEvent(blockSetType.pressurePlateClickOff),
				getSoundEvent(blockSetType.pressurePlateClickOn),
				getSoundEvent(blockSetType.buttonClickOff),
				getSoundEvent(blockSetType.buttonClickOn)
		);
	}

	public static WoodType getWoodType(Identifier id) {
		io.github.vampirestudios.obsidian.api.obsidian.block.WoodType woodType = ContentRegistries.WOOD_TYPES.getValue(id);
		return new WoodType(woodType.id.getPath(), getBlockSetType(woodType.setType),
				getSoundType(woodType.soundType, BlockSoundSets.WOOD),
				getSoundType(woodType.hangingSignSoundType, BlockSoundSets.HANGING_SIGN),
				getSoundEvent(woodType.fenceGateClose),
				getSoundEvent(woodType.fenceGateOpen)
		);
	}

	public static ResourceKey<BlockSoundSet> getSoundType(Identifier id) {
		return getSoundType(id, BlockSoundSets.WOOD);
	}

	public static ResourceKey<BlockSoundSet> getSoundType(Identifier id, ResourceKey<BlockSoundSet> fallback) {
		if (id == null) return fallback;
		return VanillaSoundEvents.get(id);
	}

	public static ResourceKey<BlockSoundSet> inlineSoundSet(CustomSoundGroup group) {
		Identifier id = group.id;
		if (id == null) {
			String signature = String.join("|",
					String.valueOf(group.break_sound), String.valueOf(group.step_sound),
					String.valueOf(group.place_sound), String.valueOf(group.hit_sound),
					String.valueOf(group.fall_sound));
			id = Obsidian.id("inline/" + Integer.toHexString(signature.hashCode()).toLowerCase(Locale.ROOT));
		}
		registerSoundIfNotFound(group.break_sound);
		registerSoundIfNotFound(group.step_sound);
		registerSoundIfNotFound(group.place_sound);
		registerSoundIfNotFound(group.hit_sound);
		registerSoundIfNotFound(group.fall_sound);
		INLINE_SOUND_GROUPS.putIfAbsent(id, group);
		return VanillaSoundEvents.key(id);
	}

	public static Map<Identifier, CustomSoundGroup> inlineSoundGroups() {
		synchronized (INLINE_SOUND_GROUPS) {
			return Map.copyOf(INLINE_SOUND_GROUPS);
		}
	}

	public static SoundEvent getSoundEvent(Identifier sound) {
		if (sound == null || !BuiltInRegistries.SOUND_EVENT.containsKey(sound)) return null;
		else return BuiltInRegistries.SOUND_EVENT.getValue(sound);
	}
}
