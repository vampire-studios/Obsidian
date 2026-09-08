package io.github.vampirestudios.obsidian.minecraft.obsidian;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.vampirestudios.obsidian.Const;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The running events of one level that asked to be remembered.
 *
 * <p>Only events with {@code persist} are here. What is kept is the shape of the run — which stage, how
 * long it has been going, who took part and what they did — rather than the live mobs, which are
 * spawned fresh when the stage begins again.
 */
public class WorldEventData extends SavedData {

	public static final SavedDataType<WorldEventData> TYPE = new SavedDataType<>(
			Const.id("world_events"), WorldEventData::new, codec(), DataFixTypes.LEVEL);

	private List<Entry> entries;

	public WorldEventData() {
		this(List.of());
	}

	public WorldEventData(List<Entry> entries) {
		this.entries = List.copyOf(entries);
	}

	private static Codec<WorldEventData> codec() {
		return RecordCodecBuilder.create(instance -> instance.group(
				Entry.CODEC.listOf().optionalFieldOf("events", List.of()).forGetter(data -> data.entries)
		).apply(instance, WorldEventData::new));
	}

	public List<Entry> entries() {
		return entries;
	}

	public void replace(List<Entry> next) {
		if (entries.equals(next)) return;
		entries = List.copyOf(next);
		setDirty();
	}

	public record Entry(Identifier event, BlockPos origin, int stage, int runs, int ticks,
			List<UUID> participants, Map<UUID, Integer> contribution,
			Map<String, Integer> objectives, Map<String, List<BlockPos>> activated) {
		public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("event").forGetter(Entry::event),
				BlockPos.CODEC.fieldOf("origin").forGetter(Entry::origin),
				Codec.INT.fieldOf("stage").forGetter(Entry::stage),
				Codec.INT.optionalFieldOf("runs", 1).forGetter(Entry::runs),
				Codec.INT.optionalFieldOf("ticks", 0).forGetter(Entry::ticks),
				UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("participants", List.of()).forGetter(Entry::participants),
				Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("contribution", Map.of())
						.forGetter(Entry::contribution),
				Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("objectives", Map.of()).forGetter(Entry::objectives),
				Codec.unboundedMap(Codec.STRING, BlockPos.CODEC.listOf()).optionalFieldOf("activated", Map.of()).forGetter(Entry::activated)
		).apply(instance, Entry::new));
	}
}
