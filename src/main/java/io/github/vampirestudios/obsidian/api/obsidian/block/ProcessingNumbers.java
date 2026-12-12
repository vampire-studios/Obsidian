package io.github.vampirestudios.obsidian.api.obsidian.block;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProvider;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;

/**
 * The numbers a station is timed by, in every form vanilla has for them.
 *
 * <p>Vanilla splits them across two codecs, and neither takes all three forms on its own when a pack is
 * read: {@code ContextIntProviders.DIRECT_CODEC} takes a plain number or a provider written out
 * ({@code {"type": "minecraft:uniform", "min": 1, "max": 3}}), and {@link ResolvableInt#CODEC} takes a
 * plain number or the id of a provider a data pack registers. Addon files are read before data packs,
 * so a written-out provider is kept as written and a named one is looked up when it is sampled. Both
 * are sampled with the same {@code get(context, fallback)} a furnace samples its fuel with.
 */
public final class ProcessingNumbers {

	private ProcessingNumbers() {
	}

	/** A whole number: a plain one, a provider written out, or the id of a registered provider. */
	public record IntValue(Either<ContextIntProvider, ResolvableInt> value) {
		/** Written out first, so a plain number is read as one rather than as a reference that is not one. */
		public static final Codec<IntValue> CODEC = Codec.either(ContextIntProviders.DIRECT_CODEC, ResolvableInt.CODEC)
				.xmap(IntValue::new, IntValue::value);

		/** @param fallback what a named provider that no data pack registers gives instead */
		public int get(LootContext context, int fallback) {
			return value.map(provider -> provider.getInt(context), named -> named.get(context, fallback));
		}
	}

	/** A number that may have a fraction, in the same three forms. */
	public record FloatValue(Either<ContextFloatProvider, ResolvableFloat> value) {
		public static final Codec<FloatValue> CODEC = Codec.either(ContextFloatProviders.DIRECT_CODEC, ResolvableFloat.CODEC)
				.xmap(FloatValue::new, FloatValue::value);

		public float get(LootContext context, float fallback) {
			return value.map(provider -> provider.getFloat(context), named -> named.get(context, fallback));
		}
	}
}
