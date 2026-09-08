package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ties a {@code world/portal} definition to the block a pack chose to fill its frame with.
 *
 * <p>The portal is not a block class of its own. Vanilla's {@code setAsInsidePortal} takes the
 * {@link net.minecraft.world.level.block.Portal} interface rather than the block, so the handler can be
 * a small object per definition and the block stays an ordinary Obsidian block — model, shape, light,
 * sounds and collision all declared in {@code block/} like anything else.
 */
public final class PortalLogic {

	/**
	 * The vanilla axis property, if the pack's block declares it. A portal block does not have to:
	 * one with a symmetrical model looks the same either way round.
	 */
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

	private static final Map<Block, Handler> BY_BLOCK = new ConcurrentHashMap<>();
	/** One handler per definition, for portals that have no block to be found by. */
	private static final Map<Portal, Handler> HANDLERS = new ConcurrentHashMap<>();
	private static final ThreadLocal<Boolean> INTERNAL_REPLACEMENT = ThreadLocal.withInitial(() -> false);

	private PortalLogic() {
	}

	/** Binds a definition to its block. Called once per portal, as the pack loads. */
	public static void bind(Block block, Portal portal) {
		// Shared with the free-standing form, so both ways into a portal are the same handler.
		BY_BLOCK.put(block, HANDLERS.computeIfAbsent(portal, Handler::new));
	}

	public static @Nullable Portal portalOf(BlockState state) {
		Handler handler = BY_BLOCK.get(state.getBlock());
		return handler == null ? null : handler.portal;
	}

	public static boolean isPortal(BlockState state) {
		return BY_BLOCK.containsKey(state.getBlock());
	}

	/** Whether a lifecycle transition is currently replacing portal cells internally. */
	public static boolean isInternalReplacement() {
		return INTERNAL_REPLACEMENT.get();
	}

	/** Replaces a portal's cells without treating a variant transition as a player removal. */
	public static void replacePortalBlocks(Level level, List<BlockPos> cells, Block block, Direction.Axis axis) {
		boolean previous = INTERNAL_REPLACEMENT.get();
		INTERNAL_REPLACEMENT.set(true);
		try {
			BlockState state = fillState(block, axis);
			for (BlockPos cell : cells) {
				if (!level.getBlockState(cell).is(block)) {
					level.setBlock(cell, state, Block.UPDATE_ALL);
				}
			}
		} finally {
			INTERNAL_REPLACEMENT.set(previous);
		}
	}

	/**
	 * Hands the entity to vanilla's portal process when it is standing in a portal block.
	 *
	 * <p>Called from every block's {@code entityInside}; a block that is not a portal costs one map
	 * lookup and nothing else.
	 */
	public static void tryEnter(BlockState state, BlockPos pos, Entity entity) {
		Handler handler = BY_BLOCK.get(state.getBlock());
		if (handler == null) return;

		enter(handler.portal(), pos, entity);
	}

	/**
	 * Hands an entity to vanilla's portal process for a definition directly, with no block involved.
	 *
	 * <p>This is what lets a free-standing portal work: the countdown, the wobble, the sound and the
	 * teleport are all vanilla's, driven by the same handler the block form uses.
	 */
	public static void enter(@Nullable Portal portal, BlockPos pos, Entity entity) {
		if (portal == null || !entity.canUsePortal(false)) return;

		entity.setAsInsidePortal(HANDLERS.computeIfAbsent(portal, Handler::new), pos);
	}

	/**
	 * Counts one traveller against the portal that carried them, closing it once it has carried all it
	 * was going to. The portal is found at the position vanilla hands back, which is the cell or the
	 * free-standing portal the traveller stepped into.
	 */
	private static void noteUse(ServerLevel level, BlockPos pos, Portal portal) {
		if (portal.usesValue() <= 0) return;

		for (PortalEntity candidate : level.getEntitiesOfClass(PortalEntity.class,
				new AABB(pos).inflate(0.5), entity -> entity.portal() == portal)) {
			candidate.noteUse();
			return;
		}
		PortalStabilityManager.noteUse(level, pos);
	}

	/** The state to fill a frame with, carrying the axis when the block has somewhere to put it. */
	public static BlockState fillState(Block block, Direction.Axis axis) {
		BlockState state = block.defaultBlockState();
		return state.hasProperty(AXIS) ? state.setValue(AXIS, axis) : state;
	}

	/** One definition's answer to vanilla's portal questions. */
	private record Handler(Portal portal) implements net.minecraft.world.level.block.Portal {

		@Override
		public @Nullable TeleportTransition getPortalDestination(ServerLevel level, Entity entity, BlockPos pos) {
			TeleportTransition transition = PortalTravel.destinationFor(level, entity, pos, portal);
			// Only a journey that actually happens counts against a portal's remaining uses.
			if (transition != null) noteUse(level, pos, portal);
			return transition;
		}

		@Override
		public int getPortalTransitionTime(ServerLevel level, Entity entity) {
			return Math.max(0, portal.delay);
		}

		@Override
		public Transition getLocalTransition() {
			return portal.confusion ? Transition.CONFUSION : Transition.NONE;
		}
	}
}
