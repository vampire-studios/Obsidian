package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.configPack.ContentSources;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Local authoring inspection; it never requests or opens filesystem paths supplied by a server. */
public class PackInspectionScreen extends Screen {
	private final Screen parent;
	private final List<Component> details = new ArrayList<>();
	private ContentSources.Source source;
	private int page;
	private int pageSize;

	public PackInspectionScreen(Screen parent, boolean held) {
		super(Component.translatable("gui.obsidian.inspect.title"));
		this.parent = parent;
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null) {
			details.add(Component.translatable("gui.obsidian.inspect.no_target"));
			return;
		}
		Identifier id;
		boolean block = false;
		if (!held && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			var state = client.level.getBlockState(hit.getBlockPos());
			id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
			block = true;
			details.add(Component.translatable("gui.obsidian.inspect.state", state.toString()));
		} else {
			var stack = client.player.getMainHandItem();
			if (stack.isEmpty()) {
				details.add(Component.translatable("gui.obsidian.inspect.no_target"));
				return;
			}
			id = BuiltInRegistries.ITEM.getKey(stack.getItem());
			if (stack.getItem() instanceof BlockItem blockItem) {
				id = BuiltInRegistries.BLOCK.getKey(blockItem.getBlock());
				block = true;
			}
		}
		details.addFirst(Component.translatable("gui.obsidian.inspect.id", id.toString()));
		source = ContentSources.find(id, block);
		if (source != null) {
			details.add(Component.translatable("gui.obsidian.inspect.pack", source.pack()));
			details.add(Component.translatable("gui.obsidian.inspect.source", source.file().toString()));
		} else details.add(Component.translatable("gui.obsidian.inspect.no_source"));
		if (block) {
			var definition = ContentRegistries.BLOCKS.getValue(id);
			if (definition != null) {
				details.add(Component.translatable("gui.obsidian.inspect.type", definition.block_type));
				if (definition.template != null) details.add(Component.translatable("gui.obsidian.inspect.template", definition.template));
				if (definition.information != null && definition.information.name != null)
					details.add(Component.translatable("gui.obsidian.inspect.name", definition.information.name.getName().getString()));
				if (definition.events != null) details.add(Component.translatable("gui.obsidian.inspect.events", String.join(", ", definition.events.keySet())));
				if (definition.behaviour != null) {
					// Serialize only the small behavior object to list declared fields, including inherited settings.
					var behavior = io.github.vampirestudios.obsidian.BaseGson.GSON.toJsonTree(definition.behaviour).getAsJsonObject();
					details.add(Component.translatable("gui.obsidian.inspect.behaviors", String.join(", ", behavior.keySet())));
					if (definition.behaviour.processing != null) {
						var processing = definition.behaviour.processing;
						details.add(Component.translatable("gui.obsidian.inspect.processing", processing.type, processing.redstone, processing.comparator));
						for (var recipe : processing.recipes) details.add(Component.translatable("gui.obsidian.inspect.recipe", recipe.id));
					}
				}
			}
		} else {
			var definition = ContentRegistries.ITEMS.getValue(id);
			if (definition != null) {
				if (definition.template != null) details.add(Component.translatable("gui.obsidian.inspect.template", definition.template));
				if (definition.events != null) details.add(Component.translatable("gui.obsidian.inspect.events", String.join(", ", definition.events.keySet())));
			}
		}
	}

	@Override
	protected void init() {
		int left = 20;
		int usable = width - 40;
		pageSize = Math.max(1, (height - 105) / 24);
		page = Math.clamp(page, 0, Math.max(0, (details.size() - 1) / pageSize));
		for (int row = 0; row < pageSize && page * pageSize + row < details.size(); row++) {
			Component detail = details.get(page * pageSize + row);
			var button = addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(detail.getString(), usable - 12)), _ -> {})
					.bounds(left, 35 + row * 24, usable, 20).build());
			button.setTooltip(Tooltip.create(detail));
		}
		int buttonWidth = Math.max(40, (usable - 18) / 4);
		var previous = addRenderableWidget(Button.builder(Component.literal("<"), _ -> { page--; rebuildWidgets(); })
				.bounds(left, height - 55, buttonWidth, 20).build());
		previous.active = page > 0;
		var next = addRenderableWidget(Button.builder(Component.literal(">"), _ -> { page++; rebuildWidgets(); })
				.bounds(left + buttonWidth + 6, height - 55, buttonWidth, 20).build());
		next.active = (page + 1) * pageSize < details.size();
		var open = addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.inspect.open"), _ -> {
			if (source != null && Files.isRegularFile(source.file())) Util.getPlatform().openPath(source.file());
		}).bounds(left + (buttonWidth + 6) * 2, height - 55, buttonWidth, 20).build());
		open.active = source != null && Files.isRegularFile(source.file());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), _ -> onClose())
				.bounds(left + (buttonWidth + 6) * 3, height - 55, buttonWidth, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.text(font, title, 20, 15, 0xFFFFFFFF, false);
	}

	@Override
	public void onClose() { minecraft.gui.setScreen(parent); }
}
