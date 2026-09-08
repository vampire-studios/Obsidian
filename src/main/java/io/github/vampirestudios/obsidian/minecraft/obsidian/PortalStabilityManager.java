package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tracks portal stability and changes the active portal variant as it falls.
 *
 * <p>Tracking is saved with the level and read back on the first tick of each dimension, so a portal
 * that was decaying keeps decaying across a restart instead of standing still for ever. A portal in
 * unloaded chunks is left alone entirely: reading its blocks would load them, which would quietly turn
 * every tracked portal into a chunkloader.
 */
public final class PortalStabilityManager {

	private static final Map<Key, Instance> ACTIVE = new HashMap<>();
	/** Levels whose saved portals have been read back. A dimension can first appear long after startup. */
	private static final Set<ResourceKey<Level>> RESTORED = new HashSet<>();

	private PortalStabilityManager() {
	}

	/** Starts tracking a filled portal interior when it is first opened. */
	public static void open(ServerLevel level, List<BlockPos> cells, Direction.Axis axis, Portal portal) {
		Portal.Stability stability = portal.stability;
		boolean decays = stability != null && stability.maxValue() > 0;
		// A portal that only counts uses is tracked too: it has a lifecycle even without decay.
		if ((!decays && portal.usesValue() <= 0) || cells == null || cells.isEmpty()) return;

		List<BlockPos> immutableCells = cells.stream().map(cell -> cell.immutable()).toList();
		Instance instance = new Instance(level, immutableCells, axis, portal,
				decays ? stability.initialValue() : 0);
		instance.remainingUses = portal.usesValue() > 0 ? portal.usesValue() : -1;
		ACTIVE.put(new Key(level, immutableCells.getFirst()), instance);
		if (decays) apply(instance);
		save(level);
	}

	/** Counts one traveller through a tracked portal, closing it when it has carried all it was going to. */
	public static void noteUse(ServerLevel level, BlockPos position) {
		Instance instance = find(level, position);
		if (instance == null || instance.remainingUses < 0) return;

		instance.remainingUses--;
		if (instance.remainingUses <= 0) {
			collapse(instance);
			ACTIVE.remove(new Key(instance.level, instance.cells.getFirst()));
		}
		save(level);
	}

	/** Sets a running portal's stability from a positional event action. */
	public static boolean set(ServerLevel level, BlockPos position, int value) {
		Instance instance = find(level, position);
		if (instance == null) return false;

		instance.stability = Math.clamp(value, 0, instance.portal.stability.maxValue());
		if (instance.stability <= 0) {
			collapse(instance);
			ACTIVE.remove(new Key(instance.level, instance.cells.getFirst()));
		} else {
			apply(instance);
		}
		save(level);
		return true;
	}

	/** Decays all tracked portals once per server tick. */
	public static void tick(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			if (RESTORED.add(level.dimension())) restore(level);
		}
		if (ACTIVE.isEmpty()) return;

		Set<ServerLevel> changed = new HashSet<>();
		var iterator = ACTIVE.entrySet().iterator();
		while (iterator.hasNext()) {
			Instance instance = iterator.next().getValue();
			// Nobody can see it and nothing can touch it: leave it exactly as it was found.
			if (!instance.level.isLoaded(instance.cells.getFirst())) continue;
			if (lost(instance)) {
				collapse(instance);
				iterator.remove();
				changed.add(instance.level);
				continue;
			}

			Portal.Stability stability = instance.portal.stability;
			// Tracked only for its use count: nothing here decays.
			if (stability == null || stability.maxValue() <= 0) continue;
			if (++instance.ticks < stability.intervalTicks()) continue;
			instance.ticks = 0;
			if (stability.decayAmount() <= 0) continue;

			instance.stability = Math.max(0, instance.stability - stability.decayAmount());
			changed.add(instance.level);
			if (instance.stability == 0) {
				collapse(instance);
				iterator.remove();
			} else {
				apply(instance);
			}
		}
		changed.forEach(PortalStabilityManager::save);
	}

	/** Drops in-memory state when the server stops; the levels keep their own saved copies. */
	public static void clear() {
		ACTIVE.clear();
		RESTORED.clear();
	}

	/** Reads one level's tracked portals back after a restart. */
	private static void restore(ServerLevel level) {
		for (PortalStabilityData.Entry entry : level.getDataStorage().computeIfAbsent(PortalStabilityData.TYPE).entries()) {
			Portal portal = ContentRegistries.PORTALS.getValue(entry.portal());
			boolean decays = portal != null && portal.stability != null && portal.stability.maxValue() > 0;
			if (portal == null || entry.cells().isEmpty() || (!decays && portal.usesValue() <= 0)) {
				// The pack that owned it is gone, or it no longer has a lifecycle: leave its blocks alone.
				continue;
			}
			List<BlockPos> cells = entry.cells().stream().map(BlockPos::of).toList();
			Instance instance = new Instance(level, cells, entry.axis(), portal,
					decays ? Math.clamp(entry.stability(), 0, portal.stability.maxValue()) : 0);
			instance.ticks = Math.max(0, entry.ticks());
			instance.remainingUses = entry.uses();
			ACTIVE.put(new Key(level, cells.getFirst()), instance);
		}
	}

	/** Writes one level's tracked portals; the in-memory set is the source of truth. */
	private static void save(ServerLevel level) {
		List<PortalStabilityData.Entry> entries = new ArrayList<>();
		for (Instance instance : ACTIVE.values()) {
			if (instance.level != level || instance.portal.id == null) continue;
			entries.add(new PortalStabilityData.Entry(instance.portal.id,
					instance.cells.stream().map(BlockPos::asLong).toList(),
					instance.axis, instance.stability, instance.ticks, instance.remainingUses));
		}
		level.getDataStorage().computeIfAbsent(PortalStabilityData.TYPE).replace(entries);
	}

	private static @Nullable Instance find(ServerLevel level, BlockPos position) {
		for (Instance instance : ACTIVE.values()) {
			if (instance.level == level && instance.cells.contains(position)) return instance;
		}
		return null;
	}

	/**
	 * A player replacing any cell with another block breaks the tracked portal. Cells in chunks that are
	 * not loaded are not judged: asking for their block state would load them, and an unloaded chunk
	 * answering "air" would collapse a portal nobody has touched.
	 */
	private static boolean lost(Instance instance) {
		return instance.cells.stream().anyMatch(position -> instance.level.isLoaded(position)
				&& !isVariant(instance.portal, instance.level.getBlockState(position)));
	}

	private static boolean isVariant(Portal portal, BlockState state) {
		Block base = blockOf(portal.block);
		if (base != null && state.is(base)) return true;
		Portal.Stability stability = portal.stability;
		if (stability == null || stability.variants == null) return false;
		return stability.variants.stream()
				.filter(variant -> variant != null && variant.block != null)
				.map(variant -> blockOf(variant.block))
				.filter(java.util.Objects::nonNull)
				.anyMatch(state::is);
	}

	private static void apply(Instance instance) {
		Portal.Stability stability = instance.portal.stability;
		Block target = blockOf(stability.blockAt(instance.stability, instance.portal.block));
		if (target == null || target == Blocks.AIR) return;

		PortalLogic.replacePortalBlocks(instance.level, instance.cells, target, instance.axis);
	}

	private static void collapse(Instance instance) {
		Portal.Stability stability = instance.portal.stability;
		// A portal that only counts uses declares no stability, so it leaves air behind.
		Block target = stability == null ? Blocks.AIR : blockOf(stability.collapseBlock);
		if (target == null) return;

		PortalLogic.replacePortalBlocks(instance.level, instance.cells, target, instance.axis);
	}

	private static @Nullable Block blockOf(Identifier id) {
		if (id == null) return null;
		return BuiltInRegistries.BLOCK.getValue(id);
	}

	private record Key(ServerLevel level, BlockPos anchor) {
	}

	private static final class Instance {
		private final ServerLevel level;
		private final List<BlockPos> cells;
		private final Direction.Axis axis;
		private final Portal portal;
		private int stability;
		private int ticks;
		/** Travellers left before it closes; -1 when it is not counting them. */
		private int remainingUses = -1;

		private Instance(ServerLevel level, List<BlockPos> cells, Direction.Axis axis, Portal portal, int stability) {
			this.level = level;
			this.cells = cells;
			this.axis = axis;
			this.portal = portal;
			this.stability = stability;
		}
	}

}
