package io.github.vampirestudios.obsidian.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.vampirestudios.obsidian.minecraft.obsidian.DisplayBlockEntity;
import io.github.vampirestudios.obsidian.minecraft.obsidian.SlottedBlockLogic;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Draws whatever has been placed on a display block, one item per declared showcase slot. */
public class DisplayRenderer implements BlockEntityRenderer<DisplayBlockEntity, DisplayRenderer.State> {
	private final ItemModelResolver resolver;

	public DisplayRenderer(BlockEntityRendererProvider.Context context) {
		resolver = context.itemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DisplayBlockEntity entity, State state, float partialTick, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay overlay) {
		BlockEntityRenderState.extractBase(entity, state, overlay);
		state.displays.clear();
		var facing = SlottedBlockLogic.facing(entity.getBlockState());
		float yaw = switch (facing) {
			case EAST -> -90;
			case SOUTH -> 180;
			case WEST -> 90;
			default -> 0;
		};
		for (int i = 0; i < entity.displays().size(); i++) {
			if (entity.getItem(i).isEmpty()) {
				continue;
			}
			var slot = entity.displays().get(i);
			var item = new ItemStackRenderState();
			resolver.updateForTopItem(item, entity.getItem(i), ItemDisplayContext.FIXED, entity.getLevel(), null, entity.getBlockPos().hashCode() + i);
			Quaternionf rotation = new Quaternionf().rotateY((float) Math.toRadians(yaw));
			if (slot.rotation != null) {
				rotation.mul(new Quaternionf(slot.rotation).normalize());
			}
			if (slot.rotationDegrees != null) {
				rotation.rotateXYZ((float) Math.toRadians(slot.rotationDegrees.x), (float) Math.toRadians(slot.rotationDegrees.y), (float) Math.toRadians(slot.rotationDegrees.z));
			}
			state.displays.add(new Display(item, SlottedBlockLogic.offset(slot, facing), slot.scale == null ? new Vector3f(0.5F) : new Vector3f(slot.scale), rotation));
		}
	}

	@Override
	public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
		for (Display display : state.displays) {
			poses.pushPose();
			poses.translate(display.offset.x, display.offset.y, display.offset.z);
			poses.rotate(display.rotation);
			poses.scale(display.scale.x, display.scale.y, display.scale.z);
			display.item.submit(poses, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poses.popPose();
		}
	}

	public static class State extends BlockEntityRenderState {
		final List<Display> displays = new ArrayList<>();
	}

	private record Display(ItemStackRenderState item, Vec3 offset, Vector3f scale, Quaternionf rotation) {
	}
}
