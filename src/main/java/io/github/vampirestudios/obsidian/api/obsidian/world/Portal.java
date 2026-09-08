package io.github.vampirestudios.obsidian.api.obsidian.world;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A portal linking two dimensions: the frame that holds it, the item that lights it, and where it goes.
 *
 * <p>Obsidian does not create the dimension — that is a vanilla worldgen file in the pack's {@code data}
 * directory. What a portal definition adds is the runtime half: recognising a frame, lighting it,
 * carrying entities through, and building the portal on the far side so they can come back.
 */
public class Portal {

	public transient Identifier id;

	/**
	 * The block that fills the lit frame — a block the pack defines in {@code block/} like any other.
	 *
	 * <p>Obsidian registers no block of its own for a portal: the model, shape, light, sounds, particles
	 * and collision are all the block's, declared the way every other block is. This definition only
	 * says what the portal *does*.
	 */
	@SerializedName(value = "block", alternate = {"portal_block"})
	public Identifier block;

	/** The block the frame is built from. */
	public Identifier frame;

	/** The item that lights the frame. Without one the portal can only be placed by other means. */
	public Identifier ignition;

	/** The dimension the portal leads to, e.g. {@code examplepack:cheese_dimension}. */
	public Identifier dimension;

	/** Where a portal in {@link #dimension} leads back to. */
	@SerializedName("return_dimension")
	public Identifier returnDimension = Identifier.withDefaultNamespace("overworld");

	/**
	 * How coordinates are scaled travelling **to** {@link #dimension}, and inverted coming back. The
	 * Nether uses {@code 0.125}; {@code 1.0} keeps the two dimensions aligned.
	 */
	public double scale = 1.0;

	/** Ticks an entity must stand in the portal before it travels. */
	public int delay = 80;

	/** Whether standing in the portal applies vanilla's nausea-and-wobble effect. */
	public boolean confusion = true;

	/** Played when a frame is lit. */
	public Identifier sound;

	/** Optional lifecycle settings for portals that weaken, change appearance, and collapse over time. */
	public Stability stability;

	/**
	 * Whether the portal only carries travellers out.
	 *
	 * <p>A one-way portal standing in its own {@code dimension} does nothing, and travelling through one
	 * builds nothing on the far side: there is no way back to build.
	 */
	@SerializedName("one_way")
	public boolean oneWay = false;

	/** Travellers this portal carries before it closes itself. {@code 0} leaves it open for ever. */
	public int uses = 0;

	/** Lets this portal also exist without a frame, as a flat surface standing in the world. */
	@SerializedName("free_standing")
	public FreeStanding freeStanding;

	public int usesValue() {
		return Math.max(0, uses);
	}

	/**
	 * A portal with no frame and no blocks: an entity drawing one flat surface, which can be put
	 * anywhere — mid-air, over water, inside a room — and which an event can tear open on the spot.
	 */
	public static class FreeStanding {

		/** How the surface turns. */
		public enum Billboard {
			/** Always faces whoever is looking at it. */
			CENTER,
			/** Turns to face the viewer but stays upright. */
			VERTICAL,
			/** Never turns: a flat pane facing the way it was placed. */
			FIXED
		}

		public float width = 1.0F;
		public float height = 2.0F;

		/** The texture drawn on the surface. Without one the portal is invisible but still works. */
		public Identifier texture;

		public Billboard billboard = Billboard.CENTER;

		/** Whether the surface is drawn at full brightness, the way a lit portal looks. */
		@SerializedName("full_bright")
		public boolean fullBright = true;

		/** Whether travelling through it puts a matching portal on the far side to come back by. */
		@SerializedName("link_back")
		public boolean linkBack = true;

		/** Ticks the surface takes to tear open. {@code 0} opens it instantly. */
		@SerializedName("open_ticks")
		public int openTicks = 20;

		/** Ticks it takes to close once it has done its job. */
		@SerializedName("close_ticks")
		public int closeTicks = 20;

		/** Ticks a collapse takes. Shorter than a close, because it is not a decision. */
		@SerializedName("break_ticks")
		public int breakTicks = 10;

		/** Emitted across the surface while it stands open. */
		public Identifier particle;

		/** Bursts at the moment it opens, closes, and collapses. */
		@SerializedName("open_particle")
		public Identifier openParticle;
		@SerializedName("close_particle")
		public Identifier closeParticle;
		@SerializedName("break_particle")
		public Identifier breakParticle;

		@SerializedName("open_sound")
		public Identifier openSound;
		@SerializedName("close_sound")
		public Identifier closeSound;
		@SerializedName("break_sound")
		public Identifier breakSound;

		/** Looped for as long as the portal stands open, following it and fading with distance. */
		@SerializedName("ambient_sound")
		public Identifier ambientSound;

		public int openTicksValue() {
			return Math.clamp(openTicks, 0, 200);
		}

		public int closeTicksValue() {
			return Math.clamp(closeTicks, 0, 200);
		}

		public int breakTicksValue() {
			return Math.clamp(breakTicks, 0, 200);
		}

		public float widthValue() {
			return Math.clamp(width, 0.25F, 16.0F);
		}

		public float heightValue() {
			return Math.clamp(height, 0.25F, 16.0F);
		}

		public void validate() {
			if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0 || height <= 0) {
				throw new IllegalArgumentException("free_standing width and height must be positive");
			}
			if (width > 16 || height > 16) {
				throw new IllegalArgumentException("free_standing width and height are limited to 16 blocks");
			}
			if (billboard == null) {
				throw new IllegalArgumentException("free_standing.billboard must be CENTER, VERTICAL or FIXED");
			}
			if (openTicks < 0 || closeTicks < 0 || breakTicks < 0
					|| openTicks > 200 || closeTicks > 200 || breakTicks > 200) {
				throw new IllegalArgumentException("free_standing open_ticks, close_ticks and break_ticks must be 0–200");
			}
		}
	}

	@SerializedName("min_width")
	public int minWidth = 2;
	@SerializedName("max_width")
	public int maxWidth = 21;
	@SerializedName("min_height")
	public int minHeight = 3;
	@SerializedName("max_height")
	public int maxHeight = 21;

	public int minWidth() {
		return Math.max(1, minWidth);
	}

	public int maxWidth() {
		return Math.max(minWidth(), maxWidth);
	}

	public int minHeight() {
		return Math.max(1, minHeight);
	}

	public int maxHeight() {
		return Math.max(minHeight(), maxHeight);
	}

	/** Runtime stability settings. A missing block variant keeps the portal's normal {@link #block}. */
	public static class Stability {
		/** The starting and maximum stability value. A value of zero disables the lifecycle. */
		public int max = 0;

		/** Optional starting value; negative means {@link #max}. */
		public int initial = -1;

		/** Stability removed every {@link #interval} ticks. */
		public int decay = 0;

		/** How often decay is applied, in ticks. */
		public int interval = 20;

		/** The block left behind when stability reaches zero. Defaults to air. */
		@SerializedName("collapse_block")
		public Identifier collapseBlock = Identifier.withDefaultNamespace("air");

		/** Visual and behavioural block thresholds. */
		public List<Variant> variants = new ArrayList<>();

		public int maxValue() {
			return Math.max(0, max);
		}

		public int initialValue() {
			return Math.clamp(initial < 0 ? maxValue() : initial, 0, maxValue());
		}

		public int intervalTicks() {
			return Math.max(1, interval);
		}

		public int decayAmount() {
			return Math.max(0, decay);
		}

		/** The highest threshold reached at the supplied value, or the base portal block. */
		public Identifier blockAt(int value, Identifier fallback) {
			if (variants == null || variants.isEmpty()) return fallback;

			return variants.stream()
					.filter(variant -> variant != null && variant.block != null && variant.threshold <= value)
					.max(Comparator.comparingInt(variant -> variant.threshold))
					.map(variant -> variant.block)
					.orElse(fallback);
		}

		public static class Variant {
			/** Minimum stability at which this block is active. */
			public int threshold;

			/** The block to fill the portal with at this threshold. */
			public Identifier block;
		}
	}

}
