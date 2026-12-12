package io.github.vampirestudios.obsidian.minecraft.obsidian;

import com.google.gson.JsonObject;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.fabricmc.fabric.api.recipe.v1.book.RecipeBookRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.vampirestudios.packwright.api.RuntimeResourcePack;
import net.vampirestudios.packwright.api.SidedPackwrightCallback;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;

/**
 * The {@code obsidian:processing} recipe type. Registers it, and writes every station's own recipes — written out,
 * and named from {@code processing/recipe} — into a data pack as recipes of that type, so they load, reload and reach
 * the recipe book exactly the way a data pack's own recipes do.
 */
public final class ProcessingRecipes {
	public static final RecipeBookType BOOK = RecipeBookType.valueOf("OBSIDIAN_PROCESSING");
	public static final RecipeType<ProcessingRecipe> TYPE = new RecipeType<>() {
		@Override
		public String toString() {
			return "obsidian:processing";
		}
	};
	public static final RecipeBookCategory CATEGORY = new RecipeBookCategory();
	public static final RecipeSerializer<ProcessingRecipe> SERIALIZER =
			new RecipeSerializer<>(ProcessingRecipe.CODEC, ProcessingRecipe.STREAM_CODEC);

	private ProcessingRecipes() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.RECIPE_TYPE, Obsidian.id("processing"), TYPE);
		Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Obsidian.id("processing"), SERIALIZER);
		Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, Obsidian.id("processing"), CATEGORY);
		RecipeBookRegistry.registerRecipeBookType(BOOK, Obsidian.id("processing"));
		SidedPackwrightCallback.BETWEEN_MODS_AND_USER.register((type, resources) -> {
			if (type != PackType.SERVER_DATA) return;
			RuntimeResourcePack pack = RuntimeResourcePack.create(Obsidian.id("processing_recipes"));
			for (var block : ContentRegistries.BLOCKS) {
				if (block.behaviour == null || block.behaviour.processing == null || block.information == null || block.information.id == null)
					continue;
				Identifier station = block.information.id;
				if (!BuiltInRegistries.BLOCK.containsKey(station)) continue;
				try {
					List<ProcessingSettings.Recipe> recipes = block.behaviour.processing.recipeList();
					for (int order = 0; order < recipes.size(); order++) {
						ProcessingSettings.Recipe recipe = recipes.get(order);
						String key = HexFormat.of().formatHex(recipe.id.getBytes(StandardCharsets.UTF_8));
						pack.addData(Identifier.fromNamespaceAndPath(station.getNamespace(),
										"recipe/obsidian_processing/" + station.getPath() + "/" + key + ".json"),
								recipeJson(recipe, station, order).toString().getBytes(StandardCharsets.UTF_8));
					}
				} catch (RuntimeException e) {
					Obsidian.LOGGER.error("[Obsidian] Could not write the recipes of station {}: {}", station, e.getMessage());
				}
			}
			resources.add(pack);
		});
	}

	/**
	 * A station's own recipe as a data-pack recipe: written the way the station has it, with the station it belongs to
	 * and the place the station declared it in, which is the order its grid shows its recipes.
	 */
	private static JsonObject recipeJson(ProcessingSettings.Recipe recipe, Identifier station, int order) {
		JsonObject json = BaseGson.GSON.toJsonTree(recipe).getAsJsonObject();
		json.addProperty("type", "obsidian:processing");
		json.addProperty("station", station.toString());
		json.addProperty("order", order);
		return json;
	}

	/** Unlocks every recipe this station offers in the player's recipe book. */
	public static void reveal(ServerPlayer player, Identifier station) {
		Block block = BuiltInRegistries.BLOCK.getValue(station);
		player.awardRecipes(player.level().recipeAccess().getRecipes().stream()
				.filter(holder -> holder.value() instanceof ProcessingRecipe recipe && recipe.belongsTo(block)).toList());
	}
}
