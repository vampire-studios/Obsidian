package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingBenchMenu;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Everything a station or bench draws of its own: its panel and slots, progress indicators,
 * recipe-selection recess, buttons, scrollbar and captions.
 *
 * <p>Each part uses a configured sprite when one exists. Otherwise it is drawn procedurally
 * from the screen's colours and frame style, so textureless and textured screens use the
 * same layout and behaviour.</p>
 */
public final class ScreenSkin {

	private ScreenSkin() {
	}

	/** Colours already read: the same few strings are drawn with hundreds of times a frame. */
	private static final Map<String, Integer> COLOURS = new ConcurrentHashMap<>();
	/** Sprites already looked for, so a missing one is reported once rather than every time a screen opens. */
	private static final Set<Identifier> CHECKED_SPRITES = ConcurrentHashMap.newKeySet();

	/** A malformed colour should never reach the renderer, but a bad screen must not crash the client. */
	public static int colour(String value) {
		if (value == null) return 0xFFFFFFFF;
		return COLOURS.computeIfAbsent(value, written -> {
			try {
				return ScreenStyle.Colors.parse(written);
			} catch (RuntimeException ignored) {
				return 0xFFFFFFFF;
			}
		});
	}

	/** The colour halfway between two ARGB colours. */
	public static int blend(int from, int to) {
		int a = (((from >>> 24) + (to >>> 24)) / 2) << 24;
		int r = ((((from >>> 16) & 0xFF) + ((to >>> 16) & 0xFF)) / 2) << 16;
		int g = ((((from >>> 8) & 0xFF) + ((to >>> 8) & 0xFF)) / 2) << 8;
		int b = ((from & 0xFF) + (to & 0xFF)) / 2;
		return a | r | g | b;
	}

	private static int lighter(int colour) {
		return blend(colour, 0xFFFFFFFF);
	}

	private static int darker(int colour) {
		return blend(colour, 0xFF000000);
	}

	/**
	 * The colour a part turns under the cursor: lighter, unless it is already so light that lighter would look
	 * the same — white stays white — and then darker.
	 */
	private static int hoverShade(int colour) {
		int luma = (((colour >>> 16) & 0xFF) * 299 + ((colour >>> 8) & 0xFF) * 587 + (colour & 0xFF) * 114) / 1000;
		return luma > 200 ? mix(colour, 0xFF000000, 30) : lighter(colour);
	}

	/** {@code percent} of the way from one ARGB colour to another. */
	private static int mix(int from, int to, int percent) {
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int start = (from >>> shift) & 0xFF, end = (to >>> shift) & 0xFF;
			result |= (start + (end - start) * percent / 100) << shift;
		}
		return result;
	}

	/** The light edge of a {@code JAVA_CLASSIC} panel and its raised buttons. */
	private static int highlight(ScreenStyle gui) {
		return colour(gui.colors.panelHighlight != null ? gui.colors.panelHighlight : gui.colors.slotEdge);
	}

	/** Draws a GUI sprite across a part's complete area. */
	private static void sprite(
			GuiGraphicsExtractor graphics,
			Identifier sprite,
			int x,
			int y,
			int width,
			int height
	) {
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height);
	}

	/** Draws a GUI sprite multiplied by an ARGB colour. */
	private static void sprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height, int colour) {
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height, colour);
	}

	/** Whether this screen draws its single output in the large result slot. */
	public static boolean largeResult(ProcessingMenu menu) {
		return menu.gui().largeResult && menu.layout().outputs() == 1;
	}

	/**
	 * A box with clipped corners, an outer edge, an inner ring and a flat centre.
	 */
	private static void clippedBox(
			GuiGraphicsExtractor graphics,
			int x,
			int y,
			int width,
			int height,
			int outer,
			int ring,
			int inner,
			int innerInset
	) {
		if (width <= 0 || height <= 0) {
			return;
		}

		int right = x + width;
		int bottom = y + height;

		if (width < 3 || height < 3) {
			graphics.fill(x, y, right, bottom, inner);
			return;
		}

		graphics.fill(x + 1, y, right - 1, bottom, outer);
		graphics.fill(x, y + 1, right, bottom - 1, outer);

		if (width >= 4 && height >= 4) {
			graphics.fill(x + 2, y + 1, right - 2, bottom - 1, ring);
			graphics.fill(x + 1, y + 2, right - 1, bottom - 2, ring);
		}

		int inset = Math.min(innerInset, Math.min(width, height) / 2);
		if (width > inset * 2 && height > inset * 2) {
			graphics.fill(x + inset, y + inset, right - inset, bottom - inset, inner);
		}
	}

	/** Draws a raised Java-style rectangle. */
	private static void raisedBox(
			GuiGraphicsExtractor graphics,
			int x,
			int y,
			int width,
			int height,
			int fill,
			int light,
			int shadow
	) {
		if (width <= 0 || height <= 0) {
			return;
		}

		int right = x + width;
		int bottom = y + height;

		graphics.fill(x, y, right, bottom, fill);

		graphics.fill(x, y, right, y + 1, light);
		graphics.fill(x, y, x + 1, bottom, light);

		graphics.fill(x, bottom - 1, right, bottom, shadow);
		graphics.fill(right - 1, y, right, bottom, shadow);
	}

	/** A one-pixel outline. The interior is filled separately so translucent colours do not stack. */
	private static void outlinedBox(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
	                                int border, int fill) {
		boxBorder(graphics, x, y, width, height, border);
		if (width > 2 && height > 2)
			graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
	}

	/** A one-pixel outline with nothing inside it, for marking a part out without covering it. */
	public static void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int colour) {
		boxBorder(graphics, x, y, width, height, colour);
	}

	private static void boxBorder(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int border) {
		if (width <= 0 || height <= 0) return;
		if (width <= 2 || height <= 2) {
			graphics.fill(x, y, x + width, y + height, border);
			return;
		}
		graphics.fill(x, y, x + width, y + 1, border);
		graphics.fill(x, y + height - 1, x + width, y + height, border);
		graphics.fill(x, y + 1, x + 1, y + height - 1, border);
		graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, border);
	}

	/** Pixels skipped on each side of one row of a chamfered or rounded box. */
	private static int cornerInset(int row, int height, int radius, boolean rounded) {
		int distance = Math.min(row, height - 1 - row);
		if (distance >= radius) return 0;
		if (!rounded) return radius - distance;
		double dy = radius - distance - 0.5;
		return Math.max(0, (int) Math.ceil(radius - 0.5 - Math.sqrt(radius * radius - dy * dy)));
	}

	/** One-pixel contour and flat centre, with the corner pixels left transparent. */
	private static void cornerBox(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
	                              int border, int fill, boolean rounded) {
		if (width <= 0 || height <= 0) return;
		int shortest = Math.min(width, height);
		int radius = Math.min((shortest - 1) / 2, rounded ? (shortest <= 26 ? 4 : 8) : (shortest <= 26 ? 2 : 6));
		for (int row = 0; row < height; row++) {
			int outer = cornerInset(row, height, radius, rounded);
			if (row == 0 || row == height - 1 || width <= 2) {
				graphics.fill(x + outer, y + row, x + width - outer, y + row + 1, border);
				continue;
			}
			int inner = Math.max(outer, 1 + cornerInset(row - 1, height - 2, Math.max(0, radius - 1), rounded));
			// Straight middle rows share the same contour, so draw them as one band.
			int rows = row >= Math.max(1, radius) ? Math.max(1, height - Math.max(1, radius) - row) : 1;
			graphics.fill(x + outer, y + row, x + inner, y + row + rows, border);
			graphics.fill(x + inner, y + row, x + width - inner, y + row + rows, fill);
			graphics.fill(x + width - inner, y + row, x + width - outer, y + row + rows, border);
			row += rows - 1;
		}
	}

	/** The additional frame shapes share geometry across panels, wells and buttons. */
	private static void decorativeBox(GuiGraphicsExtractor graphics, ScreenStyle.FrameStyle style,
	                                  int x, int y, int width, int height, int border, int edge, int fill,
	                                  boolean sunken) {
		if (width <= 0 || height <= 0) return;
		switch (style) {
			case OUTLINED -> outlinedBox(graphics, x, y, width, height, border, fill);
			case DOUBLE_BORDER -> {
				// A normal well leaves its entire 16x16 item area available; larger parts have room for both rings.
				if (Math.min(width, height) > 20) {
					boxBorder(graphics, x, y, width, height, border);
					boxBorder(graphics, x + 1, y + 1, width - 2, height - 2, fill);
					outlinedBox(graphics, x + 2, y + 2, width - 4, height - 4, edge, fill);
				} else outlinedBox(graphics, x, y, width, height, border, fill);
			}
			case BEVELED -> {
				int light = lighter(edge), shadow = darker(border);
				if (Math.min(width, height) <= 2) {
					outlinedBox(graphics, x, y, width, height, edge, fill);
					break;
				}
				int depth = Math.min(width, height) <= 26 ? 1 : 3;
				for (int inset = 0; inset < depth; inset++) {
					int high = inset == 0 ? light : blend(light, fill);
					int low = inset == 0 ? shadow : blend(shadow, fill);
					int topLeft = sunken ? low : high, bottomRight = sunken ? high : low;
					int left = x + inset, top = y + inset, right = x + width - inset, bottom = y + height - inset;
					graphics.fill(left, top, right, top + 1, topLeft);
					graphics.fill(left, bottom - 1, right, bottom, bottomRight);
					graphics.fill(left, top + 1, left + 1, bottom - 1, topLeft);
					graphics.fill(right - 1, top + 1, right, bottom - 1, bottomRight);
				}
				graphics.fill(x + depth, y + depth, x + width - depth, y + height - depth, fill);
			}
			case CHAMFERED, PIXEL_ROUNDED -> cornerBox(graphics, x, y, width, height, border, fill,
					style == ScreenStyle.FrameStyle.PIXEL_ROUNDED);
			default -> throw new IllegalArgumentException("Not a decorative frame: " + style);
		}
	}

	/** Draws the outer screen panel in its selected frame style. */
	private static void panelBox(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int x,
			int y,
			int width,
			int height
	) {
		ScreenStyle.Colors colours = gui.colors;

		int right = x + width;
		int bottom = y + height;

		ScreenStyle.FrameStyle style = gui.frames.resolve(gui.frames.panel, gui.frame);
		switch (style) {
			case OUTLINED, BEVELED, DOUBLE_BORDER, CHAMFERED, PIXEL_ROUNDED -> decorativeBox(
					graphics, style, x, y, width, height, colour(colours.border), colour(colours.panelEdge), colour(colours.panel), false);
			case JAVA_CLASSIC -> {
				int border = colour(colours.border);
				int panel = colour(colours.panel);
				int light = highlight(gui);
				int shadow = colour(colours.panelEdge);

				// Vanilla GUI corners are clipped by one pixel.
				graphics.fill(x + 1, y, right - 1, bottom, border);
				graphics.fill(x, y + 1, right, bottom - 1, border);
				graphics.fill(x + 1, y + 1, right - 1, bottom - 1, panel);

				// Two-pixel raised edge.
				graphics.fill(x + 1, y + 1, right - 3, y + 3, light);
				graphics.fill(x + 1, y + 1, x + 3, bottom - 3, light);

				graphics.fill(x + 3, bottom - 3, right - 1, bottom - 1, shadow);
				graphics.fill(right - 3, y + 3, right - 1, bottom - 1, shadow);
			}

			case CLIPPED -> clippedBox(
					graphics,
					x,
					y,
					width,
					height,
					colour(colours.border),
					colour(colours.panelEdge),
					colour(colours.panel),
					3
			);

			case FLAT -> {
				graphics.fill(x, y, right, bottom, colour(colours.border));
				graphics.fill(x + 2, y + 2, right - 2, bottom - 2, colour(colours.panel));
			}

			case MINIMAL -> graphics.fill(
					x,
					y,
					right,
					bottom,
					colour(colours.panel)
			);
		}
	}

	/**
	 * Draws a sunken region: either a slot or the recess behind the recipe-selection area.
	 */
	private static void sunkenBox(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int x,
			int y,
			int width,
			int height,
			boolean recess,
			ScreenStyle.SlotStyle style
	) {
		ScreenStyle.Colors colours = gui.colors;
		int slotFill = colour(style != null && style.fill != null ? style.fill : colours.slot);
		int slotBorder = colour(style != null && style.border != null ? style.border : colours.slotBorder);
		int slotEdge = colour(style != null && style.edge != null ? style.edge : colours.slotEdge);

		int right = x + width;
		int bottom = y + height;

		ScreenStyle.FrameStyle slotFrame = gui.frames.resolve(gui.frames.slot, gui.frame);
		switch (slotFrame) {
			case OUTLINED, BEVELED, DOUBLE_BORDER, CHAMFERED, PIXEL_ROUNDED -> decorativeBox(
					graphics, slotFrame, x, y, width, height, slotBorder, slotEdge, slotFill, true);
			case JAVA_CLASSIC -> {
				int fill = slotFill;
				int dark = slotBorder;
				int light = slotEdge;

				graphics.fill(x, y, right, bottom, fill);

				graphics.fill(x, y, right - 1, y + 1, dark);
				graphics.fill(x, y, x + 1, bottom - 1, dark);

				graphics.fill(x + 1, bottom - 1, right, bottom, light);
				graphics.fill(right - 1, y + 1, right, bottom, light);
			}

			case CLIPPED -> clippedBox(
					graphics,
					x,
					y,
					width,
					height,
					slotBorder,
					slotEdge,
					slotFill,
					2
			);

			case FLAT -> {
				int edge = slotBorder;
				int fill = slotFill;

				graphics.fill(x, y, right, bottom, edge);
				graphics.fill(
						x + 1,
						y + 1,
						right - 1,
						bottom - 1,
						recess ? blend(fill, edge) : fill
				);
			}

			case MINIMAL -> graphics.fill(
					x + 1,
					y + 1,
					right - 1,
					bottom - 1,
					slotFill
			);
		}
	}

	/** Draws a button using the geometry of the current frame style. */
	private static void buttonBox(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int x,
			int y,
			int width,
			int height,
			int fill
	) {
		ScreenStyle.FrameStyle style = gui.frames.resolve(gui.frames.button, gui.frame);
		switch (style) {
			case OUTLINED, BEVELED, DOUBLE_BORDER, CHAMFERED, PIXEL_ROUNDED -> decorativeBox(
					graphics, style, x, y, width, height, darker(fill), lighter(fill), fill, false);
			case JAVA_CLASSIC -> raisedBox(
					graphics,
					x,
					y,
					width,
					height,
					fill,
					highlight(gui),
					colour(gui.colors.panelEdge)
			);

			case CLIPPED -> clippedBox(
					graphics,
					x,
					y,
					width,
					height,
					darker(fill),
					lighter(fill),
					fill,
					2
			);

			case FLAT, MINIMAL ->
					graphics.fill(x, y, x + width, y + height, fill);
		}
	}

	/** Draws the outer panel: its sprite when the screen has one, and its frame otherwise. */
	public static void panel(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int leftPos,
			int topPos,
			int imageWidth,
			int imageHeight
	) {
		if (gui.textures.panel != null) {
			sprite(graphics, gui.textures.panel, leftPos, topPos, imageWidth, imageHeight);
		} else {
			panelBox(graphics, gui, leftPos, topPos, imageWidth, imageHeight);
		}
	}

	/**
	 * Draws the well one slot sits in, and the role's empty icon when the slot holds nothing.
	 *
	 * @param itemX where the slot's 16x16 item is drawn, in screen pixels; the well reaches past it
	 * @param large whether this is the enlarged result slot, which reaches five pixels out instead of one
	 */
	public static void slotWell(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			ScreenStyle.SlotStyle style,
			int itemX,
			int itemY,
			boolean large,
			boolean empty
	) {
		// A normal slot extends one pixel around its item; the large result slot extends five.
		int inset = large ? 5 : 1;
		int size = 16 + inset * 2;

		Identifier texture = large && style.largeTexture != null ? style.largeTexture
				: style.texture != null ? style.texture
				: large && gui.textures.largeSlot != null ? gui.textures.largeSlot : gui.textures.slot;

		if (texture != null) {
			sprite(graphics, texture, itemX - inset, itemY - inset, size, size);
		} else {
			sunkenBox(graphics, gui, itemX - inset, itemY - inset, size, size, false, style);
		}
		if (empty && style.emptyIcon != null) {
			sprite(graphics, style.emptyIcon, itemX, itemY, 16, 16);
		}
	}

	/** Draws a station's panel and all of its slot wells, each in the style of what the slot is for. */
	public static void stationPanel(
			GuiGraphicsExtractor graphics,
			ProcessingMenu menu,
			int leftPos,
			int topPos,
			int imageWidth,
			int imageHeight
	) {
		ScreenStyle gui = menu.gui();
		panel(graphics, gui, leftPos, topPos, imageWidth, imageHeight);

		for (int index = 0; index < menu.slots.size(); index++) {
			Slot slot = menu.slots.get(index);
			ScreenStyle.SlotStyle style = index >= menu.layout().slotCount() ? gui.slotStyles.inventory
					: index < menu.inputSlots() ? gui.slotStyles.input
					: menu.layout().isOutput(index) ? gui.slotStyles.output : gui.slotStyles.fuel;
			boolean large = largeResult(menu) && slot == menu.resultSlot();
			slotWell(graphics, gui, style, leftPos + slot.x, topPos + slot.y, large, !slot.hasItem());
		}
	}

	/**
	 * Draws the sunken region behind the recipe grid and scrollbar.
	 *
	 * @param x left edge of the contents; the recess extends one pixel beyond it
	 * @param y top edge of the contents; the recess extends one pixel beyond it
	 */
	public static void recess(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int x,
			int y,
			int width,
			int height
	) {
		if (gui.textures.recess != null) {
			sprite(graphics, gui.textures.recess, x - 1, y - 1, width + 2, height + 2);
		} else {
			sunkenBox(graphics, gui, x - 1, y - 1, width + 2, height + 2, true, null);
		}
	}

	/**
	 * Draws the processing arrow and, when applicable, fuel flame.
	 */
	public static void indicators(
			GuiGraphicsExtractor graphics,
			ProcessingMenu menu,
			int leftPos,
			int topPos,
			int progress,
			int duration,
			int fuel,
			int fuelDuration
	) {
		ScreenStyle gui = menu.gui();

		if (gui.progress != null) {
			drawIndicator(
					graphics,
					gui.progress,
					leftPos,
					topPos,
					progress,
					duration,
					false,
					gui.textures.progress,
					gui.textures.progressEmpty,
					colour(gui.colors.progressTrack),
					colour(gui.colors.progressFill),
					IndicatorShape.ARROW
			);
		}

		if (menu.usesFuel() && gui.fuelGauge != null) {
			drawIndicator(
					graphics,
					gui.fuelGauge,
					leftPos,
					topPos,
					fuel,
					fuelDuration,
					true,
					gui.textures.fuel,
					gui.textures.fuelEmpty,
					colour(gui.colors.fuelTrack),
					colour(gui.colors.fuel),
					IndicatorShape.FLAME
			);
		}
	}

	private static void drawIndicator(
			GuiGraphicsExtractor graphics,
			ScreenStyle.Bar bar,
			int leftPos,
			int topPos,
			int value,
			int maximum,
			boolean vertical,
			Identifier texture,
			Identifier emptyTexture,
			int trackColour,
			int fillColour,
			IndicatorShape shape
	) {
		int x = leftPos + bar.x;
		int y = topPos + bar.y;
		int extent = vertical ? bar.height : bar.width;

		int filled = maximum <= 0
				? 0
				: (int) Math.clamp((long) value * extent / maximum, 0L, extent);

		if (texture != null) {
			// Without an empty sprite, the filled one in the track colour marks out the shape the fill grows into.
			// That reads as a shape only on a sprite whose background is transparent.
			if (emptyTexture != null) {
				sprite(graphics, emptyTexture, x, y, bar.width, bar.height);
			} else {
				sprite(graphics, texture, x, y, bar.width, bar.height, trackColour);
			}

			if (filled > 0) {
				drawClippedSprite(
						graphics,
						texture,
						x,
						y,
						bar.width,
						bar.height,
						filled,
						vertical
				);
			}

			return;
		}

		drawIndicatorShape(
				graphics,
				shape,
				x,
				y,
				bar.width,
				bar.height,
				trackColour
		);

		if (filled > 0) {
			drawClippedShape(
					graphics,
					shape,
					x,
					y,
					bar.width,
					bar.height,
					filled,
					vertical,
					fillColour
			);
		}
	}

	private static void drawClippedSprite(
			GuiGraphicsExtractor graphics,
			Identifier texture,
			int x,
			int y,
			int width,
			int height,
			int filled,
			boolean vertical
	) {
		if ((!vertical && filled >= width) || (vertical && filled >= height)) {
			sprite(graphics, texture, x, y, width, height);
			return;
		}

		if (vertical) {
			graphics.enableScissor(x, y + height - filled, x + width, y + height);
		} else {
			graphics.enableScissor(x, y, x + filled, y + height);
		}

		sprite(graphics, texture, x, y, width, height);
		graphics.disableScissor();
	}

	private static void drawClippedShape(
			GuiGraphicsExtractor graphics,
			IndicatorShape shape,
			int x,
			int y,
			int width,
			int height,
			int filled,
			boolean vertical,
			int colour
	) {
		if ((!vertical && filled >= width) || (vertical && filled >= height)) {
			drawIndicatorShape(graphics, shape, x, y, width, height, colour);
			return;
		}

		if (vertical) {
			graphics.enableScissor(x, y + height - filled, x + width, y + height);
		} else {
			graphics.enableScissor(x, y, x + filled, y + height);
		}

		drawIndicatorShape(graphics, shape, x, y, width, height, colour);
		graphics.disableScissor();
	}

	private static void drawIndicatorShape(
			GuiGraphicsExtractor graphics,
			IndicatorShape shape,
			int x,
			int y,
			int width,
			int height,
			int colour
	) {
		switch (shape) {
			case ARROW -> arrow(graphics, x, y, width, height, colour);
			case FLAME -> flame(graphics, x, y, width, height, colour);
		}
	}

	/**
	 * Draws a right-facing arrow that occupies the supplied box.
	 */
	public static void arrow(
			GuiGraphicsExtractor graphics,
			int x,
			int y,
			int width,
			int height,
			int colour
	) {
		if (width <= 0 || height <= 0) {
			return;
		}

		int headWidth = Math.clamp(
				Math.max(height / 2 + 1, width / 3),
				1,
				width
		);

		int shaftHeight = Math.max(1, height / 3);
		int shaftTop = y + (height - shaftHeight) / 2;
		int headStart = x + width - headWidth;

		if (headStart > x) {
			graphics.fill(
					x,
					shaftTop,
					headStart,
					shaftTop + shaftHeight,
					colour
			);
		}

		for (int column = 0; column < headWidth; column++) {
			float remaining = (headWidth - column) / (float) headWidth;
			int span = Math.max(1, Math.round(height * remaining));
			int top = y + (height - span) / 2;

			graphics.fill(
					headStart + column,
					top,
					headStart + column + 1,
					top + span,
					colour
			);
		}
	}

	/**
	 * Draws a flame that starts narrow, widens towards the bottom and rounds back in at its base.
	 */
	public static void flame(
			GuiGraphicsExtractor graphics,
			int x,
			int y,
			int width,
			int height,
			int colour
	) {
		if (width <= 0 || height <= 0) {
			return;
		}

		for (int row = 0; row < height; row++) {
			float down = (row + 1) / (float) height;

			float shape = down < 0.75F
					? (float) Math.sqrt(down / 0.75F)
					: 1.0F - (down - 0.75F) / 0.25F * 0.35F;

			int span = Math.max(1, Math.round(width * shape));
			int left = x + (width - span) / 2;

			graphics.fill(
					left,
					y + row,
					left + span,
					y + row + 1,
					colour
			);
		}
	}

	/** Draws a recipe-selection button in its normal, hovered or selected state. */
	public static void button(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int x,
			int y,
			int width,
			int height,
			boolean picked,
			boolean hovered,
			boolean affordable
	) {
		Identifier texture = picked && hovered && gui.textures.buttonSelectedHovered != null
				? gui.textures.buttonSelectedHovered
				: picked && gui.textures.buttonSelected != null
				? gui.textures.buttonSelected
				: hovered && gui.textures.buttonHovered != null
				  ? gui.textures.buttonHovered
				  : !affordable && !picked && !hovered && gui.textures.buttonUnavailable != null ? gui.textures.buttonUnavailable
				  : gui.textures.button;

		if (texture != null) {
			sprite(graphics, texture, x, y, width, height);
			return;
		}

		int fill = colour(
				picked
						? gui.colors.buttonSelected
						: hovered
						  ? gui.colors.buttonHovered
						  : gui.colors.button
		);
		if (picked && hovered) {
			fill = gui.colors.buttonSelectedHovered == null ? hoverShade(fill) : colour(gui.colors.buttonSelectedHovered);
		} else if (!affordable && !picked && !hovered) {
			fill = gui.colors.buttonUnavailable == null ? blend(fill, colour(gui.colors.slot)) : colour(gui.colors.buttonUnavailable);
		}

		buttonBox(graphics, gui, x, y, width, height, fill);
	}

	/**
	 * Drawn after the item so the selection corners and missing-material mark stay visible. Each is left out when
	 * the button was drawn with a sprite for that state, which already shows it the way the pack drew it, and when
	 * the screen turns that marker off.
	 */
	public static void buttonMarkers(GuiGraphicsExtractor graphics, ScreenStyle gui,
	                                 int x, int y, int width, int height, boolean picked, boolean hovered,
	                                 boolean affordable) {
		ScreenStyle.Textures textures = gui.textures;
		// The same order button() picks its sprite in.
		boolean pickedSprite = picked && (textures.buttonSelected != null || hovered && textures.buttonSelectedHovered != null);
		boolean unavailableSprite = !affordable && !picked && !hovered && textures.buttonUnavailable != null;
		if (picked && !pickedSprite && gui.selectionMarkers) {
			int outline = colour(gui.colors.selectionOutline == null ? gui.colors.text : gui.colors.selectionOutline);
			if (hovered) outline = hoverShade(outline);
			int length = hovered ? 4 : 3;
			for (int dx : new int[]{0, width - length}) {
				graphics.fill(x + dx, y, x + dx + length, y + 1, outline);
				graphics.fill(x + dx, y + height - 1, x + dx + length, y + height, outline);
			}
			for (int dx : new int[]{0, width - 1}) {
				graphics.fill(x + dx, y, x + dx + 1, y + length, outline);
				graphics.fill(x + dx, y + height - length, x + dx + 1, y + height, outline);
			}
		}
		if (!affordable && !unavailableSprite && gui.costMarker) {
			int warning = colour(gui.colors.costUnavailable);
			graphics.fill(x + width - 5, y + height - 9, x + width - 1, y + height - 1, colour(gui.colors.panel));
			graphics.fill(x + width - 4, y + height - 8, x + width - 2, y + height - 4, warning);
			graphics.fill(x + width - 4, y + height - 3, x + width - 2, y + height - 2, warning);
		}
	}

	/** Draws the scrollbar thumb, dimmed when the scrollbar cannot move. */
	public static void scroller(
			GuiGraphicsExtractor graphics,
			ScreenStyle gui,
			int x,
			int y,
			int width,
			int height,
			boolean enabled
	) {
		Identifier texture = !enabled && gui.textures.scrollerDisabled != null
				? gui.textures.scrollerDisabled
				: gui.textures.scroller;

		if (texture != null) {
			sprite(graphics, texture, x, y, width, height);
			return;
		}

		int fill = colour(gui.colors.buttonSelected);

		if (!enabled) {
			fill = blend(fill, colour(gui.colors.button));
		}

		buttonBox(graphics, gui, x, y, width, height, fill);
	}

	/** A caption and where it goes, measured from the panel's corner. */
	public record Caption(Component text, int x, int y) {
	}

	/** Draws the captions {@link #captions} placed. */
	public static void labels(GuiGraphicsExtractor graphics, Font font, ScreenStyle gui, List<Caption> captions,
	                          int leftPos, int topPos) {
		for (Caption caption : captions) {
			graphics.text(font, caption.text(), leftPos + caption.x(), topPos + caption.y(), colour(gui.colors.text), gui.textShadow);
		}
	}

	/**
	 * Where the captions go. They follow actual slot bounds, with optional absolute positions for custom layouts.
	 * Nothing this depends on moves while a screen is open, so a screen works it out once, as it opens.
	 */
	public static List<Caption> captions(Font font, ProcessingMenu menu, int width, int height) {
		ScreenStyle gui = menu.gui();
		if (!gui.showLabels) return List.of();

		// Captions keep above the inventory caption, wherever a panel of this height puts it.
		int inventoryLabel = height - 94;
		List<Caption> captions = new ArrayList<>();
		List<LabelBox> occupied = new ArrayList<>();
		// Reserve the heading, inventory caption and all slot wells.
		occupied.add(new LabelBox(0, 0, width, 18));
		occupied.add(new LabelBox(0, inventoryLabel, width, 11));
		for (Slot slot : menu.slots) {
			int inset = largeResult(menu) && slot == menu.resultSlot() ? 5 : 1;
			occupied.add(new LabelBox(slot.x - inset, slot.y - inset, 16 + inset * 2, 16 + inset * 2));
		}
		if (menu.selection()) {
			var grid = gui.selection;
			occupied.add(new LabelBox(grid.x - 1, grid.y - 1, grid.width() + 17, grid.height() + 2));
		}
		boolean bench = menu instanceof ProcessingBenchMenu;
		if (!bench) {
			if (gui.progress != null) occupied.add(new LabelBox(gui.progress.x, gui.progress.y, gui.progress.width, gui.progress.height));
			if (menu.usesFuel() && gui.fuelGauge != null)
				occupied.add(new LabelBox(gui.fuelGauge.x, gui.fuelGauge.y, gui.fuelGauge.width, gui.fuelGauge.height));
			if (gui.recipeBook && gui.bookButton != null)
				occupied.add(new LabelBox(gui.bookButton.x, gui.bookButton.y, 20, 18));
		}

		String[] keys = {"inputs", "result", "fuel"};
		ScreenStyle.Position[] overrides = {gui.labels.inputs, gui.labels.result, gui.labels.fuel};
		int[] starts = {0, menu.layout().firstOutput(), menu.inputSlots()};
		int[] counts = {menu.inputSlots(), menu.layout().outputs(), menu.usesFuel() ? 1 : 0};
		// Reserve explicit labels first, so automatic ones cannot cover them.
		for (int i = 0; i < keys.length; i++) {
			if (counts[i] == 0 || overrides[i] == null) continue;
			Component text = Component.translatable("gui.obsidian.processing." + keys[i]);
			occupied.add(new LabelBox(overrides[i].x, overrides[i].y, font.width(text), font.lineHeight));
		}
		for (int i = 0; i < keys.length; i++) {
			if (counts[i] == 0) continue;
			Component text = Component.translatable("gui.obsidian.processing." + keys[i]);
			ScreenStyle.Position at = overrides[i];
			if (at == null) {
				LabelBox group = slotBounds(menu, starts[i], counts[i]);
				int width1 = font.width(text), height1 = font.lineHeight;
				int centered = group.x + (group.width - width1) / 2;
				int middle = group.y + (group.height - height1) / 2;
				LabelBox[] candidates = {
						new LabelBox(centered, group.y - height1 - 3, width1, height1),
						new LabelBox(centered, group.y + group.height + 3, width1, height1),
						new LabelBox(group.x + group.width + 3, middle, width1, height1),
						new LabelBox(group.x - width1 - 3, middle, width1, height1)
				};
				for (LabelBox candidate : candidates) {
					if (candidate.x < 4 || candidate.y < 18 || candidate.x + candidate.width > width1 - 4
							|| candidate.y + candidate.height > inventoryLabel
							|| occupied.stream().anyMatch(candidate::overlaps)) continue;
					at = new ScreenStyle.Position(candidate.x, candidate.y);
					occupied.add(candidate);
					break;
				}
			}
			// Crowded layouts keep controls readable; a pack can explicitly place the caption elsewhere.
			if (at != null) captions.add(new Caption(text, at.x, at.y));
		}
		return captions;
	}

	private static LabelBox slotBounds(ProcessingMenu menu, int first, int count) {
		int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = Integer.MIN_VALUE, bottom = Integer.MIN_VALUE;
		for (int i = first; i < first + count; i++) {
			Slot slot = menu.slots.get(i);
			int inset = largeResult(menu) && slot == menu.resultSlot() ? 5 : 1;
			left = Math.min(left, slot.x - inset);
			top = Math.min(top, slot.y - inset);
			right = Math.max(right, slot.x + 16 + inset);
			bottom = Math.max(bottom, slot.y + 16 + inset);
		}
		return new LabelBox(left, top, right - left, bottom - top);
	}

	private record LabelBox(int x, int y, int width, int height) {
		boolean overlaps(LabelBox other) {
			return x < other.x + other.width && x + width > other.x && y < other.y + other.height && y + height > other.y;
		}
	}

	/** Draws the screen heading and inventory caption. */
	public static void titles(
			GuiGraphicsExtractor graphics,
			Font font,
			ScreenStyle gui,
			Component title,
			Component inventoryTitle,
			int titleX,
			int titleY,
			int inventoryX,
			int inventoryY
	) {
		Component heading = gui.heading() == null
				? title
				: gui.heading();

		graphics.text(
				font,
				heading,
				titleX,
				titleY,
				colour(gui.colors.text),
				gui.textShadow
		);

		graphics.text(
				font,
				inventoryTitle,
				inventoryX,
				inventoryY,
				colour(gui.colors.textSecondary),
				gui.textShadow
		);
	}

	/**
	 * Draws the screen's decorations: the text and sprites a pack put on the panel. Drawn over the panel and its
	 * slot wells, so a banner sits behind the items rather than over them.
	 */
	public static void decorations(GuiGraphicsExtractor graphics, Font font, ScreenStyle gui, int leftPos, int topPos) {
		if (gui.decorations == null) return;
		for (ScreenStyle.Decoration decoration : gui.decorations) {
			if (decoration == null) continue;
			if (decoration.type == ScreenStyle.Decoration.Kind.SPRITE) {
				sprite(graphics, decoration.sprite, leftPos + decoration.x, topPos + decoration.y,
						decoration.width, decoration.height);
				continue;
			}

			Component text = decoration.text.getName();
			int x = leftPos + decoration.x - (decoration.centered ? font.width(text) / 2 : 0);
			graphics.text(font, text, x, topPos + decoration.y,
					colour(decoration.color != null ? decoration.color : gui.colors.text),
					decoration.shadow != null ? decoration.shadow : gui.textShadow);
		}
	}

	/**
	 * The tooltip of whichever decoration the cursor is over, or null. Text is measured, so a label's tooltip
	 * follows the words rather than a box the pack has to work out.
	 */
	public static @Nullable Component decorationTooltip(
			Font font, ScreenStyle gui, int leftPos, int topPos, int mouseX, int mouseY) {
		if (gui.decorations == null) return null;
		for (ScreenStyle.Decoration decoration : gui.decorations) {
			if (decoration == null || decoration.tooltip == null) continue;

			int width = decoration.type == ScreenStyle.Decoration.Kind.SPRITE
					? decoration.width : font.width(decoration.text.getName());
			int height = decoration.type == ScreenStyle.Decoration.Kind.SPRITE ? decoration.height : font.lineHeight;
			int x = leftPos + decoration.x - (decoration.type == ScreenStyle.Decoration.Kind.TEXT && decoration.centered
					? width / 2 : 0);
			int y = topPos + decoration.y;

			if (mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height) {
				return decoration.tooltip.getName();
			}
		}
		return null;
	}

	/**
	 * Starts the transform a screen is drawn under while it opens, and always pushes, so every caller pairs it
	 * with {@link #endOpen}. Once the opening is over this leaves the screen exactly where it was.
	 *
	 * @param openedAt when the screen opened, in {@link net.minecraft.util.Util#getMillis()} terms
	 */
	public static void beginOpen(GuiGraphicsExtractor graphics, ScreenStyle gui, long openedAt,
	                             int centreX, int centreY) {
		graphics.pose().pushMatrix();
		ScreenStyle.Animation animation = gui.animation;
		if (animation.open == ScreenStyle.Animation.Open.NONE || animation.openMillis <= 0) return;

		long since = Util.getMillis() - openedAt;
		if (since >= animation.openMillis) return;

		float progress = since / (float) animation.openMillis;
		float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
		switch (animation.open) {
			case GROW -> {
				float scale = 0.9F + 0.1F * eased;
				graphics.pose().translate(centreX, centreY);
				graphics.pose().scale(scale, scale);
				graphics.pose().translate(-centreX, -centreY);
			}
			case SLIDE -> graphics.pose().translate(0.0F, -16.0F * (1.0F - eased));
			case NONE -> {
			}
		}
	}

	/** Ends what {@link #beginOpen} started. */
	public static void endOpen(GuiGraphicsExtractor graphics) {
		graphics.pose().popMatrix();
	}

	/** Plays the sound a screen asked to open with, for the player who opened it. */
	public static void playOpenSound(ScreenStyle gui) {
		Identifier id = gui.animation.openSound;
		if (id == null) return;
		BuiltInRegistries.SOUND_EVENT.get(id).ifPresent(sound ->
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound)));
	}

	/**
	 * Reports each sprite this screen names that no resource pack provides — which would otherwise only show up as
	 * the missing texture. Once per sprite, when a screen naming it first opens.
	 */
	public static void checkSprites(ScreenStyle gui) {
		ScreenStyle.Textures textures = gui.textures;
		List<Identifier> named = new ArrayList<>(Arrays.asList(textures.panel, textures.slot, textures.largeSlot,
				textures.recess, textures.progress, textures.progressEmpty, textures.fuel, textures.fuelEmpty,
				textures.button, textures.buttonHovered, textures.buttonSelected, textures.buttonSelectedHovered,
				textures.buttonUnavailable, textures.scroller, textures.scrollerDisabled));
		ScreenStyle.SlotStyles styles = gui.slotStyles;
		for (ScreenStyle.SlotStyle style : new ScreenStyle.SlotStyle[]{styles.input, styles.fuel, styles.output,
				styles.inventory, styles.contents}) {
			named.addAll(Arrays.asList(style.texture, style.largeTexture, style.emptyIcon));
		}
		if (gui.decorations != null) {
			for (ScreenStyle.Decoration decoration : gui.decorations) {
				if (decoration != null) named.add(decoration.sprite);
			}
		}

		TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
		for (Identifier sprite : named) {
			if (sprite == null || !CHECKED_SPRITES.add(sprite)) continue;
			if (atlas.getSprite(sprite) == atlas.missingSprite()) {
				Obsidian.LOGGER.warn("Processing screen sprite \"{}\" does not exist; a GUI sprite belongs at assets/{}/textures/gui/sprites/{}.png",
						sprite, sprite.getNamespace(), sprite.getPath());
			}
		}
	}

	private enum IndicatorShape {
		ARROW,
		FLAME
	}
}
