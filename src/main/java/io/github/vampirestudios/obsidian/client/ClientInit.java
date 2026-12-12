package io.github.vampirestudios.obsidian.client;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.SubItemGroup;
import io.github.vampirestudios.obsidian.api.nexo.NexoItem;
import io.github.vampirestudios.obsidian.api.obsidian.ItemGroup;
import io.github.vampirestudios.obsidian.api.obsidian.PackText;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.entity.Entity;
import io.github.vampirestudios.obsidian.api.obsidian.item.*;
import io.github.vampirestudios.obsidian.api.obsidian.ui.GUI;
import io.github.vampirestudios.obsidian.client.palette.PaletteTintSource;
import io.github.vampirestudios.obsidian.client.renderer.*;
import io.github.vampirestudios.obsidian.client.screen.*;
import io.github.vampirestudios.obsidian.client.sound.PortalHumSound;
import io.github.vampirestudios.obsidian.configPack.LegacyObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import io.github.vampirestudios.obsidian.minecraft.JsonGui;
import io.github.vampirestudios.obsidian.minecraft.JsonGuiMenu;
import io.github.vampirestudios.obsidian.minecraft.obsidian.DisplayBlockEntity;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ItemImpl;
import io.github.vampirestudios.obsidian.minecraft.obsidian.PortalEntity;
import io.github.vampirestudios.obsidian.minecraft.obsidian.SlottedBlockLogic;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.registry.OBE;
import io.github.vampirestudios.obsidian.registry.OMenus;
import io.github.vampirestudios.obsidian.registry.Registries;
import io.github.vampirestudios.obsidian.threadhandlers.assets_temp.*;
import io.github.vampirestudios.obsidian.utils.Utils;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.vampirestudios.packwright.api.RuntimeResourcePack;
import net.vampirestudios.packwright.api.SidedPackwrightCallback;
import net.vampirestudios.packwright.assets.lang.Lang;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class ClientInit implements ClientModInitializer {

	/**
	 * This is a map from the addon id to a map from the language id to a map from the translation key to the translation.<br>
	 * <code>Map< AddonID, Map< LanguageID, Map< TranslationKey, Translation > > ></code>
	 */
	public static final Map<String, Map<String, Map<String, String>>> translationMap = new HashMap<>();

	private static void generateCreativeTabTranslations(String id) {
		ContentRegistries.CREATIVE_TABS.entrySet().forEach(entry -> {
			Identifier tabId = entry.getKey().identifier();
			if (!tabId.getNamespace().equals(id)) return;
			addTabTranslations(tabId, entry.getValue().nameInformation);
		});

		ContentRegistries.ITEM_GROUPS.entrySet().forEach(entry -> {
			Identifier tabId = entry.getKey().identifier();
			if (!tabId.getNamespace().equals(id)) return;
			addTabTranslations(tabId, entry.getValue().name);
		});
	}

	private static void addTabTranslations(Identifier tabId, PackText name) {
		if (name == null) return;

		String key = "itemGroup." + tabId.toLanguageKey();
		if (name.translations != null && !name.translations.isEmpty()) {
			name.translations.forEach((languageId, translation) ->
					addTranslation(tabId.getNamespace(), languageId, key, translation));
		} else if (name.text != null && !name.text.isEmpty()) {
			addTranslation(tabId.getNamespace(), "en_us", key, name.text);
		}
	}

	public static void addTranslation(String addonId, String languageId, String translationKey, String translation) {
		if (addonId == null || languageId == null || translationKey == null || translation == null) return;
		synchronized (translationMap) {
			Map<String, Map<String, String>> addonTranslations = translationMap.computeIfAbsent(addonId, _ -> new HashMap<>());
			Map<String, String> addonLanguageTranslations = addonTranslations.computeIfAbsent(languageId, _ -> new HashMap<>());
			addonLanguageTranslations.put(translationKey, translation);
		}
	}

	@Override
	public void onInitializeClient() {
		Obsidian.LOGGER.info("You're now running Obsidian v{} on client-side for {}", Const.MOD_VERSION, SharedConstants.getCurrentVersion().name());

//        ContentPackSyncNetworking.registerClientReceivers();

		PaletteTintSource.register();
		KeyAbilityClient.register();
		PackHud.register();

		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Obsidian.SEAT, SeatEntityRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Obsidian.THROWN_KNIFE, ThrownItemRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Obsidian.PROJECTILE, ThrownItemRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Obsidian.PROJECTILE_ARROW, ProjectileArrowRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Obsidian.PORTAL, PortalEntityRenderer::new);
		PortalEntity.onClientOpened(PortalHumSound::start);
		ItemImpl.onOpenUrl(url -> {
			Minecraft mc = Minecraft.getInstance();
			mc.gui.setScreen(new ConfirmLinkScreen(confirmed -> {
				if (confirmed) Blaze3D.openUri(url);
				mc.gui.setScreen(null);
			}, url, true));
		});

		BlockEntityRenderers.register(blockEntityRenderers(), OBE.ROTATION_BLOCK, RotationBlockRenderer::new);
		registerDisplayRenderers();
		registerProcessingScreens();

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, _) -> dispatcher.register(
				ClientCommands.literal("obsidian")
						.then(ClientCommands.literal("inspect")
								.executes(_ -> openInspector(false))
								.then(ClientCommands.literal("held").executes(_ -> openInspector(true))))
						.then(ClientCommands.literal("editor")
								.executes(_ -> openContentPackEditor()))
						.then(ClientCommands.literal("validate")
								.executes(_ -> {
									Minecraft client = Minecraft.getInstance();
									client.execute(() -> client.gui.setScreen(
											new PackValidationScreen(null)));
									return 1;
								}))
						// Obsidian's server-side commands share this name — "palette", "screen" — and the client
						// dispatcher is tried first, reporting a syntax error rather than passing them on. Anything
						// the client does not recognise is sent to the server instead, where those live. A literal
						// above always wins over this, so the client's own subcommands are unaffected.
						.then(ClientCommands.argument("server_command", StringArgumentType.greedyString())
								.executes(context -> {
									ClientPacketListener connection = context.getSource().getClient().getConnection();
									if (connection == null) return 0;
									connection.sendCommand("obsidian "
											+ StringArgumentType.getString(context, "server_command"));
									return 1;
								}))
		));

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, _) -> dispatcher.register(
				ClientCommands.literal("opengui").then(
						ClientCommands.argument("gui", IdentifierArgument.id())
								.suggests(new GuiSuggestionProvider())
								.executes(context -> {
									Identifier gui = context.getArgument("gui", Identifier.class);
									if (ContentRegistries.GUIS.containsKey(gui)) {
										FabricClientCommandSource commandSource = context.getSource();
										GUI definition = Objects.requireNonNull(ContentRegistries.GUIS.getValue(gui));
										Inventory inventory = commandSource.getPlayer().getInventory();
										int slots = definition.slots == null ? 0 : definition.slots.length;
										// A local preview: the server knows nothing of this menu, so its slots
										// hold nothing and its buttons do nothing. Opening one for real is the
										// "open_screen" event action.
										JsonGuiMenu menu = new JsonGuiMenu(OMenus.JSON_GUI, 0, inventory,
												new SimpleContainer(Math.max(slots, 1)), definition);
										Minecraft client = Minecraft.getInstance();
										// Screens belong to the render thread. The player's own menu is left
										// alone: this one is not the server's, and menu ids are the server's to
										// hand out — taking id 0 would send every click to the player's own
										// inventory. JsonGui sees that and refuses clicks.
										client.execute(() -> client.gui.setScreen(
												new JsonGui(menu, inventory, definition.title == null
														? Component.empty()
														: Component.literal(definition.title))));
										return 1;
									} else return 0;
								})
				)
		));

		ObsidianAddonLoader.OBSIDIAN_ADDONS.forEach(iAddonPack -> {
			String id;
			if (iAddonPack.getConfigPackInfo() instanceof LegacyObsidianAddonInfo legacyObsidianAddonInfo) {
				id = legacyObsidianAddonInfo.namespace;
			} else {
				ObsidianAddonInfo addonInfo = (ObsidianAddonInfo) iAddonPack.getConfigPackInfo();
				id = addonInfo.addon.id;
			}

			if (!iAddonPack.getConfigPackInfo().hasAssets) {
				initializeOneTimeClientContent(id);
				boolean[] firstGeneration = {true};
				SidedPackwrightCallback.BETWEEN_MODS_AND_USER.register((type, packs) -> {
					if (type != PackType.CLIENT_RESOURCES) {
						return;
					}
					RuntimeResourcePack resourcePack = iAddonPack.getResourcePack();
					generateAssets(id, resourcePack, firstGeneration[0]);
					if (firstGeneration[0]) {
						firstGeneration[0] = false;
					}
					packs.add(resourcePack);
				});
			}
		});
	}

	/**
	 * Without a screen for each menu type the server opens a menu the client cannot show: the station's or
	 * container's inventory would be live but invisible.
	 */
	@SuppressWarnings("unchecked")
	private static WritableRegistry<MenuScreens.ScreenConstructor<?, ?>> menuScreens() {
		return (WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN;
	}

	private static void registerProcessingScreens() {
		ObjectiveTrackerHud.register();
		ClientPlayerState.register();
		MenuScreens.register(menuScreens(), OMenus.PROCESSING_STATION, ProcessingStationScreen::new);
		MenuScreens.register(menuScreens(), OMenus.PROCESSING_BENCH, ProcessingBenchScreen::new);
		MenuScreens.register(menuScreens(), OMenus.STYLED_CONTAINER, StyledContainerScreen::new);
		MenuScreens.register(menuScreens(), OMenus.JSON_GUI, JsonGui::new);
	}

	/** Only display blocks draw anything of their own; a station's slots live in its screen. */
	@SuppressWarnings("unchecked")
	private static void registerDisplayRenderers() {
		for (Block definition : ContentRegistries.BLOCKS) {
			if (!SlottedBlockLogic.enabled(definition) || SlottedBlockLogic.isProcessing(definition)
					|| definition.behaviour.showcase == null || definition.behaviour.showcase.isEmpty()) {
				continue;
			}
			Identifier id = Utils.appendToPath(definition.information.id, "_be");
			var type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(id);
			if (type != null) {
				BlockEntityRenderers.register(blockEntityRenderers(), (BlockEntityType<DisplayBlockEntity>) type, DisplayRenderer::new);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static WritableRegistry<BlockEntityRendererProvider<?, ?>> blockEntityRenderers() {
		return (WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER;
	}

	private static int openInspector(boolean held) {
		Minecraft client = Minecraft.getInstance();
		var screen = new PackInspectionScreen(null, held);
		client.execute(() -> client.gui.setScreen(screen));
		return 1;
	}

	private static int openContentPackEditor() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.gui.setScreen(new ContentPackEditorScreen(null)));
		return 1;
	}

	/**
	 * Runs one piece of asset generation, keeping its failure to itself.
	 *
	 * <p>Generation is a plain loop over every declared item, so an exception from any one of them used
	 * to abort the rest — every model, block state and translation after it in the pack. One malformed
	 * declaration should cost its own model, not the pack's.
	 */
	private static void generateSafely(Identifier what, Runnable generator) {
		try {
			generator.run();
		} catch (Exception e) {
			Obsidian.LOGGER.error("[Obsidian] Failed to generate assets for {}", what, e);
		}
	}

	private static void generateAssets(String id, RuntimeResourcePack resourcePack, boolean registerBlockColors) {
		for (Block block : ContentRegistries.BLOCKS)
			if (block.information != null && block.information.id != null && block.information.id.getNamespace().equals(id))
				generateSafely(block.information.id, new BlockInitThread(resourcePack, block, registerBlockColors));
		for (Item item : ContentRegistries.ITEMS)
			if (item.information != null && item.information.id != null && item.information.id.getNamespace().equals(id))
				generateSafely(item.information.id, new ItemInitThread(resourcePack, item));
		for (NexoItem item : ContentRegistries.NEXO_ITEMS)
			if (item.id != null && item.id.getNamespace().equals(id))
				generateSafely(item.id, new OraxenItemInitThread(resourcePack, item));
		for (ToolItem item : ContentRegistries.TOOLS)
			if (item.information != null && item.information.id != null && item.information.id.getNamespace().equals(id))
				generateSafely(item.information.id, new ItemInitThread(resourcePack, item));
		for (SoundPlayingItem item : ContentRegistries.SOUND_PLAYING_ITEMS)
			if (item.information != null && item.information.id != null && item.information.id.getNamespace().equals(id))
				generateSafely(item.information.id, new ItemInitThread(resourcePack, item));
		for (WeaponItem item : ContentRegistries.WEAPONS)
			if (item.information != null && item.information.id != null && item.information.id.getNamespace().equals(id))
				generateSafely(item.information.id, new ItemInitThread(resourcePack, item));
		for (RangedWeaponItem item : ContentRegistries.RANGED_WEAPONS)
			if (item.information != null && item.information.id != null && item.information.id.getNamespace().equals(id))
				generateSafely(item.information.id, new ItemInitThread(resourcePack, item));
		for (ShieldItem item : ContentRegistries.SHIELDS)
			if (item.information != null && item.information.id != null && item.information.id.getNamespace().equals(id))
				generateSafely(item.information.id, new ItemInitThread(resourcePack, item));
		for (FoodItem foodItem : ContentRegistries.FOODS)
			if (foodItem.information != null && foodItem.information.id != null && foodItem.information.id.getNamespace().equals(id))
				generateSafely(foodItem.information.id, new ItemInitThread(resourcePack, foodItem));
		for (Cosmetic cosmetic : ContentRegistries.COSMETICS)
			if (cosmetic.information != null && cosmetic.information.id != null && cosmetic.information.id.getNamespace().equals(id))
				generateSafely(cosmetic.information.id, new ItemInitThread(resourcePack, cosmetic));
		for (var projectile : ContentRegistries.PROJECTILES)
			if (projectile.information != null && projectile.information.id != null && projectile.information.id.getNamespace().equals(id))
				generateSafely(projectile.information.id, new ItemInitThread(resourcePack, projectile));
		for (ArmorItem armor : ContentRegistries.ARMORS)
			if (armor.information != null && armor.information.id != null && armor.information.id.getNamespace().equals(id))
				generateSafely(armor.information.id, new ArmorInitThread(resourcePack, armor));
		for (Elytra elytra : ContentRegistries.ELYTRAS)
			if (elytra.information != null && elytra.information.id != null && elytra.information.id.getNamespace().equals(id))
				generateSafely(elytra.information.id, new ElytraAssetsThread(resourcePack, elytra));
		generateCreativeTabTranslations(id);
		Map<String, Map<String, String>> modTranslations = translationMap.get(id);
		if (modTranslations != null) {
			modTranslations.forEach((languageId, translations) -> {
				Lang lang = Lang.lang();
				translations.forEach(lang::entry);
				resourcePack.addLang(Identifier.fromNamespaceAndPath(id, languageId), lang);
			});
		}
	}

	private static void initializeOneTimeClientContent(String id) {
		for (Entity entity : ContentRegistries.ENTITIES)
			if (entity.description.id != null && entity.description.id.getNamespace().equals(id))
				new EntityInitThread(entity).run();
		for (ItemGroup itemGroup : ContentRegistries.ITEM_GROUPS)
			if (itemGroup.id.getNamespace().equals(id))
				new ItemGroupInitThread(itemGroup).run();
		for (SubItemGroup itemGroup : Registries.SUB_ITEM_GROUPS)
			if (itemGroup.id.getNamespace().equals(id))
				new SubItemGroupInitThread(itemGroup).run();
	}

}
