package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.network.ObjectiveTrackerPayload;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** A compact, read-only HUD. Shared progress stays authoritative on the server. */
public final class ObjectiveTrackerHud {
	private static ObjectiveTrackerPayload current = ObjectiveTrackerPayload.EMPTY;
	private ObjectiveTrackerHud() { }

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ObjectiveTrackerPayload.TYPE, (payload, context) -> current = payload);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> current = ObjectiveTrackerPayload.EMPTY);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Const.id("objective_tracker"),
				ObjectiveTrackerHud::render);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
				ClientCommands.literal("obsidian").then(ClientCommands.literal("objectives").executes(context -> {
					if (!available()) { context.getSource().sendFeedback(Component.translatable("gui.obsidian.objective.none")); return 0; }
					context.getSource().sendFeedback(current.title());
					for (var row : current.rows()) {
						context.getSource().sendFeedback(row.label().copy().append(" — ").append(counter(row)));
						row.marker().ifPresent(pos -> context.getSource().sendFeedback(Component.translatable(
								"gui.obsidian.objective.position", pos.getX(), pos.getY(), pos.getZ())));
					}
					return current.rows().size();
				}))));
	}

	private static boolean available() {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && client.level != null && !client.player.isSpectator() && client.player.isAlive()
				&& client.level.dimension().identifier().equals(current.dimension()) && !current.rows().isEmpty();
	}

	private static Component counter(ObjectiveTrackerPayload.Row row) {
		return row.timed() ? Component.translatable("gui.obsidian.objective.seconds",
				String.format(Locale.ROOT, "%.1f", row.progress() / 20.0), String.format(Locale.ROOT, "%.1f", row.target() / 20.0))
				: Component.literal(row.progress() + " / " + row.target());
	}

	/** One row, already cut to width: everything about it but a marker's distance, which moves with the player. */
	private record Line(String label, String counter, boolean done, Optional<BlockPos> marker) {
	}

	/** The panel as last laid out, and what it was laid out from — rebuilt only when one of those changes. */
	private record Panel(ObjectiveTrackerPayload source, int width, int maximum, String title, List<Line> lines,
	                     String more, int height) {
	}

	private static Panel panel;

	/**
	 * The panel for this payload at this size. The payload changes a few times a second at most and the HUD draws
	 * every frame, so sorting the rows and resolving their text happens here, once per change, not per frame.
	 */
	private static Panel panel(Font font, int width, int maximum) {
		Panel known = panel;
		if (known != null && known.source() == current && known.width() == width && known.maximum() == maximum) return known;

		var rows = current.rows().stream().sorted(Comparator.comparing(row -> row.progress() >= row.target())).limit(maximum).toList();
		List<Line> lines = new ArrayList<>();
		int height = 18;
		for (var row : rows) {
			boolean done = row.progress() >= row.target();
			lines.add(new Line(font.plainSubstrByWidth((done ? "✓ " : "• ") + row.label().getString(), width),
					counter(row).getString(), done, done ? Optional.empty() : row.marker()));
			height += !done && row.marker().isPresent() ? 32 : 22;
		}
		int hidden = current.rows().size() - rows.size();
		String more = hidden > 0
				? font.plainSubstrByWidth(Component.translatable("gui.obsidian.objective.more", hidden).getString(), width) : "";
		if (hidden > 0) height += 12;
		panel = known = new Panel(current, width, maximum, font.plainSubstrByWidth(current.title().getString(), width),
				List.copyOf(lines), more, height);
		return known;
	}

	private static void render(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (!available() || client.gui.screen() != null) return;
		int width = Math.min(220, graphics.guiWidth() / 2 - 16);
		if (width < 90) return;
		int maximum = Math.clamp((graphics.guiHeight() - 64) / 32, 1, 6);
		Panel shown = panel(client.font, width, maximum);
		graphics.fill(5, 5, 15 + width, 9 + shown.height(), 0x99000000);
		graphics.text(client.font, shown.title(), 10, 10, 0xFFFFDD55, true);
		int y = 25;
		for (Line line : shown.lines()) {
			int color = line.done() ? 0xFF80FF80 : 0xFFFFFFFF;
			graphics.text(client.font, line.label(), 10, y, color, true);
			graphics.text(client.font, line.counter(), 20, y + 10, color, true);
			y += 22;
			if (line.marker().isPresent()) {
				var pos = line.marker().get();
				int distance = (int) Math.ceil(client.player.position().distanceTo(Vec3.atCenterOf(pos)));
				Component marker = Component.translatable("gui.obsidian.objective.marker", distance, pos.getX(), pos.getY(), pos.getZ());
				graphics.text(client.font, client.font.plainSubstrByWidth(marker.getString(), width - 10), 20, y - 1, 0xFFAAAAAA, true);
				y += 10;
			}
		}
		if (!shown.more().isEmpty()) graphics.text(client.font, shown.more(), 10, y, 0xFFAAAAAA, true);
	}
}
