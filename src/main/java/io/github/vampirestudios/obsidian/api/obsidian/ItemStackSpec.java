package io.github.vampirestudios.obsidian.api.obsidian;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import io.github.vampirestudios.obsidian.Obsidian;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.lang.reflect.Type;

/**
 * An item stack as a pack writes one, in vanilla's own format: {@code "minecraft:bowl"}, or
 * {@code {"id": "minecraft:diamond_sword", "count": 1, "components": {...}}}.
 *
 * <p>It is kept as written and read with vanilla's {@link ItemStackTemplate} codec when a stack is wanted,
 * not when the pack loads. Components can name things data packs register — an enchantment, say — and those
 * do not exist until a world does, so reading the stack any earlier would lose them.
 */
public final class ItemStackSpec {

	private final JsonElement written;
	/**
	 * The last reading and the registries it was read against, kept together in one field so a thread can never
	 * see the new registries paired with the old template. Specs are shared by the pack loaders' threads and the
	 * server's, so the two must change as one.
	 */
	private transient volatile Decoded decoded;
	private transient boolean reported;

	/** @param template null when the stack could not be read against those registries */
	private record Decoded(HolderLookup.Provider registries, ItemStackTemplate template) {
	}

	private ItemStackSpec(JsonElement written) {
		this.written = written;
	}

	/** Takes {@code item} as another name for {@code id}, which is what packs wrote before. */
	public static ItemStackSpec of(JsonElement written) {
		if (written == null || !written.isJsonObject()) return new ItemStackSpec(written);
		JsonObject copy = written.getAsJsonObject().deepCopy();
		if (!copy.has("id") && copy.has("item")) copy.add("id", copy.remove("item"));
		return new ItemStackSpec(copy);
	}

	/** The stack as vanilla's item codec reads it. */
	public JsonElement json() {
		return written;
	}

	/** The item this names, or null when none is. */
	public Identifier itemId() {
		JsonElement id = written != null && written.isJsonObject() ? written.getAsJsonObject().get("id") : written;
		return id != null && id.isJsonPrimitive() && id.getAsJsonPrimitive().isString()
				? Identifier.tryParse(id.getAsString()) : null;
	}

	/**
	 * A fresh stack, read against the running world's registries. Read again when those change, so a stack
	 * naming a data pack's enchantment follows a {@code /reload}.
	 *
	 * @return an empty stack when there are no registries, or the stack cannot be read
	 */
	public ItemStack stack(HolderLookup.Provider registries) {
		if (registries == null || written == null) return ItemStack.EMPTY;
		Decoded current = decoded;
		if (current == null || current.registries() != registries) {
			current = new Decoded(registries, ItemStackTemplate.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), written)
					.resultOrPartial(error -> report("Could not read the item stack " + written + ": " + error))
					.orElse(null));
			decoded = current;
		}
		ItemStackTemplate template = current.template();
		if (template == null) return ItemStack.EMPTY;
		try {
			return template.create();
		} catch (RuntimeException e) {
			report("Could not make the item stack " + written + ": " + e.getMessage());
			return ItemStack.EMPTY;
		}
	}

	/**
	 * Only what can be checked before a world exists: that an item is named, and a sensible count.
	 *
	 * @param what how an error names this stack, such as {@code "Recipe x's result"}
	 */
	public void validate(String what) {
		if (itemId() == null) {
			throw new IllegalArgumentException(what + " needs an item id: \"minecraft:stone\", or an object with \"id\"");
		}
		if (written.isJsonObject() && written.getAsJsonObject().has("count")) {
			JsonElement count = written.getAsJsonObject().get("count");
			if (!count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()
					|| count.getAsInt() < 1 || count.getAsInt() > 99) {
				throw new IllegalArgumentException(what + " count must be 1–99");
			}
		}
	}

	/** A stack may be read every tick, so one that cannot be read is said once rather than every time. */
	private void report(String message) {
		if (reported) return;
		reported = true;
		Obsidian.LOGGER.warn("[Obsidian] " + message);
	}

	public static final class Adapter implements JsonDeserializer<ItemStackSpec>, JsonSerializer<ItemStackSpec> {
		@Override
		public ItemStackSpec deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
			return json == null || json.isJsonNull() ? null : of(json);
		}

		@Override
		public JsonElement serialize(ItemStackSpec spec, Type type, JsonSerializationContext context) {
			return spec == null || spec.written == null ? JsonNull.INSTANCE : spec.written.deepCopy();
		}
	}
}
