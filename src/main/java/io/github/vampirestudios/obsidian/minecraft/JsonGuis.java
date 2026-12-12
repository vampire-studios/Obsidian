package io.github.vampirestudios.obsidian.minecraft;

import io.github.vampirestudios.obsidian.api.EventActionHandler;
import io.github.vampirestudios.obsidian.api.InteractionContext;
import io.github.vampirestudios.obsidian.api.obsidian.ui.GUI;
import io.github.vampirestudios.obsidian.network.GuiClickPayload;
import io.github.vampirestudios.obsidian.network.JsonGuiPayload;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.registry.OMenus;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import io.github.vampirestudios.obsidian.minecraft.menu.MenuStorageData;
import io.github.vampirestudios.obsidian.minecraft.menu.ScratchContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Map;

/**
 * Opens the screens a pack defines in {@code gui}, and runs what their widgets do.
 *
 * <p>A screen is opened for one player with its definition sent alongside, so a player without the pack
 * still sees it. Clicking a widget sends only its name back; the actions it runs are read from the screen
 * the server opened, never from the packet.
 */
public final class JsonGuis {

	private static final Logger LOGGER = LogManager.getLogger();

	private JsonGuis() {
	}

	/** Opens the screen a pack registered under {@code id}, or reports that there is none. */
	public static void open(Player player, Identifier id) {
		GUI gui = ContentRegistries.GUIS.getValue(id);
		if (gui == null) {
			LOGGER.warn("No screen called \"{}\"; a pack's own live in content/<namespace>/gui.", id);
			return;
		}
		open(player, gui);
	}

	/** Opens a screen the caller already has, which is what an action with an inline definition would want. */
	public static void open(Player player, GUI gui) {
		if (player.level().isClientSide()) return;
		try {
			// Reports a look that names no preset, or places something off the screen, before the menu opens.
			gui.resolvedStyle();
		} catch (RuntimeException invalid) {
			LOGGER.warn("Screen \"{}\" has a style that cannot be read: {}", gui.id, invalid.getMessage());
			return;
		}
		player.openMenu(new Opened(gui));
	}

	/**
	 * Runs what a clicked widget does. The menu is checked against the one the player actually has open, so a
	 * packet naming another screen, or a widget that screen does not have, does nothing.
	 */
	public static void clicked(ServerPlayer player, GuiClickPayload payload) {
		if (!(player.containerMenu instanceof JsonGuiMenu menu) || menu.containerId != payload.containerId()) {
			return;
		}

		GUI gui = menu.gui();
		if (!hasWidget(gui, payload.widget())) {
			LOGGER.warn("Screen \"{}\" has no widget called \"{}\".", gui.id, payload.widget());
			return;
		}

		InteractionContext ctx = InteractionContext.of(player);
		for (Map<String, Object> actionConfig : gui.getEventActions(payload.widget())) {
			EventActionHandler.dispatch(ctx, (String) actionConfig.get("action"), actionConfig, payload.widget());
		}
	}

	private static boolean hasWidget(GUI gui, String id) {
		if (gui.widgets == null || id == null) return false;
		for (GUI.Widget widget : gui.widgets) {
			if (widget != null && id.equals(widget.id)) return true;
		}
		return false;
	}

	/** One opened screen: its definition goes with the packet, and its slots live for as long as the menu. */
	private record Opened(GUI gui) implements ExtendedMenuProvider<JsonGuiPayload> {

		@Override
		public JsonGuiPayload getScreenOpeningData(ServerPlayer player) {
			return JsonGuiPayload.of(gui);
		}

		@Override
		public Component getDisplayName() {
			return gui.title == null ? Component.empty() : Component.literal(gui.title);
		}

		@Override
		public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
			int slots = gui.slots == null ? 0 : gui.slots.length;
			// The screen's store when it keeps one; otherwise slots that last as long as it is open, as a crafting
			// grid's do, and are handed back when it closes.
			Container container = player instanceof ServerPlayer server
					? MenuStorageData.containerFor(server, gui.storage, gui.id, slots, String.valueOf(gui.id))
					: new ScratchContainer(slots);
			return new JsonGuiMenu(OMenus.JSON_GUI, syncId, inventory, container, gui);
		}
	}
}
