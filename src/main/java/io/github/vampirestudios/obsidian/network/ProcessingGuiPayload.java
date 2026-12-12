package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the client needs to build a station's menu, sent with the open-screen packet itself: the
 * station's slots, its look, its fuels and its recipes.
 *
 * <p>Sending it with the packet rather than ahead of it is what lets one menu type serve every shape of
 * station — the client reads how many inputs and outputs to build from here, not from the type — and it
 * works for a station the client has no definition for, because the numbers travel rather than a
 * reference to them.
 *
 * <p>The look rides as JSON: it is the same object the pack authored, so the wire format cannot drift
 * out of step with the format as fields are added to it.
 */
public record ProcessingGuiPayload(String gui, Identifier station, ProcessingSettings.Layout layout,
                                   List<Identifier> fuels, boolean selection, List<Choice> choices) {

	/** Generous for a handful of numbers, small enough that a hostile server cannot send a novel. */
	private static final int MAX_LENGTH = 8192;
	/** The most of either kind of slot a station has; anything else on the wire is clamped to it. */
	private static final int MAX_SLOTS = 4;

	private static final StreamCodec<io.netty.buffer.ByteBuf, List<Identifier>> FUELS =
			Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(256));
	private static final StreamCodec<RegistryFriendlyByteBuf, List<Choice>> CHOICES =
			Choice.STREAM_CODEC.apply(ByteBufCodecs.list(256));

	public static final StreamCodec<RegistryFriendlyByteBuf, ProcessingGuiPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> {
				buffer.writeUtf(payload.gui, MAX_LENGTH);
				Identifier.STREAM_CODEC.encode(buffer, payload.station);
				buffer.writeVarInt(payload.layout.inputs());
				buffer.writeBoolean(payload.layout.fuel());
				buffer.writeVarInt(payload.layout.outputs());
				FUELS.encode(buffer, payload.fuels);
				buffer.writeBoolean(payload.selection);
				CHOICES.encode(buffer, payload.choices);
			},
			buffer -> new ProcessingGuiPayload(buffer.readUtf(MAX_LENGTH), Identifier.STREAM_CODEC.decode(buffer),
					new ProcessingSettings.Layout(Math.clamp(buffer.readVarInt(), 1, MAX_SLOTS), buffer.readBoolean(),
							Math.clamp(buffer.readVarInt(), 1, MAX_SLOTS)),
					FUELS.decode(buffer), buffer.readBoolean(), CHOICES.decode(buffer)));

	/**
	 * One recipe as the screen needs it: what it makes, and what each input slot must hold for it. The
	 * requirements travel resolved, so the client can grey out a choice the station cannot run without
	 * knowing anything about the recipe behind it.
	 *
	 * @param index  which recipe this is, in the order the station declared them — the number the client
	 *               sends back when the player picks it
	 * @param result the recipe's first result, which is what its button shows
	 */
	public record Choice(int index, ItemStack result, List<Requirement> inputs) {
		static final StreamCodec<RegistryFriendlyByteBuf, Choice> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Choice::index,
				ItemStack.OPTIONAL_STREAM_CODEC, Choice::result,
				Requirement.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_SLOTS)), Choice::inputs,
				Choice::new);

		/** How many of the material this choice asks for, which is what the button shows. */
		public int cost() {
			return inputs.isEmpty() ? 0 : inputs.getFirst().count();
		}
	}

	/** What one input slot must hold: any of these items, at least this many. */
	public record Requirement(List<Identifier> items, int count) {
		static final StreamCodec<RegistryFriendlyByteBuf, Requirement> STREAM_CODEC = StreamCodec.composite(
				Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(256)), Requirement::items,
				ByteBufCodecs.VAR_INT, Requirement::count,
				Requirement::new);

		/** Whether this is the right material at all, however little of it there is. */
		public boolean matchesItem(ItemStack stack) {
			return !stack.isEmpty() && items.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()));
		}

		/** Whether there is also enough of it to run the recipe. */
		public boolean satisfiedBy(ItemStack stack) {
			return matchesItem(stack) && stack.getCount() >= count;
		}
	}

	/**
	 * @param recipes    every recipe the station offers, in the order a pick's index refers to
	 * @param registries what each recipe's result is read against, for the icons on the choice buttons
	 */
	public static ProcessingGuiPayload of(ProcessingSettings settings, Identifier station,
	                                      List<ProcessingSettings.Recipe> recipes, HolderLookup.Provider registries) {
		// Always sent whole, defaults filled in, so the client never works out one the server already knows.
		return new ProcessingGuiPayload(BaseGson.GSON.toJsonTree(settings.resolvedGui()).toString(), station,
				settings.layout(), settings.fuelItems(), settings.picks(), choices(settings, recipes, registries));
	}

	/**
	 * Every recipe, in the station's order — including ones the station cannot currently run, because the
	 * index a choice carries is the one the player's pick is sent back as.
	 */
	private static List<Choice> choices(ProcessingSettings settings, List<ProcessingSettings.Recipe> recipes,
	                                    HolderLookup.Provider registries) {
		if (!settings.picks()) return List.of();
		List<Choice> choices = new ArrayList<>();
		for (int index = 0; index < recipes.size(); index++) {
			ProcessingSettings.Recipe recipe = recipes.get(index);
			List<Requirement> inputs = new ArrayList<>();
			for (ProcessingSettings.Input input : recipe.inputs) {
				inputs.add(new Requirement(items(input), input.count));
			}
			choices.add(new Choice(index, recipe.results.getFirst().stack(registries), inputs));
		}
		return choices;
	}

	/** A tag travels as the items in it: the client tests a stack against ids, not against the tag. */
	private static List<Identifier> items(ProcessingSettings.Input input) {
		if (input.item != null) return List.of(input.item);
		if (input.tag == null) return List.of();
		List<Identifier> items = new ArrayList<>();
		for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, input.tag))) {
			if (items.size() >= 256) break;
			holder.unwrapKey().ifPresent(key -> items.add(key.identifier()));
		}
		return items;
	}

	/**
	 * The screen the station sent, or its shape's defaults when that cannot be read — a menu is still
	 * built either way, so a malformed look costs the pack its styling rather than the player their items.
	 */
	public ScreenStyle gui(boolean bench) {
		ScreenStyle sent = read();
		return sent != null ? sent : ProcessingSettings.defaultStyle(layout, selection, bench);
	}

	private @Nullable ScreenStyle read() {
		try {
			ScreenStyle settings = BaseGson.GSON.fromJson(gui, ScreenStyle.class);
			if (settings == null || settings.slots == null || settings.progress == null
					|| settings.fuelGauge == null || settings.bookButton == null) return null;
			settings.validate(layout.slotCount());
			return settings;
		} catch (RuntimeException ignored) {
			return null;
		}
	}
}
