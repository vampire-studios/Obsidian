package io.github.vampirestudios.obsidian.client;

import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.api.obsidian.ui.HUD;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Draws every pack-defined {@link HUD}.
 *
 * <p>Nothing here is authoritative. Counters arrive from the server through {@link ClientPlayerState},
 * and the rest is read off the client's own copy of the player — the same numbers vanilla's HUD uses.
 */
public final class PackHud {

	/** Item stacks for icons and cooldown lookups, made once per item instead of once per frame. */
	private static final Map<Identifier, ItemStack> STACKS = new HashMap<>();

	private PackHud() {
	}

	public static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Const.id("pack_hud"),
				PackHud::render);
	}

	private static void render(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		Player player = client.player;
		if (player == null || player.isSpectator()) return;

		for (HUD hud : ContentRegistries.HUDS) {
			if (hud.elements == null || hud.elements.isEmpty() || !holds(hud.visibleWhen, player)) continue;

			int originX = anchorX(hud.anchor, graphics.guiWidth()) + hud.x;
			int originY = anchorY(hud.anchor, graphics.guiHeight()) + hud.y;
			for (HUD.Element element : hud.elements) {
				if (element == null || !holds(element.visibleWhen, player)) continue;
				draw(graphics, client.font, player, element, originX + element.x, originY + element.y);
			}
		}
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Player player, HUD.Element element, int x, int y) {
		String type = element.type == null ? "text" : element.type.toLowerCase(Locale.ROOT);
		switch (type) {
			case "bar" -> drawBar(graphics, player, element, x, y);
			case "icon" -> drawIcon(graphics, element, x, y);
			default -> drawText(graphics, font, player, element, x, y);
		}
	}

	private static void drawBar(GuiGraphicsExtractor graphics, Player player, HUD.Element element, int x, int y) {
		int width = Math.max(1, element.width);
		int height = Math.max(1, element.height);
		double max = maxOf(element, player);
		double fraction = max <= 0.0D ? 0.0D : Math.max(0.0D, Math.min(1.0D, resolve(element.value, player) / max));

		if (element.border != null) {
			graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, color(element.border, 0xFF000000));
		}
		graphics.fill(x, y, x + width, y + height, color(element.background, 0x80000000));

		int fill = color(element.color, 0xFFFFFFFF);
		String direction = element.direction == null ? "right" : element.direction.toLowerCase(Locale.ROOT);
		switch (direction) {
			case "left" -> graphics.fill(x + width - (int) Math.round(width * fraction), y, x + width, y + height, fill);
			case "up" -> graphics.fill(x, y + height - (int) Math.round(height * fraction), x + width, y + height, fill);
			case "down" -> graphics.fill(x, y, x + width, y + (int) Math.round(height * fraction), fill);
			default -> graphics.fill(x, y, x + (int) Math.round(width * fraction), y + height, fill);
		}
	}

	private static void drawText(GuiGraphicsExtractor graphics, Font font, Player player, HUD.Element element, int x, int y) {
		if (element.text == null || element.text.isEmpty()) return;

		String text = element.text;
		if (text.indexOf('{') >= 0) {
			double value = resolve(element.value, player);
			double max = maxOf(element, player);
			text = text.replace("{value}", format(value))
					.replace("{max}", format(max))
					.replace("{percent}", max <= 0.0D ? "0" : String.valueOf(Math.round(value / max * 100.0D)));
		}

		String align = element.align == null ? "left" : element.align.toLowerCase(Locale.ROOT);
		int left = switch (align) {
			case "center" -> x - font.width(text) / 2;
			case "right" -> x - font.width(text);
			default -> x;
		};
		graphics.text(font, text, left, y, color(element.color, 0xFFFFFFFF), element.shadow);
	}

	private static void drawIcon(GuiGraphicsExtractor graphics, HUD.Element element, int x, int y) {
		if (element.item != null) {
			ItemStack stack = stackOf(element.item);
			if (!stack.isEmpty()) graphics.fakeItem(stack, x, y);
			return;
		}

		int width = Math.max(1, element.width);
		int height = Math.max(1, element.height);
		if (element.sprite != null) {
			graphics.blitSprite(GuiPipeline.TEXTURED, element.sprite, x, y, width, height);
		} else if (element.texture != null) {
			graphics.blit(GuiPipeline.TEXTURED, element.texture, x, y, 0.0F, 0.0F, width, height, width, height);
		}
	}

	// -- values ------------------------------------------------------------------------------------

	private static boolean holds(HUD.@Nullable Check check, Player player) {
		if (check == null) return true;
		double value = resolve(check.value, player);
		if (check.equals != null) return value == check.equals;
		if (check.min == null && check.max == null) return value != 0.0D;
		if (check.min != null && value < check.min) return false;
		return check.max == null || value <= check.max;
	}

	private static double maxOf(HUD.Element element, Player player) {
		if (element.max instanceof Number number) return number.doubleValue();
		if (element.max instanceof String source) return resolve(source, player);
		return 1.0D;
	}

	/** Reads one value source. Anything unreadable is zero, which draws as an empty bar rather than a crash. */
	private static double resolve(@Nullable String source, Player player) {
		if (source == null || source.isBlank()) return 0.0D;

		int split = source.indexOf(':');
		String kind = split < 0 ? source : source.substring(0, split);
		String argument = split < 0 ? "" : source.substring(split + 1);

		switch (kind) {
			case "counter":
			case "flag":
				return ClientPlayerState.get(argument);
			case "health":
				return player.getHealth();
			case "max_health":
				return player.getMaxHealth();
			case "absorption":
				return player.getAbsorptionAmount();
			case "food":
				return player.getFoodData().getFoodLevel();
			case "saturation":
				return player.getFoodData().getSaturationLevel();
			case "armor":
				return player.getArmorValue();
			case "air":
				return Math.max(0, player.getAirSupply());
			case "max_air":
				return player.getMaxAirSupply();
			case "experience_level":
				return player.experienceLevel;
			case "experience_progress":
				return player.experienceProgress;
			case "held_durability": {
				ItemStack held = player.getMainHandItem();
				return held.isDamageableItem() ? held.getMaxDamage() - held.getDamageValue() : 0.0D;
			}
			case "held_max_durability": {
				ItemStack held = player.getMainHandItem();
				return held.isDamageableItem() ? held.getMaxDamage() : 0.0D;
			}
			case "attribute": {
				Identifier id = Identifier.tryParse(argument);
				var attribute = id == null ? null : BuiltInRegistries.ATTRIBUTE.get(id).orElse(null);
				return attribute != null && player.getAttributes().hasAttribute(attribute) ? player.getAttributeValue(attribute) : 0.0D;
			}
			case "effect": {
				Identifier id = Identifier.tryParse(argument);
				var effect = id == null ? null : BuiltInRegistries.MOB_EFFECT.get(id).orElse(null);
				MobEffectInstance active = effect == null ? null : player.getEffect(effect);
				if (active == null) return 0.0D;
				// An endless effect has no time left to show; one is enough to say "it is there".
				return active.isInfiniteDuration() ? 1.0D : active.getDuration();
			}
			case "cooldown": {
				Identifier id = Identifier.tryParse(argument);
				ItemStack stack = id == null ? ItemStack.EMPTY : stackOf(id);
				return stack.isEmpty() ? 0.0D : player.getCooldowns().getCooldownPercent(stack, 0.0F);
			}
			default:
				try {
					return Double.parseDouble(source);
				} catch (NumberFormatException notANumber) {
					return 0.0D;
				}
		}
	}

	private static ItemStack stackOf(Identifier id) {
		return STACKS.computeIfAbsent(id, key -> {
			Item item = BuiltInRegistries.ITEM.getOptional(key).orElse(null);
			return item == null ? ItemStack.EMPTY : new ItemStack(item);
		});
	}

	private static String format(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.1f", value);
	}

	// -- layout ------------------------------------------------------------------------------------

	private static int anchorX(@Nullable String anchor, int width) {
		String name = anchor == null ? "" : anchor.toLowerCase(Locale.ROOT);
		if (name.endsWith("right")) return width;
		if (name.endsWith("left")) return 0;
		return name.isEmpty() ? 0 : width / 2;
	}

	private static int anchorY(@Nullable String anchor, int height) {
		String name = anchor == null ? "" : anchor.toLowerCase(Locale.ROOT);
		if (name.startsWith("bottom")) return height;
		if (name.startsWith("top")) return 0;
		return name.isEmpty() ? 0 : height / 2;
	}

	/** Reads {@code #RRGGBB} or {@code #AARRGGBB}. Six digits are opaque. */
	private static int color(@Nullable String declared, int fallback) {
		if (declared == null) return fallback;
		String hex = declared.startsWith("#") ? declared.substring(1) : declared;
		try {
			long parsed = Long.parseLong(hex, 16);
			return hex.length() <= 6 ? (int) (0xFF000000L | parsed) : (int) parsed;
		} catch (NumberFormatException invalid) {
			return fallback;
		}
	}
}
