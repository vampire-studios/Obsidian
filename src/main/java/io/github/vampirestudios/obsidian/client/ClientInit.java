package io.github.vampirestudios.obsidian.client;

import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.SubItemGroup;
import io.github.vampirestudios.obsidian.api.nexo.NexoItem;
import io.github.vampirestudios.obsidian.api.obsidian.ItemGroup;
import io.github.vampirestudios.obsidian.api.obsidian.block.Block;
import io.github.vampirestudios.obsidian.api.obsidian.entity.Entity;
import io.github.vampirestudios.obsidian.api.obsidian.item.*;
import io.github.vampirestudios.obsidian.api.obsidian.ui.GUI;
import io.github.vampirestudios.obsidian.client.palette.PaletteTintSource;
import io.github.vampirestudios.obsidian.client.renderer.RotationBlockRenderer;
import io.github.vampirestudios.obsidian.client.renderer.DisplayRenderer;
import io.github.vampirestudios.obsidian.client.renderer.SeatEntityRenderer;
import io.github.vampirestudios.obsidian.client.screen.ContentPackEditorScreen;
import io.github.vampirestudios.obsidian.client.screen.PackValidationScreen;
import io.github.vampirestudios.obsidian.client.screen.ProcessingGuiClient;
import io.github.vampirestudios.obsidian.client.screen.ProcessingScreen;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingMenu;
import io.github.vampirestudios.obsidian.registry.OMenus;
import io.github.vampirestudios.obsidian.minecraft.obsidian.DisplayBlockEntity;
import io.github.vampirestudios.obsidian.minecraft.obsidian.PortalEntity;
import io.github.vampirestudios.obsidian.minecraft.obsidian.SlottedBlockLogic;
import io.github.vampirestudios.obsidian.utils.Utils;
import io.github.vampirestudios.obsidian.registry.OBE;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import io.github.vampirestudios.obsidian.configPack.LegacyObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonInfo;
import io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader;
import io.github.vampirestudios.obsidian.minecraft.DynamicContainer;
import io.github.vampirestudios.obsidian.minecraft.JsonGui;
import io.github.vampirestudios.obsidian.api.obsidian.NameInformation;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.registry.Registries;
import io.github.vampirestudios.obsidian.threadhandlers.assets_temp.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.SimpleContainer;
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

	private static void addTabTranslations(Identifier tabId, NameInformation name) {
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

		EntityRenderers.register(Obsidian.SEAT, SeatEntityRenderer::new);
		EntityRenderers.register(Obsidian.THROWN_KNIFE, ThrownItemRenderer::new);
		EntityRenderers.register(Obsidian.PROJECTILE, ThrownItemRenderer::new);
		EntityRenderers.register(Obsidian.PROJECTILE_ARROW, io.github.vampirestudios.obsidian.client.renderer.ProjectileArrowRenderer::new);
		EntityRenderers.register(Obsidian.PORTAL, io.github.vampirestudios.obsidian.client.renderer.PortalEntityRenderer::new);
		PortalEntity.onClientOpened(io.github.vampirestudios.obsidian.client.sound.PortalHumSound::start);

		BlockEntityRendererRegistry.register(OBE.ROTATION_BLOCK, RotationBlockRenderer::new);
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
		));

		ObsidianAddonLoader.OBSIDIAN_ADDONS.forEach(iAddonPack -> {
			String id;
			if (iAddonPack.getConfigPackInfo() instanceof LegacyObsidianAddonInfo legacyObsidianAddonInfo) {
				id = legacyObsidianAddonInfo.namespace;
			} else {
				ObsidianAddonInfo addonInfo = (ObsidianAddonInfo) iAddonPack.getConfigPackInfo();
				id = addonInfo.addon.id;
			}

			ClientCommandRegistrationCallback.EVENT.register((dispatcher, _) -> dispatcher.register(
					ClientCommands.literal("opengui").then(
							ClientCommands.argument("gui", IdentifierArgument.id())
									.suggests(new GuiSuggestionProvider())
									.executes(context -> {
										Identifier gui = context.getArgument("gui", Identifier.class);
										if (ContentRegistries.GUIS.containsKey(gui)) {
											FabricClientCommandSource commandSource = context.getSource();
											GUI gui1 = ContentRegistries.GUIS.getValue(gui);
											DynamicContainer dynamicContainer = new DynamicContainer(0, commandSource.getPlayer().getInventory());
											dynamicContainer.setGui(gui1);
											dynamicContainer.setContainerInventory(new SimpleContainer(Objects.requireNonNull(gui1).containerSize));
											dynamicContainer.setupSlots();
											Minecraft.getInstance().gui.setScreen(new JsonGui(dynamicContainer, commandSource.getPlayer().getInventory(),
													Objects.requireNonNull(gui1)
											));
											return 1;
										} else return 0;
									})
					)
			));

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
	 * Without a screen for each processing menu type the server opens a menu the client cannot show:
	 * the station's inventory would be live but invisible.
	 */
	private static void registerProcessingScreens() {
		ProcessingGuiClient.register();
		// The menu is built by vanilla, so this is where the settings the server sent are handed over.
		ProcessingMenu.onIncomingGui(ProcessingGuiClient::take);
		MenuScreens.register(OMenus.PROCESSING_SINGLE, ProcessingScreen::new);
		MenuScreens.register(OMenus.PROCESSING_DUAL, ProcessingScreen::new);
		MenuScreens.register(OMenus.PROCESSING_FUEL, ProcessingScreen::new);
		MenuScreens.register(OMenus.PROCESSING_FUEL_DUAL, ProcessingScreen::new);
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
				BlockEntityRendererRegistry.register(
						(BlockEntityType<DisplayBlockEntity>) type, DisplayRenderer::new);
			}
		}
	}

	private static int openInspector(boolean held) {
		Minecraft client = Minecraft.getInstance();
		var screen = new io.github.vampirestudios.obsidian.client.screen.PackInspectionScreen(null, held);
		client.execute(() -> client.gui.setScreen(screen));
		return 1;
	}

	private static int openContentPackEditor() {
		Minecraft mc = Minecraft.getInstance();
		// Deferred: the chat screen closes right after the command runs and would otherwise clobber this.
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
			if (block.information.id.getNamespace().equals(id))
				new BlockInitThread(resourcePack, block, registerBlockColors).run();
		for (Item item : ContentRegistries.ITEMS)
			if (item.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, item).run();
		for (NexoItem item : ContentRegistries.NEXO_ITEMS)
			if (item.id.getNamespace().equals(id))
				generateSafely(item.id, new OraxenItemInitThread(resourcePack, item));
		for (ToolItem item : ContentRegistries.TOOLS)
			if (item.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, item).run();
		for (SoundPlayingItem item : ContentRegistries.SOUND_PLAYING_ITEMS)
			if (item.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, item).run();
		for (WeaponItem item : ContentRegistries.WEAPONS)
			if (item.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, item).run();
		for (RangedWeaponItem item : ContentRegistries.RANGED_WEAPONS)
			if (item.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, item).run();
		for (ShieldItem item : ContentRegistries.SHIELDS)
			if (item.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, item).run();
		for (FoodItem foodItem : ContentRegistries.FOODS)
			if (foodItem.information.id.getNamespace().equals(id))
				new ItemInitThread(resourcePack, foodItem).run();
		for (ArmorItem armor : ContentRegistries.ARMORS)
			if (armor.information.id.getNamespace().equals(id))
				generateSafely(armor.information.id, new ArmorInitThread(resourcePack, armor));
		for (Elytra elytra : ContentRegistries.ELYTRAS)
			if (elytra.information.id.getNamespace().equals(id))
				generateSafely(elytra.information.id, new ElytraAssetsThread(resourcePack, elytra));
		generateCreativeTabTranslations(id);
		translationMap.forEach((modId, modTranslations) -> modTranslations.forEach((languageId, translations) -> {
			Lang lang = Lang.lang();
			translations.forEach(lang::entry);
			resourcePack.addLang(Identifier.fromNamespaceAndPath(modId, languageId), lang);
		}));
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
		for (Elytra elytra : ContentRegistries.ELYTRAS)
			if (elytra.information.id.getNamespace().equals(id))
				new ElytraInitThread(elytra).run();
	}

}
