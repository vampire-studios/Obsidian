package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import io.github.vampirestudios.obsidian.registry.Registries;
import io.github.vampirestudios.obsidian.validation.PackValidator;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** A paged report stays usable with thousands of findings without creating thousands of widgets. */
public class PackValidationScreen extends Screen {
	private final Screen parent;
	private PackValidator.Report report;
	private boolean scanning;
	private boolean errorsOnly;
	private String query = "";
	private String failure;
	private int page;
	private int pageSize;
	private int generation;
	private Button refresh;
	private Button previous;
	private Button next;
	private final List<Button> rows = new ArrayList<>();
	private List<PackValidator.Issue> filtered = List.of();

	public PackValidationScreen(Screen parent) {
		super(Component.translatable("gui.obsidian.validation.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int left = Math.max(10, width / 2 - 280);
		int usableWidth = width - left * 2;
		int buttonWidth = (usableWidth - 12) / 3;
		refresh = addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.validation.revalidate"), _ -> scan())
				.bounds(left, 32, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(severityLabel(), button -> {
			errorsOnly = !errorsOnly;
			button.setMessage(severityLabel());
			page = 0;
			filter();
		}).bounds(left + buttonWidth + 6, 32, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), _ -> onClose())
				.bounds(left + (buttonWidth + 6) * 2, 32, buttonWidth, 20).build());

		EditBox search = new EditBox(font, left, 59, usableWidth, 20, Component.translatable("gui.obsidian.validation.search"));
		search.setMaxLength(256);
		search.setHint(Component.translatable("gui.obsidian.validation.search_hint"));
		search.setValue(query);
		search.setResponder(value -> {
			query = value;
			page = 0;
			filter();
		});
		addRenderableWidget(search);

		rows.clear();
		pageSize = Math.max(1, (height - 157) / 24);
		for (int i = 0; i < pageSize; i++) {
			final int row = i;
			rows.add(addRenderableWidget(Button.builder(Component.empty(), _ -> open(row))
					.bounds(left, 105 + i * 24, usableWidth, 20).build()));
		}
		previous = addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.validation.previous"), _ -> {
			page--;
			filter();
		}).bounds(left, height - 29, 85, 20).build());
		next = addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.validation.next"), _ -> {
			page++;
			filter();
		}).bounds(width - left - 85, height - 29, 85, 20).build());
		filter();
		if (report == null && !scanning && failure == null) {
			scan();
		}
	}

	private void scan() {
		if (scanning) {
			return;
		}
		scanning = true;
		failure = null;
		refresh.active = false;
		int token = ++generation;
		Set<String> modules = new HashSet<>();
		Registries.ADDON_MODULE_REGISTRY.forEach(module -> modules.add(module.getType()));
		var mods = new HashMap<String, String>();
		FabricLoader.getInstance().getAllMods().forEach(mod ->
				mods.put(mod.getMetadata().getId(), mod.getMetadata().getVersion().getFriendlyString()));
		Set<Identifier> assets = new HashSet<>(minecraft.getResourceManager()
				.listResources("models", id -> id.getPath().endsWith(".json")).keySet());
		assets.addAll(minecraft.getResourceManager()
				.listResources("textures", id -> id.getPath().endsWith(".png")).keySet());
		Path directory = ObsidianAddonLoader.OBSIDIAN_ADDON_DIRECTORY.toPath();
		Path cache = FabricLoader.getInstance().getGameDir().resolve(".obsidian/pack-cache/obsidian_addons");
		var environment = new PackValidator.Environment(Set.copyOf(BuiltInRegistries.ITEM.keySet()),
				Set.copyOf(BuiltInRegistries.BLOCK.keySet()), Set.copyOf(assets), Set.copyOf(modules),
				java.util.Map.copyOf(mods), cache);
		CompletableFuture.supplyAsync(() -> PackValidator.validate(directory, environment))
				.whenComplete((result, error) -> minecraft.execute(() -> {
					if (token != generation) {
						return;
					}
					scanning = false;
					if (error != null) {
						failure = error.getMessage();
					} else {
						report = result;
					}
					page = 0;
					filter();
				}));
	}

	private void filter() {
		String search = query.toLowerCase(Locale.ROOT);
		filtered = report == null ? List.of() : report.issues().stream()
				.filter(issue -> !errorsOnly || issue.severity() == PackValidator.Severity.ERROR)
				.filter(issue -> (issue.file() + " " + issue.message()).toLowerCase(Locale.ROOT).contains(search))
				.toList();
		page = Math.clamp(page, 0, Math.max(0, (filtered.size() - 1) / Math.max(1, pageSize)));
		for (int row = 0; row < rows.size(); row++) {
			Button button = rows.get(row);
			int index = page * pageSize + row;
			button.visible = index < filtered.size();
			if (button.visible) {
				var issue = filtered.get(index);
				String label = Component.translatable("gui.obsidian.validation.row",
						severity(issue.severity()), issue.file().getFileName().toString(), issue.message()).getString();
				button.setMessage(Component.literal(font.plainSubstrByWidth(label, button.getWidth() - 12)));
				button.setTooltip(Tooltip.create(Component.translatable("gui.obsidian.validation.row_tooltip",
						issue.file().toString(), issue.message())));
			}
		}
		if (previous != null) {
			previous.active = page > 0;
			next.active = (page + 1) * pageSize < filtered.size();
			refresh.active = !scanning;
		}
	}

	private Component severityLabel() {
		return Component.translatable(errorsOnly
				? "gui.obsidian.validation.errors_only"
				: "gui.obsidian.validation.errors_and_warnings");
	}

	private static Component severity(PackValidator.Severity severity) {
		return Component.translatable("gui.obsidian.validation.severity." + severity.name().toLowerCase(Locale.ROOT));
	}

	private void open(int row) {
		int index = page * pageSize + row;
		if (index < filtered.size()) {
			Util.getPlatform().openPath(filtered.get(index).file());
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, title, width / 2, 13, 0xFFFFFFFF);
		Component status;
		if (scanning) {
			status = Component.translatable("gui.obsidian.validation.scanning");
		} else if (failure != null) {
			status = Component.translatable("gui.obsidian.validation.failed", failure);
		} else if (report == null) {
			status = Component.translatable("gui.obsidian.validation.ready");
		} else {
			long errors = report.issues().stream().filter(issue -> issue.severity() == PackValidator.Severity.ERROR).count();
			status = Component.translatable("gui.obsidian.validation.summary", report.packs(), report.definitions(),
					errors, report.issues().size() - errors);
		}
		graphics.centeredText(font, font.plainSubstrByWidth(status.getString(), width - 24), width / 2, 88, 0xFFE0E0E0);
		if (!scanning && report != null && filtered.isEmpty()) {
			graphics.centeredText(font, Component.translatable("gui.obsidian.validation.no_findings"), width / 2, 113, 0xFF95DDB3);
		}
		graphics.centeredText(font, Component.translatable("gui.obsidian.validation.page", page + 1, filtered.size()),
				width / 2, height - 23, 0xFFE0E0E0);
	}

	@Override
	public void onClose() {
		generation++;
		scanning = false;
		minecraft.gui.setScreen(parent);
	}
}
