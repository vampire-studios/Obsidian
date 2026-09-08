package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class ContentPackEditorScreen extends Screen {

	private final @Nullable Screen parent;
	private final List<Path> addonDirs = new ArrayList<>();
	private final List<Path> contentFiles = new ArrayList<>();

	private int addonIndex = 0;
	private int fileIndex = 0;

	private Button selectedAddonButton;
	private Button selectedFileButton;

	public ContentPackEditorScreen(@Nullable Screen parent) {
		super(Component.translatable("gui.obsidian.editor.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		super.init();
		this.clearWidgets();

		int left = this.width / 2 - 155;
		int top = this.height / 2 - 80;

		this.addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.editor.refresh"), _ -> refreshData())
				.bounds(left, top, 100, 20)
				.build());
		this.addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.editor.validate"), _ ->
				this.minecraft.gui.setScreen(new PackValidationScreen(this)))
				.bounds(left + 105, top, 100, 20)
				.build());
		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), _ -> onClose())
				.bounds(left + 210, top, 100, 20)
				.build());

		this.addRenderableWidget(Button.builder(Component.literal("<"), _ -> cycleAddon(-1))
				.bounds(left, top + 30, 20, 20)
				.build());
		this.selectedAddonButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.editor.no_addon"), _ -> openSelectedAddon())
				.bounds(left + 25, top + 30, 260, 20)
				.build());
		this.addRenderableWidget(Button.builder(Component.literal(">"), _ -> cycleAddon(1))
				.bounds(left + 290, top + 30, 20, 20)
				.build());

		this.addRenderableWidget(Button.builder(Component.literal("<"), _ -> cycleFile(-1))
				.bounds(left, top + 60, 20, 20)
				.build());
		this.selectedFileButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.editor.no_files"), _ -> openSelectedFile())
				.bounds(left + 25, top + 60, 260, 20)
				.build());
		this.addRenderableWidget(Button.builder(Component.literal(">"), _ -> cycleFile(1))
				.bounds(left + 290, top + 60, 20, 20)
				.build());

		this.addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.editor.open_root"), _ -> openAddonsRoot())
				.bounds(left, top + 95, 150, 20)
				.build());
		this.addRenderableWidget(Button.builder(Component.translatable("gui.obsidian.editor.open_content"), _ -> openSelectedContentFolder())
				.bounds(left + 160, top + 95, 150, 20)
				.build());

		refreshData();
	}

	private void refreshData() {
		addonDirs.clear();
		Path addonsRoot = ObsidianAddonLoader.OBSIDIAN_ADDON_DIRECTORY.toPath();
		if (Files.isDirectory(addonsRoot)) {
			try (Stream<Path> stream = Files.list(addonsRoot)) {
				stream.filter(Files::isDirectory)
						.sorted(Comparator.comparing(p -> p.getFileName().toString()))
						.forEach(addonDirs::add);
			} catch (IOException ignored) {
			}
		}

		if (addonDirs.isEmpty()) {
			addonIndex = 0;
		} else {
			addonIndex = clampIndex(addonIndex, addonDirs.size());
		}

		refreshFilesForSelectedAddon();
		updateButtons();
	}

	private void refreshFilesForSelectedAddon() {
		contentFiles.clear();
		Path contentRoot = getSelectedContentRoot();
		if (contentRoot != null && Files.isDirectory(contentRoot)) {
			try (Stream<Path> stream = Files.walk(contentRoot)) {
				stream.filter(Files::isRegularFile)
						.filter(path -> io.github.vampirestudios.obsidian.utils.AddonFormats.isSupported(path.toFile()))
						.sorted(Comparator.comparing(Path::toString))
						.forEach(contentFiles::add);
			} catch (IOException ignored) {
			}
		}

		if (contentFiles.isEmpty()) {
			fileIndex = 0;
		} else {
			fileIndex = clampIndex(fileIndex, contentFiles.size());
		}
	}

	private void cycleAddon(int delta) {
		if (addonDirs.isEmpty()) return;
		addonIndex = wrapIndex(addonIndex + delta, addonDirs.size());
		refreshFilesForSelectedAddon();
		updateButtons();
	}

	private void cycleFile(int delta) {
		if (contentFiles.isEmpty()) return;
		fileIndex = wrapIndex(fileIndex + delta, contentFiles.size());
		updateButtons();
	}

	private void updateButtons() {
		if (selectedAddonButton != null) {
			Path addon = getSelectedAddonDir();
			selectedAddonButton.setMessage(addon == null
					? Component.translatable("gui.obsidian.editor.no_addon")
					: Component.literal(addon.getFileName().toString()));
			selectedAddonButton.active = addon != null;
		}
		if (selectedFileButton != null) {
			Path file = getSelectedContentFile();
			selectedFileButton.setMessage(file == null
					? Component.translatable("gui.obsidian.editor.no_files")
					: Component.literal(trimToWidth(file.getFileName().toString(), 34)));
			selectedFileButton.active = file != null;
		}
	}

	private void openAddonsRoot() {
		openPath(ObsidianAddonLoader.OBSIDIAN_ADDON_DIRECTORY.toPath());
	}

	private void openSelectedAddon() {
		Path addon = getSelectedAddonDir();
		if (addon != null) {
			openPath(addon);
		}
	}

	private void openSelectedContentFolder() {
		Path contentRoot = getSelectedContentRoot();
		if (contentRoot != null) {
			openPath(contentRoot);
		}
	}

	private void openSelectedFile() {
		Path file = getSelectedContentFile();
		if (file != null) {
			openPath(file);
		}
	}

	private void openPath(Path path) {
		Util.getPlatform().openPath(path);
	}

	private @Nullable Path getSelectedAddonDir() {
		if (addonDirs.isEmpty()) return null;
		if (addonIndex < 0 || addonIndex >= addonDirs.size()) return null;
		return addonDirs.get(addonIndex);
	}

	private @Nullable Path getSelectedContentRoot() {
		Path addon = getSelectedAddonDir();
		if (addon == null) return null;
		return addon.resolve("content");
	}

	private @Nullable Path getSelectedContentFile() {
		if (contentFiles.isEmpty()) return null;
		if (fileIndex < 0 || fileIndex >= contentFiles.size()) return null;
		return contentFiles.get(fileIndex);
	}

	private static int wrapIndex(int value, int size) {
		if (size <= 0) return 0;
		int wrapped = value % size;
		return wrapped < 0 ? wrapped + size : wrapped;
	}

	private static int clampIndex(int value, int size) {
		if (size <= 0) return 0;
		return Math.max(0, Math.min(size - 1, value));
	}

	private static String trimToWidth(String value, int maxChars) {
		if (value.length() <= maxChars) return value;
		return value.substring(0, Math.max(0, maxChars - 3)) + "...";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);

		int left = this.width / 2 - 155;
		int top = this.height / 2 - 80;

		graphics.text(this.font, Component.translatable("gui.obsidian.editor.hint"), left, top - 12, 0xFFB0B0B0, false);
		Path selectedFile = getSelectedContentFile();
		if (selectedFile != null) {
			graphics.text(this.font, Component.translatable("gui.obsidian.editor.selected",
					trimToWidth(selectedFile.toString(), 60)), left, top + 124, 0xFFFFFFFF, false);
		} else {
			graphics.text(this.font, Component.translatable("gui.obsidian.editor.none_detected"), left, top + 124, 0xFFFF8080, false);
		}
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}
}
