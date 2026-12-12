package io.github.vampirestudios.obsidian.network;

import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.screen.ScreenStyle;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What a styled container screen is opened with: how many slots it holds, the look to draw them in, and — for a
 * crate — what it is about to reveal.
 *
 * <p>Sent with the open-screen packet rather than looked up, so one menu type serves every container size, and
 * a player without the pack still sees the screen the pack asked for. The look rides as JSON — the same object
 * the pack authored — so the wire format cannot drift out of step with the format as fields are added to it.
 */
public record StyledContainerPayload(String gui, int slots, @Nullable Reveal reveal) {

	/** Generous for a look, small enough that a hostile server cannot send a novel. */
	private static final int MAX_LENGTH = 8192;
	/** Nine rows of nine, the largest container Obsidian opens. */
	private static final int MAX_SLOTS = 81;

	public static final StreamCodec<RegistryFriendlyByteBuf, StyledContainerPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> {
				buffer.writeUtf(payload.gui, MAX_LENGTH);
				buffer.writeVarInt(payload.slots);
				buffer.writeBoolean(payload.reveal != null);
				if (payload.reveal != null) Reveal.STREAM_CODEC.encode(buffer, payload.reveal);
			},
			buffer -> new StyledContainerPayload(buffer.readUtf(MAX_LENGTH),
					Math.clamp(buffer.readVarInt(), 1, MAX_SLOTS),
					buffer.readBoolean() ? Reveal.STREAM_CODEC.decode(buffer) : null)
	);

	public static StyledContainerPayload of(ScreenStyle style, int slots) {
		return of(style, slots, null);
	}

	public static StyledContainerPayload of(ScreenStyle style, int slots, @Nullable Reveal reveal) {
		return new StyledContainerPayload(BaseGson.GSON.toJsonTree(style).toString(), slots, reveal);
	}

	/**
	 * The look the server sent, or the default container look when it cannot be read — a menu is built either
	 * way, so a malformed look costs the pack its styling rather than the player their items.
	 */
	public ScreenStyle style() {
		ScreenStyle sent = read();
		return sent != null ? sent : ScreenStyle.resolve(ScreenStyle.containerDefaults(slots), null);
	}

	private @Nullable ScreenStyle read() {
		try {
			ScreenStyle style = BaseGson.GSON.fromJson(gui, ScreenStyle.class);
			if (style == null || style.slots == null) return null;
			style.validate(slots, ScreenStyle.WIDTH, ScreenStyle.containerHeight(slots));
			return style;
		} catch (RuntimeException ignored) {
			return null;
		}
	}

	/**
	 * What a crate is about to put in its menu, so the screen can animate the wait rather than watch slots fill
	 * in silence: how many rewards are coming, how far apart, and which items the pool might give, for the
	 * cycling the player sees in a slot that has not landed yet.
	 *
	 * <p>None of it decides what the player gets — the server places the real rewards — so a client that
	 * ignores or misreads it loses the flourish and nothing else.
	 */
	public record Reveal(List<Integer> slots, int interval, List<Identifier> candidates) {

		/** A pool larger than this cycles through the first few; the rest would never be seen anyway. */
		private static final int MAX_CANDIDATES = 32;

		private static final StreamCodec<ByteBuf, List<Identifier>> CANDIDATES =
				Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_CANDIDATES));
		private static final StreamCodec<ByteBuf, List<Integer>> SLOTS =
				ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_SLOTS));

		public static final StreamCodec<RegistryFriendlyByteBuf, Reveal> STREAM_CODEC = StreamCodec.of(
				(buffer, reveal) -> {
					SLOTS.encode(buffer, reveal.slots);
					buffer.writeVarInt(reveal.interval);
					CANDIDATES.encode(buffer, reveal.candidates);
				},
				buffer -> new Reveal(SLOTS.decode(buffer),
						Math.clamp(buffer.readVarInt(), 0, 100), CANDIDATES.decode(buffer))
		);

		/** Whether there is anything to animate: a paced reveal with slots still to fill. */
		public boolean animates() {
			return !slots.isEmpty() && interval > 0;
		}

		/** Which reward this slot is waiting for, or -1 when it is not a reward slot at all. */
		public int rewardAt(int slot) {
			return slots.indexOf(slot);
		}
	}
}
