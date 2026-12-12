package io.github.vampirestudios.obsidian.api.obsidian.menu;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Type;
import java.util.Locale;

/**
 * Keeps what a menu's slots hold after it closes, so a pack can build a bank, a backpack or a shared stash out of a
 * {@code menu_config} or a {@code gui} screen.
 *
 * <p>Written as just the scope — {@code "storage": "player"} — or as an object naming the store too:
 * {@code {"scope": "shared", "key": "examplepack:guild_bank"}}. Two menus naming the same key and scope open the same
 * store, whatever they look like, so a stash can be reached from more than one screen.
 *
 * <p>The contents live in the world's save rather than in any block, which is what lets an item or a command open
 * them anywhere. A store tied to one block in the world is what a block's {@code container} behaviour is for.
 */
public class MenuStorage {

	/** Whose store this is. */
	public Scope scope = Scope.PLAYER;
	/**
	 * Which store this is. Left out, the menu's owner names it: a screen's own id, or the id of the item or block
	 * whose {@code menu_config} it is. An {@code open_crate} action's inline menu has no owner, so it must name one.
	 */
	public @Nullable Identifier key;

	public enum Scope {
		/** Every player has a store of their own under the key — a backpack, an ender chest. */
		PLAYER,
		/** One store under the key for the whole world, which everyone who opens it sees at once. */
		SHARED
	}

	/** The store's key: the one written, or the owner's when none was. Null when neither exists. */
	public @Nullable Identifier keyOr(@Nullable Identifier owner) {
		return key != null ? key : owner;
	}

	/** Reads either spelling: the scope alone as a string, or an object with {@code scope} and {@code key}. */
	public static final class Adapter implements JsonDeserializer<MenuStorage> {
		@Override
		public MenuStorage deserialize(JsonElement json, Type type, JsonDeserializationContext context) {
			MenuStorage storage = new MenuStorage();
			if (json == null || json.isJsonNull()) return null;
			if (json.isJsonPrimitive()) {
				storage.scope = scope(json.getAsString());
				return storage;
			}
			if (!json.isJsonObject()) {
				throw new JsonParseException("storage must be \"player\", \"shared\", or an object with a scope and key");
			}
			JsonObject object = json.getAsJsonObject();
			if (object.has("scope") && !object.get("scope").isJsonNull()) {
				storage.scope = scope(object.get("scope").getAsString());
			}
			if (object.has("key") && !object.get("key").isJsonNull()) {
				String written = object.get("key").getAsString();
				storage.key = Identifier.tryParse(written);
				if (storage.key == null) {
					throw new JsonParseException("storage.key \"" + written + "\" is not a valid id, such as examplepack:bank");
				}
			}
			return storage;
		}

		private static Scope scope(String written) {
			try {
				return Scope.valueOf(written.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException unknown) {
				throw new JsonParseException("storage scope \"" + written + "\" is not \"player\" or \"shared\"");
			}
		}
	}
}
