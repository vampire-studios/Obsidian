package io.github.vampirestudios.obsidian;

import com.google.gson.*;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.github.vampirestudios.obsidian.addon_modules.DataComponentMapDeserializer;
import io.github.vampirestudios.obsidian.api.obsidian.*;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import io.github.vampirestudios.obsidian.api.obsidian.block.DropInformation;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.api.obsidian.palette.PaletteColor;
import io.github.vampirestudios.obsidian.registry.components.actionPos.ActionPosition;
import io.github.vampirestudios.obsidian.utils.IntArray;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Brightness;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType;
import net.minecraft.world.level.levelgen.heightproviders.HeightProviderType;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.List;

public class BaseGson {
	public static final HolderLookup.Provider GLOBAL_REGISTRIES = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

	/**
	 * Lets a station's {@code recipes} hold either a recipe or the id of a list of them. A string becomes
	 * a placeholder carrying the id, which the station expands before anything reads its recipes; an
	 * object is bound as a recipe in the ordinary way.
	 */
	private static final TypeAdapterFactory RECIPE_REFERENCES = new TypeAdapterFactory() {
		@Override
		public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
			if (!ProcessingSettings.Recipe.class.equals(type.getRawType())) return null;
			TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
			TypeAdapter<JsonElement> elements = gson.getAdapter(JsonElement.class);
			return new TypeAdapter<>() {
				@Override
				public void write(JsonWriter out, T value) throws IOException {
					delegate.write(out, value);
				}

				@Override
				@SuppressWarnings("unchecked")
				public T read(JsonReader in) throws IOException {
					JsonElement element = elements.read(in);
					if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
						return delegate.fromJsonTree(singulars(element));
					}
					try {
						return (T) ProcessingSettings.Recipe.reference(element.getAsString());
					} catch (IllegalArgumentException e) {
						throw new JsonParseException(e.getMessage(), e);
					}
				}
			};
		}
	};

	/** Everything that names an item or an item tag, and so can be written as just that name. */
	private static final List<Class<?>> ITEM_REFERENCES = List.of(
			ProcessingSettings.Input.class,
			ProcessingSettings.Fuel.class,
			io.github.vampirestudios.obsidian.api.obsidian.block.AdditionalBlockInformation.Convertible.ConversionItem.class,
			io.github.vampirestudios.obsidian.api.obsidian.world.Pattern.Cost.Entry.class
	);

	/**
	 * Lets anything that names an item or a tag — an ingredient, a fuel, an offering, a conversion item, a
	 * pattern's cost — be written as vanilla writes one, {@code "minecraft:cobblestone"} or
	 * {@code "#minecraft:planks"}, as well as spelled out as an object. A {@code #} means a tag wherever
	 * it is written, so {@code {"id": "#minecraft:planks", "count": 4}} is a tag too.
	 */
	private static final TypeAdapterFactory ITEM_SHORTHAND = new TypeAdapterFactory() {
		@Override
		public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
			if (ITEM_REFERENCES.stream().noneMatch(reference -> reference.isAssignableFrom(type.getRawType()))) {
				return null;
			}
			TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
			TypeAdapter<JsonElement> elements = gson.getAdapter(JsonElement.class);
			return new TypeAdapter<>() {
				@Override
				public void write(JsonWriter out, T value) throws IOException {
					delegate.write(out, value);
				}

				@Override
				public T read(JsonReader in) throws IOException {
					JsonElement element = elements.read(in);
					JsonObject object;
					if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
						object = new JsonObject();
						object.addProperty("item", element.getAsString());
					} else if (element.isJsonObject()) {
						object = element.getAsJsonObject().deepCopy();
					} else {
						return delegate.fromJsonTree(element);
					}
					for (String key : new String[]{"item", "id", "tag"}) {
						JsonElement value = object.get(key);
						if (value == null || !value.isJsonPrimitive() || !value.getAsString().startsWith("#")) continue;
						object.remove(key);
						object.addProperty("tag", value.getAsString().substring(1));
					}
					return delegate.fromJsonTree(object);
				}
			};
		}
	};

	/**
	 * A recipe with one ingredient can say so with {@code "input"}, and one making one thing with
	 * {@code "result"} (or the older {@code "output"}); the plural can also be that one entry rather than a
	 * list holding it. Either way it becomes the list the recipe is read as.
	 */
	private static JsonElement singulars(JsonElement element) {
		if (!element.isJsonObject()) return element;
		JsonObject copy = element.getAsJsonObject().deepCopy();
		asList(copy, "inputs", "input");
		asList(copy, "results", "result", "output");
		return copy;
	}

	private static void asList(JsonObject recipe, String plural, String... singulars) {
		String written = recipe.has(plural) ? plural : null;
		for (String singular : singulars) {
			if (!recipe.has(singular)) continue;
			if (written != null) {
				throw new JsonParseException("A recipe takes \"" + written + "\" or \"" + singular + "\", not both");
			}
			written = singular;
		}
		if (written == null) return;
		JsonElement value = recipe.remove(written);
		if (value.isJsonArray()) {
			recipe.add(plural, value);
			return;
		}
		JsonArray list = new JsonArray();
		list.add(value);
		recipe.add(plural, list);
	}

	public static final Gson GSON = new GsonBuilder()
			.disableHtmlEscaping().setPrettyPrinting().setLenient()
			.enableComplexMapKeySerialization()
			.registerTypeAdapter(Identifier.class, new IdentifierTypeAdapter())
			.registerTypeAdapter(PackText.class, new PackTextDeserializer())
			.registerTypeAdapter(TriState.class, new TriStateAdapter())
			.registerTypeAdapter(IntArray.class, new IntArrayTypeAdapter())
			.registerTypeAdapter(PaletteColor.class, new PaletteColor.Adapter())
			.registerTypeAdapter(DataComponentMap.class, new DataComponentMapDeserializer())
			.registerTypeAdapter(ResolvableInt.class, new ResolvableIntSerializer())
			.registerTypeAdapter(ResolvableFloat.class, new ResolvableFloatSerializer())
			.registerTypeAdapter(Item.class, new RegistrySerializer<>(BuiltInRegistries.ITEM))
			.registerTypeAdapter(Block.class, new RegistrySerializer<>(BuiltInRegistries.BLOCK))
			.registerTypeAdapter(SoundEvent.class, new RegistrySerializer<>(BuiltInRegistries.SOUND_EVENT))
			.registerTypeAdapter(MobEffect.class, new RegistrySerializer<>(BuiltInRegistries.MOB_EFFECT))
			.registerTypeAdapter(EntityType.class, new RegistrySerializer<>(BuiltInRegistries.ENTITY_TYPE))
			.registerTypeAdapter(BlockEntityType.class, new RegistrySerializer<>(BuiltInRegistries.BLOCK_ENTITY_TYPE))
			.registerTypeAdapter(HeightProviderType.class, new RegistrySerializer<>(BuiltInRegistries.HEIGHT_PROVIDER_TYPE))
			.registerTypeAdapter(BlockPredicateType.class, new RegistrySerializer<>(BuiltInRegistries.BLOCK_PREDICATE_TYPE))
			.registerTypeAdapter(CreativeModeTab.class, new RegistrySerializer<>(BuiltInRegistries.CREATIVE_MODE_TAB))
//            .registerTypeAdapter(Component.class, new Component.Serializer())
			.registerTypeAdapter(ItemStack.class, new ItemStackSerializer())
			.registerTypeAdapter(CompoundTag.class, new CodecSerializer<>(CompoundTag.CODEC))
			.registerTypeAdapter(BlockPos.class, new CodecSerializer<>(BlockPos.CODEC))
			.registerTypeAdapter(Vec3.class, new CodecSerializer<>(Vec3.CODEC))
			.registerTypeAdapter(Vec2.class, new CodecSerializer<>(Codec.list(Codec.DOUBLE).xmap(x -> new Vec2(x.get(0).floatValue(), x.get(1).floatValue()), x -> List.of((double) x.x, (double) x.y))))
			.registerTypeAdapter(EntityDimensions.class, new CodecSerializer<>(Codec.list(Codec.DOUBLE).xmap(x -> EntityDimensions.fixed(x.get(0).floatValue(), x.get(1).floatValue()), x -> List.of((double) x.width(), (double) x.height()))))
			.registerTypeAdapter(BlockState.class, new CodecSerializer<>(BlockState.CODEC))
			.registerTypeAdapter(Transformation.class, new CodecSerializer<>(Transformation.CODEC))
			.registerTypeAdapter(Display.BillboardConstraints.class, new CodecSerializer<>(Display.BillboardConstraints.CODEC))
			.registerTypeAdapter(ParticleOptions.class, new CodecSerializer<>(ParticleTypes.CODEC))
			.registerTypeAdapter(Display.TextDisplay.Align.class, new CodecSerializer<>(Display.TextDisplay.Align.CODEC))
			.registerTypeAdapter(Brightness.class, new CodecSerializer<>(Brightness.CODEC))
			.registerTypeAdapter(ActionPosition.class, new CodecSerializer<>(ActionPosition.CODEC))
			.registerTypeAdapter(DropInformation.Count.class,
					new StrictCodecSerializer<>(DropInformation.Count.CODEC, "drop count"))
			.registerTypeAdapter(DropInformation.Fortune.class,
					new StrictCodecSerializer<>(DropInformation.Fortune.CODEC, "drop fortune"))
			.registerTypeAdapter(io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingNumbers.IntValue.class,
					new StrictCodecSerializer<>(io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingNumbers.IntValue.CODEC, "number"))
			.registerTypeAdapter(io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingNumbers.FloatValue.class,
					new StrictCodecSerializer<>(io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingNumbers.FloatValue.CODEC, "number"))
			.registerTypeAdapterFactory(RECIPE_REFERENCES)
			.registerTypeAdapterFactory(ITEM_SHORTHAND)
			.registerTypeAdapter(io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingResult.class,
					new io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingResult.Adapter())
			.registerTypeAdapter(ItemStackSpec.class, new ItemStackSpec.Adapter())
			.registerTypeAdapter(io.github.vampirestudios.obsidian.api.obsidian.menu.MenuStorage.class,
					new io.github.vampirestudios.obsidian.api.obsidian.menu.MenuStorage.Adapter())
			.create();

	private record ItemStackSerializer() implements JsonSerializer<ItemStack>, JsonDeserializer<ItemStack> {
		@Override
		public ItemStack deserialize(JsonElement jsonElement, Type type, JsonDeserializationContext jsonDeserializationContext) throws JsonParseException {
			if (jsonElement.isJsonObject()) {
				return ItemStack.CODEC.decode(RegistryOps.create(JsonOps.INSTANCE, GLOBAL_REGISTRIES), jsonElement).result().orElse(Pair.of(ItemStack.EMPTY, null)).getFirst();
			} else {
				return BuiltInRegistries.ITEM.getValue(Identifier.tryParse(jsonElement.getAsString())).getDefaultInstance();
			}
		}

		@Override
		public JsonElement serialize(ItemStack stack, Type type, JsonSerializationContext jsonSerializationContext) {
			if (stack.getCount() == 1) {
				return new JsonPrimitive(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
			}

			return ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, GLOBAL_REGISTRIES), stack).result().orElse(null);
		}
	}

	private record RegistrySerializer<T>(Registry<T> registry) implements JsonSerializer<T>, JsonDeserializer<T> {
		@Override
		public T deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
			if (json.isJsonPrimitive()) {
				return this.registry.getValue(Identifier.tryParse(json.getAsString()));
			}
			return null;
		}

		@Override
		public JsonElement serialize(T src, Type typeOfSrc, JsonSerializationContext context) {
			return new JsonPrimitive("" + this.registry.getId(src));
		}
	}

	/**
	 * The same bridge, for a value a pack writes by hand: a malformed one is reported with the codec's own
	 * error rather than quietly becoming null, which would leave the pack looking like it worked.
	 */
	private record StrictCodecSerializer<T>(Codec<T> codec, String what)
			implements JsonSerializer<T>, JsonDeserializer<T> {
		@Override
		public T deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
			return this.codec.parse(JsonOps.INSTANCE, json)
					.getOrThrow(error -> new JsonParseException("Bad " + this.what + ": " + error));
		}

		@Override
		public JsonElement serialize(T src, Type typeOfSrc, JsonSerializationContext context) {
			return src == null ? JsonNull.INSTANCE : this.codec.encodeStart(JsonOps.INSTANCE, src)
					.getOrThrow(error -> new JsonParseException("Bad " + this.what + ": " + error));
		}
	}

	private record CodecSerializer<T>(Codec<T> codec) implements JsonSerializer<T>, JsonDeserializer<T> {
		@Override
		public T deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
			try {
				return this.codec.decode(JsonOps.INSTANCE, json).getOrThrow().getFirst();
			} catch (Throwable e) {
				return null;
			}
		}

		@Override
		public JsonElement serialize(T src, Type typeOfSrc, JsonSerializationContext context) {
			try {
				return src != null ? this.codec.encodeStart(JsonOps.INSTANCE, src).getOrThrow() : JsonNull.INSTANCE;
			} catch (Throwable e) {
				return JsonNull.INSTANCE;
			}
		}
	}
}