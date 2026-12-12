package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.addon_modules.ContentUtils;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Authoring rules and interaction shared by the two kinds of slotted block, display and station. */
public final class SlottedBlockLogic {
	private SlottedBlockLogic() {
	}

	/** Whether this definition asks for slots at all, and so for a block entity to hold them. */
	public static boolean enabled(Block block) {
		return block != null && block.behaviour != null && (block.behaviour.processing != null
				|| block.behaviour.showcase != null && !block.behaviour.showcase.isEmpty());
	}

	/** Which of the two kinds this definition is. A block cannot be both; {@link #validate} enforces it. */
	public static boolean isProcessing(Block block) {
		return block != null && block.behaviour != null && block.behaviour.processing != null;
	}

	public static void validate(Block block) {
		if (!enabled(block)) return;
		Block.BlockType type = block.getBlockType();
		if (type != Block.BlockType.BLOCK && type != Block.BlockType.WOOD && type != Block.BlockType.HORIZONTAL_DIRECTIONAL) {
			throw new IllegalArgumentException("processing/showcase requires block, wood or horizontal_directional");
		}
		var behaviour = block.behaviour;
		boolean display = behaviour.showcase != null && !behaviour.showcase.isEmpty();
		if (behaviour.container != null || (behaviour.processing != null && display)) {
			throw new IllegalArgumentException("Choose one of container, processing or showcase per block");
		}
		if (behaviour.processing != null) behaviour.processing.validate();
		if (display) {
			if (behaviour.showcase.size() > 8) throw new IllegalArgumentException("showcase supports at most 8 slots");
			for (var slot : behaviour.showcase) {
				if (slot == null || slot.type == null)
					throw new IllegalArgumentException("showcase slots need a valid type");
				if (!finite(slot.offset) || !finite(slot.scale) || !finite(slot.rotationDegrees))
					throw new IllegalArgumentException("showcase transforms must be finite");
				if (slot.scale != null && (slot.scale.x <= 0 || slot.scale.y <= 0 || slot.scale.z <= 0))
					throw new IllegalArgumentException("showcase scale must be positive");
				if (slot.rotation != null && (!Float.isFinite(slot.rotation.lengthSquared()) || slot.rotation.lengthSquared() == 0))
					throw new IllegalArgumentException("showcase rotation must be a nonzero finite quaternion");
				if ((slot.filterItems != null && slot.filterItems.contains(null))
						|| (slot.filterTags != null && slot.filterTags.contains(null))) {
					throw new IllegalArgumentException("showcase filters cannot contain null");
				}
			}
		}
	}

	private static boolean finite(Vector3f v) {
		return v == null || (Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z));
	}

	public static boolean accepts(Block.Behaviour.Showcase slot, ItemStack stack) {
		if (stack.isEmpty()) return false;
		boolean block = stack.getItem() instanceof BlockItem;
		if ((slot.type == Block.Behaviour.Showcase.Type.BLOCK && !block)
				|| (slot.type == Block.Behaviour.Showcase.Type.ITEM && block)) {
			return false;
		}
		boolean items = slot.filterItems != null && !slot.filterItems.isEmpty();
		boolean tags = slot.filterTags != null && !slot.filterTags.isEmpty();
		return (!items && !tags)
				|| (items && slot.filterItems.contains(BuiltInRegistries.ITEM.getKey(stack.getItem())))
				|| (tags && slot.filterTags.stream().anyMatch(id -> stack.is(TagKey.create(Registries.ITEM, id))));
	}

	public static Direction facing(BlockState state) {
		return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
	}

	/** Offset measured from the block's north-facing lower corner; turn around its centre. */
	public static Vec3 offset(Block.Behaviour.Showcase slot, Direction facing) {
		Vector3f v = slot.offset == null ? new Vector3f(0.5F, 1.05F, 0.5F) : slot.offset;
		double x = v.x - 0.5, z = v.z - 0.5;
		return switch (facing) {
			case EAST -> new Vec3(0.5 - z, v.y, 0.5 + x);
			case SOUTH -> new Vec3(0.5 - x, v.y, 0.5 - z);
			case WEST -> new Vec3(0.5 + z, v.y, 0.5 - x);
			default -> new Vec3(v.x, v.y, v.z);
		};
	}

	/**
	 * What a comparator beside a slotted block reads: a display reports how many of its slots hold
	 * something, a station reports whichever of progress, output or fuel it declared.
	 */
	public static int comparatorOutput(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof SlottedBlockEntity entity ? entity.comparatorOutput() : 0;
	}

	public static InteractionResult use(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (player.isSpectator()) return InteractionResult.PASS;
		if (level.getBlockEntity(pos) instanceof ProcessingBlockEntity station) {
			// Sneaking falls through, so a station can still be built on and interacted with normally.
			if (player.isShiftKeyDown()) {
				return InteractionResult.PASS;
			}
			if (!level.isClientSide() && station.canOpen(player)) {
				// A bench shows every recipe it has on its own screen, so there is no book to unlock.
				if (player instanceof ServerPlayer receiver
						&& station.processing().mode() != ProcessingSettings.SelectionMode.ON_DEMAND
						&& station.processing().resolvedGui().recipeBook) {
					ProcessingRecipes.reveal(receiver, BuiltInRegistries.BLOCK.getKey(station.getBlockState().getBlock()));
				}
				// The station's layout and look go with the open-screen packet; see getScreenOpeningData.
				player.openMenu(station);
			}
			return InteractionResult.SUCCESS;
		}
		if (!(level.getBlockEntity(pos) instanceof DisplayBlockEntity display)) {
			return InteractionResult.PASS;
		}
		return place(level, pos, player, hand, hit, display);
	}

	/** Puts one item on the nearest display slot, taking back whatever was already there. */
	private static InteractionResult place(Level level, BlockPos pos, Player player, InteractionHand hand,
	                                       BlockHitResult hit, DisplayBlockEntity display) {
		int slot = 0;
		double distance = Double.MAX_VALUE;
		for (int i = 0; i < display.displays().size(); i++) {
			double next = hit.getLocation().distanceToSqr(Vec3.atLowerCornerOf(pos)
					.add(offset(display.displays().get(i), facing(display.getBlockState()))));
			if (next < distance) {
				distance = next;
				slot = i;
			}
		}
		ItemStack held = player.getItemInHand(hand);
		ItemStack previous = display.getItem(slot);
		if (held.isEmpty() && previous.isEmpty()) {
			return InteractionResult.PASS;
		}
		if (!held.isEmpty() && !accepts(display.displays().get(slot), held)) {
			return InteractionResult.FAIL;
		}
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!display.canOpen(player)) {
			return InteractionResult.FAIL;
		}
		ItemStack replacement = held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1);
		if (!held.isEmpty() && !player.getAbilities().instabuild) {
			held.shrink(1);
		}
		display.setItem(slot, replacement);
		if (!previous.isEmpty() && !player.getInventory().add(previous)) {
			player.drop(previous, false, Prediction.PREDICTED);
		}
		// Taking and placing in one click is one action; the item arriving is what the player hears.
		playSlotSound(level, pos, display.displays().get(slot),
				replacement.isEmpty() ? previous : replacement, replacement.isEmpty());
		return InteractionResult.SUCCESS;
	}

	/**
	 * A display with nothing declared still makes a noise: an item lands with the place sound of the
	 * block it would have been, and anything else with the sound an item frame makes.
	 */
	private static void playSlotSound(Level level, BlockPos pos, Block.Behaviour.Showcase slot,
	                                  ItemStack stack, boolean taking) {
		Identifier declared = taking ? slot.takeSound : slot.placeSound;
		SoundEvent sound = declared != null ? ContentUtils.getSoundEvent(declared) : defaultSound(level, stack, taking);
		if (sound == null) return;
		level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.8F, taking ? 0.95F : 1.0F);
	}

	private static SoundEvent defaultSound(Level level, ItemStack stack, boolean taking) {
		if (!taking && stack.getItem() instanceof BlockItem blockItem) {
			var placeSound = blockItem.getBlock().defaultBlockState().getSounds(level).placeSound();
			if (placeSound.isPresent()) return placeSound.get().value();
		}
		return taking ? SoundEvents.ITEM_FRAME_REMOVE_ITEM : SoundEvents.ITEM_FRAME_ADD_ITEM;
	}
}
