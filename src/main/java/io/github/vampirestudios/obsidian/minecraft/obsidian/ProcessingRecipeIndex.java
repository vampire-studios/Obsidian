package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.Obsidian;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The recipes each station offers: every {@code obsidian:processing} recipe that names it and fits it, in the order
 * its picking grid shows them. Worked out from the server's loaded recipes the first time a station asks, and again
 * after they are reloaded — a reload replaces the recipe manager, which is what the index is kept against.
 */
public final class ProcessingRecipeIndex {

	private static @Nullable RecipeManager indexedFrom;
	private static final Map<Block, List<ProcessingSettings.Recipe>> BY_STATION = new HashMap<>();

	private ProcessingRecipeIndex() {
	}

	/**
	 * Forgets the last world's recipes when its server stops, so leaving a world does not keep its recipe manager and
	 * every recipe in it alive until the next one is opened.
	 */
	public static synchronized void clear() {
		indexedFrom = null;
		BY_STATION.clear();
	}

	/** @return this station's recipes, or none on a client, which has no recipes of its own to read */
	public static synchronized List<ProcessingSettings.Recipe> forStation(@Nullable Level level, Block block,
	                                                                     ProcessingSettings settings) {
		if (!(level instanceof ServerLevel server)) return List.of();
		RecipeManager manager = server.recipeAccess();
		if (manager != indexedFrom) {
			indexedFrom = manager;
			BY_STATION.clear();
		}
		return BY_STATION.computeIfAbsent(block, station -> build(manager, station, settings));
	}

	private record Entry(String name, @Nullable Integer order, ProcessingSettings.Recipe recipe) {
	}

	private static List<ProcessingSettings.Recipe> build(RecipeManager manager, Block block, ProcessingSettings settings) {
		var station = BuiltInRegistries.BLOCK.getKey(block);
		List<Entry> entries = new ArrayList<>();
		for (RecipeHolder<?> holder : manager.getRecipes()) {
			if (!(holder.value() instanceof ProcessingRecipe recipe) || !recipe.belongsTo(block)) continue;
			ProcessingSettings.Recipe definition = recipe.recipe();
			// A recipe that names itself keeps that name — a block's own recipes all do, so saved picks and
			// objectives still find them — and one that does not is known by its file.
			if (definition.id == null || definition.id.isBlank()) definition.id = holder.id().identifier().toString();
			String problem = settings.fitProblem(definition);
			if (problem != null) {
				Obsidian.LOGGER.warn("[Obsidian] Recipe {} names station {} but does not fit it: {}",
						holder.id().identifier(), station, problem);
				continue;
			}
			entries.add(new Entry(definition.id, recipe.order(), definition));
		}
		entries.sort(java.util.Comparator.comparing(Entry::order, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
				.thenComparing(Entry::name));

		List<ProcessingSettings.Recipe> recipes = new ArrayList<>();
		Set<String> names = new HashSet<>();
		for (Entry entry : entries) {
			// A pick and an objective find a recipe by its name, so two under one name would be a coin toss.
			if (!names.add(entry.name())) {
				Obsidian.LOGGER.warn("[Obsidian] Station {} already has a recipe called {}; the later one is left out",
						station, entry.name());
				continue;
			}
			recipes.add(entry.recipe());
		}
		return List.copyOf(recipes);
	}
}
