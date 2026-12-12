package io.github.vampirestudios.obsidian.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.vampirestudios.obsidian.api.obsidian.world.Portal;
import io.github.vampirestudios.obsidian.minecraft.obsidian.PortalEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/**
 * Draws a free-standing portal as one flat surface.
 *
 * <p>Which way it faces is the pack's choice: {@code CENTER} turns the whole surface to face whoever is
 * looking, {@code VERTICAL} turns it to face them but keeps it upright, and {@code FIXED} leaves it
 * facing the way it was placed — a flat pane you can walk around and see edge-on.
 */
public class PortalEntityRenderer extends EntityRenderer<PortalEntity, PortalEntityRenderer.State> {

	public PortalEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(PortalEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Portal portal = entity.portal();
		Portal.FreeStanding form = portal == null ? null : portal.freeStanding;

		state.texture = form == null ? null : form.texture;
		state.billboard = form == null ? Portal.FreeStanding.Billboard.CENTER : form.billboard;
		state.fullBright = form == null || form.fullBright;
		state.yaw = entity.getYRot();

		// The surface is drawn from the phase it is in, so opening, closing and collapsing are all the
		// same quad with different numbers rather than three sets of render code.
		float progress = entity.phaseProgress(partialTick);
		float width = entity.width();
		float height = entity.height();
		switch (entity.phase()) {
			case OPENING -> {
				// Tears open: a slit that grows tall quickly, then widens.
				state.width = width * progress;
				state.height = height * Math.min(1.0F, 0.25F + progress * 0.75F);
				state.alpha = progress;
			}
			case CLOSING -> {
				float remaining = 1.0F - progress;
				state.width = width * remaining;
				state.height = height * Math.min(1.0F, 0.25F + remaining * 0.75F);
				state.alpha = remaining;
			}
			case BREAKING -> {
				// Flares outward as it goes, rather than shrinking politely.
				float flare = 1.0F + progress * 0.35F;
				state.width = width * flare;
				state.height = height * flare;
				state.alpha = 1.0F - progress;
			}
			default -> {
				state.width = width;
				state.height = height;
				state.alpha = 1.0F;
			}
		}
		state.alpha = Math.clamp(state.alpha, 0.0F, 1.0F);
	}

	@Override
	public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.texture == null || state.alpha <= 0.0F) return;

		poses.pushPose();
		// Up from the entity's feet: the surface stands on the ground the entity is placed at.
		poses.translate(0.0F, state.height / 2.0F, 0.0F);
		poses.rotate(facing(state, camera));

		float halfWidth = state.width / 2.0F;
		float halfHeight = state.height / 2.0F;
		int light = state.fullBright ? 0xF000F0 : state.lightCoords;
		int alpha = (int) (state.alpha * 255.0F);

		collector.submitCustomGeometry(poses,
				state.fullBright
						? RenderTypes.entityTranslucentEmissive(state.texture)
						: RenderTypes.entityTranslucent(state.texture),
				(pose, consumer) -> {
					// Two faces wound opposite ways, so the surface is solid from either side.
					quad(consumer, pose, halfWidth, halfHeight, light, alpha, 1.0F);
					quad(consumer, pose, halfWidth, halfHeight, light, alpha, -1.0F);
				});
		poses.popPose();
	}

	/** One face of the surface. {@code normal} flips it so the back is drawn as well as the front. */
	private static void quad(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose,
	                         float halfWidth, float halfHeight, int light, int alpha, float normal) {
		float left = normal > 0 ? -halfWidth : halfWidth;
		float right = -left;
		vertex(consumer, pose, left, -halfHeight, 0.0F, 1.0F, light, alpha, normal);
		vertex(consumer, pose, right, -halfHeight, 1.0F, 1.0F, light, alpha, normal);
		vertex(consumer, pose, right, halfHeight, 1.0F, 0.0F, light, alpha, normal);
		vertex(consumer, pose, left, halfHeight, 0.0F, 0.0F, light, alpha, normal);
	}

	private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer consumer, PoseStack.Pose pose,
	                           float x, float y, float u, float v, int light, int alpha, float normal) {
		consumer.addVertex(pose, x, y, 0.0F)
				.setColor(255, 255, 255, alpha)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, 0.0F, 0.0F, normal);
	}

	/** The rotation that puts the surface the way the pack asked for. */
	private static Quaternionf facing(State state, CameraRenderState camera) {
		return switch (state.billboard) {
			// Faces the camera outright, tipping with it.
			case CENTER -> new Quaternionf(camera.orientation);
			// Turns to the camera but stays standing up.
			case VERTICAL -> new Quaternionf().rotationY(
					-(float) Math.toRadians(camera.yRot) + Mth.PI);
			// Stays where it was put; the entity's own yaw decides which way it looks.
			case FIXED -> new Quaternionf().rotationY((float) Math.toRadians(180.0F - state.yaw));
		};
	}

	public static class State extends EntityRenderState {
		float width = 1.0F;
		float height = 2.0F;
		float alpha = 1.0F;
		float yaw;
		boolean fullBright = true;
		@Nullable Identifier texture;
		Portal.FreeStanding.Billboard billboard = Portal.FreeStanding.Billboard.CENTER;
	}
}
