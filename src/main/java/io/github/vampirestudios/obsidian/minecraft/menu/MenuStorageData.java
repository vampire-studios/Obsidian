package io.github.vampirestudios.obsidian.minecraft.menu;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.vampirestudios.obsidian.Const;
import io.github.vampirestudios.obsidian.api.obsidian.menu.MenuStorage;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every saved menu store in the world — what {@link MenuStorage} keeps — written into the overworld's save so that it
 * belongs to the world as a whole rather than to any one dimension.
 *
 * <p>Stores are held live, as {@link StoredContainer}s, for as long as the server runs: a menu works on the store
 * itself, and the save reads it back out when the world is written. A store left empty is not written at all.
 */
public class MenuStorageData extends SavedData {

	private static final Logger LOGGER = LogManager.getLogger();

	public static final SavedDataType<MenuStorageData> TYPE = new SavedDataType<>(
			Const.id("menu_storage"), MenuStorageData::new, codec(), DataFixTypes.LEVEL);

	private final Map<String, StoredContainer> stores = new LinkedHashMap<>();

	public MenuStorageData() {
		this(List.of());
	}

	private MenuStorageData(List<Store> saved) {
		for (Store store : saved) {
			List<ItemStack> items = new ArrayList<>();
			for (Slot slot : store.slots()) {
				while (items.size() <= slot.slot()) items.add(ItemStack.EMPTY);
				items.set(slot.slot(), slot.item());
			}
			stores.put(store.key(), new StoredContainer(items, this::setDirty));
		}
	}

	/**
	 * The container a menu opens on: the saved store {@code storage} names, sized for at least {@code slots}, or a
	 * {@link ScratchContainer} when the menu keeps nothing — or asks to, but gives no key and has no owner to take one
	 * from.
	 *
	 * @param owner what names the store when the storage itself does not: the screen's id, or the item's or block's
	 * @param menu  how a warning names the menu, since a store with no key is a pack mistake worth pointing at
	 */
	public static Container containerFor(ServerPlayer player, @Nullable MenuStorage storage, @Nullable Identifier owner,
	                                     int slots, String menu) {
		if (storage == null) return new ScratchContainer(slots);
		Identifier key = storage.keyOr(owner);
		MinecraftServer server = player.level().getServer();
		if (key == null || server == null) {
			LOGGER.warn("Menu \"{}\" asks for storage but names no \"key\" and has no owner to take one from; "
					+ "it keeps nothing, and hands its contents back when it closes.", menu);
			return new ScratchContainer(slots);
		}
		String id = switch (storage.scope) {
			case PLAYER -> "player/" + player.getUUID() + "/" + key;
			case SHARED -> "shared/" + key;
		};
		return server.overworld().getDataStorage().computeIfAbsent(TYPE).open(id, slots);
	}

	/** The live store under {@code id}, made if it does not exist yet, and grown to hold {@code slots}. */
	private StoredContainer open(String id, int slots) {
		StoredContainer store = stores.computeIfAbsent(id, unused -> new StoredContainer(List.of(), this::setDirty));
		store.ensureSize(Math.max(slots, 1));
		return store;
	}

	/** What the save holds: every store with anything in it, and only the slots that hold something. */
	private List<Store> snapshot() {
		List<Store> saved = new ArrayList<>();
		for (Map.Entry<String, StoredContainer> entry : stores.entrySet()) {
			List<Slot> slots = new ArrayList<>();
			List<ItemStack> items = entry.getValue().items();
			for (int slot = 0; slot < items.size(); slot++) {
				if (!items.get(slot).isEmpty()) slots.add(new Slot(slot, items.get(slot).copy()));
			}
			if (!slots.isEmpty()) saved.add(new Store(entry.getKey(), slots));
		}
		return saved;
	}

	private static Codec<MenuStorageData> codec() {
		return RecordCodecBuilder.create(instance -> instance.group(
				Store.CODEC.listOf().optionalFieldOf("stores", List.of()).forGetter(MenuStorageData::snapshot)
		).apply(instance, MenuStorageData::new));
	}

	/** One store: its key, and the slots that hold something. */
	private record Store(String key, List<Slot> slots) {
		static final Codec<Store> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.fieldOf("key").forGetter(Store::key),
				Slot.LENIENT.listOf().fieldOf("items").forGetter(store -> store.slots().stream().map(Optional::of).toList())
		).apply(instance, (key, slots) -> new Store(key, slots.stream().flatMap(Optional::stream).toList())));
	}

	/** One occupied slot. */
	private record Slot(int slot, ItemStack item) {
		static final Codec<Slot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.intRange(0, 4096).fieldOf("slot").forGetter(Slot::slot),
				ItemStack.CODEC.fieldOf("item").forGetter(Slot::item)
		).apply(instance, Slot::new));

		/**
		 * A slot that cannot be read — its item belongs to a mod that is no longer installed, say — is skipped and
		 * reported, the way a chest drops an item it cannot read, rather than failing the whole save and losing
		 * every store in the world with it.
		 */
		static final Codec<Optional<Slot>> LENIENT = new Codec<>() {
			@Override
			public <T> DataResult<Pair<Optional<Slot>, T>> decode(DynamicOps<T> ops, T input) {
				DataResult<Pair<Slot, T>> read = CODEC.decode(ops, input);
				if (read.result().isPresent()) {
					Pair<Slot, T> slot = read.result().get();
					return DataResult.success(Pair.of(Optional.of(slot.getFirst()), slot.getSecond()));
				}
				LOGGER.warn("Dropped a saved menu item that could not be read: {}",
						read.error().map(DataResult.Error::message).orElse("unknown error"));
				return DataResult.success(Pair.of(Optional.empty(), ops.empty()));
			}

			@Override
			public <T> DataResult<T> encode(Optional<Slot> slot, DynamicOps<T> ops, T prefix) {
				return slot.isPresent() ? CODEC.encode(slot.get(), ops, prefix) : DataResult.success(prefix);
			}
		};
	}
}
