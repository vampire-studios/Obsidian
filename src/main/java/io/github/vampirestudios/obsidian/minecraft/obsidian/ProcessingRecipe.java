package io.github.vampirestudios.obsidian.minecraft.obsidian;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A station recipe, in the data-pack recipe format: {@code data/<namespace>/recipe/<name>.json} with
 * {@code "type": "obsidian:processing"} and the {@code station} it belongs to. The same recipe is the station's to
 * run and the recipe book's to show.
 *
 * <p>Everything but {@code station} and {@code order} is read with the reader a station's own recipes use, so every
 * shorthand works here too. The ingredients, the station and the result the book shows are read again with vanilla's
 * codecs, against the registries the recipe loads with — which is what a tag's contents and a result's components
 * need to mean anything.
 *
 * @param source      the recipe as it was written, less its {@code type}, which is what it is written back out as
 * @param stations    the station blocks the recipe belongs to: ids, or a block tag
 * @param order       where it sits in a picking grid; null sorts after every recipe that has one
 * @param recipe      the recipe as a station runs it
 * @param ingredients each input's ingredient, in input order, for the recipe book
 * @param displayResult the first result, as the recipe book shows it
 */
public record ProcessingRecipe(JsonObject source, HolderSet<Block> stations, @Nullable Integer order,
                               ProcessingSettings.Recipe recipe, List<Ingredient> ingredients,
                               ItemStackTemplate displayResult) implements Recipe<RecipeInput> {

	/**
	 * Written out by hand rather than with a record builder, so the recipe can be read whole by Obsidian's own reader
	 * and still hand the registries it loads with on to the vanilla codecs.
	 */
	public static final MapCodec<ProcessingRecipe> CODEC = new MapCodec<>() {
		@Override
		public <T> Stream<T> keys(DynamicOps<T> ops) {
			return Stream.of("station", "id", "input", "inputs", "result", "results", "ticks", "experience", "order")
					.map(ops::createString);
		}

		@Override
		public <T> DataResult<ProcessingRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
			return ProcessingRecipe.decode(ops, ops.createMap(input.entries()));
		}

		@Override
		public <T> RecordBuilder<T> encode(ProcessingRecipe recipe, DynamicOps<T> ops, RecordBuilder<T> prefix) {
			for (var field : recipe.source.entrySet()) {
				prefix.add(field.getKey(), JsonOps.INSTANCE.convertTo(ops, field.getValue()));
			}
			return prefix;
		}
	};

	/** Sent as the JSON it was written as, and read again on the other side against that side's registries. */
	public static final StreamCodec<RegistryFriendlyByteBuf, ProcessingRecipe> STREAM_CODEC = StreamCodec.of(
			(buffer, recipe) -> buffer.writeUtf(recipe.source.toString()),
			buffer -> decode(RegistryOps.create(JsonOps.INSTANCE, buffer.registries()), JsonParser.parseString(buffer.readUtf()))
					.getOrThrow(IllegalStateException::new));

	private static <T> DataResult<ProcessingRecipe> decode(DynamicOps<T> ops, T value) {
		try {
			JsonElement converted = ops.convertTo(JsonOps.INSTANCE, value);
			if (!converted.isJsonObject()) return DataResult.error(() -> "A processing recipe must be an object");
			JsonObject source = converted.getAsJsonObject().deepCopy();
			source.remove("type");

			JsonElement station = source.get("station");
			if (station == null) {
				return DataResult.error(() -> "A processing recipe needs the \"station\" it belongs to: a block id, a list of them, or a #block tag");
			}
			HolderSet<Block> stations = RegistryCodecs.holderSet(Registries.BLOCK)
					.parse(ops, JsonOps.INSTANCE.convertTo(ops, station))
					.getOrThrow(message -> new IllegalArgumentException("Its station: " + message));
			Integer order = source.has("order") && !source.get("order").isJsonNull() ? source.get("order").getAsInt() : null;

			ProcessingSettings.Recipe recipe = BaseGson.GSON.fromJson(source, ProcessingSettings.Recipe.class);
			if (recipe == null) return DataResult.error(() -> "A processing recipe must be an object");
			recipe.validateShape();

			List<Ingredient> ingredients = new ArrayList<>();
			for (ProcessingSettings.Input input : recipe.inputs) {
				JsonPrimitive written = new JsonPrimitive(input.item != null ? input.item.toString() : "#" + input.tag);
				ingredients.add(Ingredient.CODEC.parse(ops, JsonOps.INSTANCE.convertTo(ops, written))
						.getOrThrow(message -> new IllegalArgumentException("Its input " + written.getAsString() + ": " + message)));
			}
			ItemStackTemplate displayResult = ItemStackTemplate.CODEC
					.parse(ops, JsonOps.INSTANCE.convertTo(ops, recipe.results.getFirst().json()))
					.getOrThrow(message -> new IllegalArgumentException("Its result: " + message));
			return DataResult.success(new ProcessingRecipe(source, stations, order, recipe, List.copyOf(ingredients), displayResult));
		} catch (RuntimeException e) {
			return DataResult.error(() -> String.valueOf(e.getMessage()));
		}
	}

	/** Whether this recipe names this block as its station. A tag not yet bound names nothing. */
	public boolean belongsTo(Block block) {
		try {
			return stations.contains(block.builtInRegistryHolder());
		} catch (IllegalStateException unbound) {
			return false;
		}
	}

	@Override
	public boolean matches(RecipeInput input, Level level) {
		if (input.size() < recipe.inputs.size()) return false;
		for (int slot = 0; slot < input.size(); slot++) {
			ItemStack stack = input.getItem(slot);
			if (slot >= recipe.inputs.size()) {
				if (!stack.isEmpty()) return false;
			} else if (!recipe.inputs.get(slot).matches(stack) || stack.getCount() < recipe.inputs.get(slot).count) {
				return false;
			}
		}
		return true;
	}

	@Override
	public ItemStack assemble(RecipeInput input) {
		return displayResult.create();
	}

	@Override
	public boolean showNotification() {
		return false;
	}

	@Override
	public String group() {
		return "";
	}

	@Override
	public RecipeSerializer<ProcessingRecipe> getSerializer() {
		return ProcessingRecipes.SERIALIZER;
	}

	@Override
	public RecipeType<ProcessingRecipe> getType() {
		return ProcessingRecipes.TYPE;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return ProcessingRecipes.CATEGORY;
	}

	@Override
	public PlacementInfo placementInfo() {
		// The book's craftable filter must account for every item, including repeated/overlapping tags.
		List<Ingredient> each = new ArrayList<>();
		for (int input = 0; input < ingredients.size(); input++) {
			for (int count = 0; count < recipe.inputs.get(input).count; count++) each.add(ingredients.get(input));
		}
		return PlacementInfo.create(each);
	}

	/**
	 * One entry per station the recipe belongs to, since the book shows a station's recipes by its item.
	 */
	@Override
	public List<RecipeDisplay> display() {
		List<SlotDisplay> inputs = new ArrayList<>();
		for (int input = 0; input < ingredients.size(); input++) {
			int count = recipe.inputs.get(input).count;
			inputs.add(new SlotDisplay.Composite(ingredients.get(input).items().map(item -> (SlotDisplay)
					new SlotDisplay.ItemStackSlotDisplay(new ItemStackTemplate(item.value(), count))).toList()));
		}
		try {
			return stations.stream().<RecipeDisplay>map(station -> new ShapelessCraftingRecipeDisplay(inputs,
					new SlotDisplay.ItemStackSlotDisplay(displayResult),
					new SlotDisplay.ItemSlotDisplay(station.value().asItem())
			)).toList();
		} catch (IllegalStateException unbound) {
			return List.of();
		}
	}
}
