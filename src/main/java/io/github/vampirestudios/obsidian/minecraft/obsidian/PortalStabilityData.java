package io.github.vampirestudios.obsidian.minecraft.obsidian;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.vampirestudios.obsidian.Const;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * The tracked portals of one level, written into its save.
 *
 * <p>Without this a portal that was decaying is simply forgotten when the server restarts: its blocks
 * are still standing, but nothing is counting any more, so a rift meant to close in ten minutes becomes
 * permanent the moment anybody reloads.
 */
public class PortalStabilityData extends SavedData {

	public static final SavedDataType<PortalStabilityData> TYPE = new SavedDataType<>(
			Const.id("portal_stability"), PortalStabilityData::new, codec(), DataFixTypes.LEVEL);

	private List<Entry> entries;

	public PortalStabilityData() {
		this(List.of());
	}

	public PortalStabilityData(List<Entry> entries) {
		this.entries = List.copyOf(entries);
	}

	private static Codec<PortalStabilityData> codec() {
		return RecordCodecBuilder.create(instance -> instance.group(
				Entry.CODEC.listOf().optionalFieldOf("portals", List.of()).forGetter(data -> data.entries)
		).apply(instance, PortalStabilityData::new));
	}

	public List<Entry> entries() {
		return entries;
	}

	/** Replaces the stored set, marking the level dirty only when something actually moved. */
	public void replace(List<Entry> next) {
		if (entries.equals(next)) return;
		entries = List.copyOf(next);
		setDirty();
	}

	/** One tracked portal. Cells are packed positions, in the order the frame search found them. */
	public record Entry(Identifier portal, List<Long> cells, Direction.Axis axis, int stability, int ticks, int uses) {
		public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("portal").forGetter(Entry::portal),
				Codec.LONG.listOf().fieldOf("cells").forGetter(Entry::cells),
				Direction.Axis.CODEC.fieldOf("axis").forGetter(Entry::axis),
				Codec.INT.fieldOf("stability").forGetter(Entry::stability),
				Codec.INT.fieldOf("ticks").forGetter(Entry::ticks),
				Codec.INT.optionalFieldOf("uses", -1).forGetter(Entry::uses)
		).apply(instance, Entry::new));
	}
}
