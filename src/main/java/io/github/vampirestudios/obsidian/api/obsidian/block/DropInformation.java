package io.github.vampirestudios.obsidian.api.obsidian.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public class DropInformation {

	private static final Identifier FORTUNE = Identifier.withDefaultNamespace("fortune");

	/**
	 * Whether Obsidian writes this block's loot table. On by default, because a registered block with no
	 * loot table drops nothing at all. Turn it off for a block that should genuinely drop nothing, or one
	 * whose loot table the pack ships itself in a data pack.
	 */
	@SerializedName("generate_loot_table")
	public boolean generateLootTable = true;

	/**
	 * Use this loot table instead of one of our own — any table that exists at break time, whether
	 * vanilla's, another mod's, or one your pack ships. The block is pointed straight at it, so nothing
	 * is generated for it and {@code drops} is ignored.
	 *
	 * <p>This is the block itself; its companion blocks are named individually in
	 * {@link #companionLootTables}.
	 */
	@SerializedName("loot_table")
	public Identifier lootTable;

	/**
	 * The same, for the companion blocks {@code additional_information} adds, keyed by which one:
	 * {@code slab}, {@code stairs}, {@code wall}, {@code fence}, {@code fence_gate}, {@code button},
	 * {@code pressure_plate}, {@code door} or {@code trapdoor}. Spelling is forgiving — the flag's own
	 * name works too, so {@code walls} and {@code fenceGate} are both understood.
	 */
	@SerializedName("companion_loot_tables")
	public Map<String, Identifier> companionLootTables;

	/** What the block drops instead of itself. */
	public Drop[] drops;

	/**
	 * The ore idiom: mining with Silk Touch gives the block itself, anything else gives {@link #drops}.
	 * Ignored when the block has no {@code drops}.
	 */
	@SerializedName("silk_touch_drops_block")
	public boolean silkTouchDropsBlock = false;

	/** Whether the drop survives being blown up, as almost every vanilla block's does. */
	@SerializedName("survives_explosion")
	public boolean survivesExplosion = true;

	@SerializedName("xp_drop_amount")
	public int xpDropAmount = 1;

	/** The table declared for one companion, or null when it should get one of its own. */
	public Identifier lootTableFor(String companion) {
		if (companionLootTables == null) return null;

		String wanted = normalize(companion);
		for (Map.Entry<String, Identifier> entry : companionLootTables.entrySet()) {
			if (normalize(entry.getKey()).equals(wanted)) return entry.getValue();
		}
		return null;
	}

	/** Folds the spellings of one companion together: {@code walls}, {@code fenceGate}, {@code fence_gate}. */
	private static String normalize(String key) {
		String folded = key.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "");
		return folded.equals("walls") ? "wall" : folded;
	}

	public static class Drop {
		public Identifier name;

		/** Only drops when the tool has Silk Touch. */
		@SerializedName("drops_if_silk_touch")
		public boolean dropsIfSilkTouch = false;

		/**
		 * Only drops in the block states named here, keyed by state property. A value is either exact —
		 * {@code {"age": 7}} — or a range, {@code {"age": {"min": 4}}}, with either bound left out.
		 *
		 * <p>This is what makes a crop drop produce only when it is grown and seeds at any stage, and it
		 * works on any property the block has, not just age.
		 */
		public JsonObject when;

		/** How many to drop: a number, or {@code {"min": 4, "max": 9}} for a random amount. */
		public Count count;

		/**
		 * How an enchantment adds to the amount: the formula name as a string, or an object carrying the
		 * formula's own settings. See {@link Fortune}.
		 */
		public Fortune fortune;

		/**
		 * The {@code when} clause as vanilla's state predicate wants it: every value a string, and a range
		 * an object of {@code min} and {@code max}.
		 *
		 * @return null when the drop is not conditioned on the block's state at all
		 */
		public Map<String, Object> stateWhen() {
			if (when == null || when.isEmpty()) return null;

			Map<String, Object> state = new LinkedHashMap<>();
			for (Map.Entry<String, JsonElement> entry : when.entrySet()) {
				String property = entry.getKey();
				JsonElement value = entry.getValue();
				if (value == null || value.isJsonNull()) continue;

				state.put(property, value.isJsonObject()
						? stateBounds(property, value.getAsJsonObject())
						: stateValue(property, value));
			}
			return state.isEmpty() ? null : state;
		}

		private static Map<String, Object> stateBounds(String property, JsonObject range) {
			Map<String, Object> bounds = new LinkedHashMap<>();
			if (present(range, "min")) bounds.put("min", stateValue(property, range.get("min")));
			if (present(range, "max")) bounds.put("max", stateValue(property, range.get("max")));
			if (bounds.isEmpty()) {
				throw new IllegalArgumentException("'when' range for \"" + property + "\" needs a min, a max, or both");
			}
			return bounds;
		}

		/** State values are compared as strings, whether they were written as numbers, booleans or names. */
		private static String stateValue(String property, JsonElement value) {
			if (!value.isJsonPrimitive()) {
				throw new IllegalArgumentException("'when' value for \"" + property
						+ "\" must be a number, a boolean or a name");
			}
			return value.getAsString();
		}

		/** Whether a key was written at all, counting an explicit {@code null} as left out. */
		private static boolean present(JsonObject object, String key) {
			JsonElement value = object.get(key);
			return value != null && !value.isJsonNull();
		}
	}

	/** A fixed amount when {@code min} and {@code max} are the same, a random one otherwise. */
	public record Count(int min, int max) {

		/** A plain number is a fixed amount; an object of {@code min} and {@code max} is a range. */
		public static final Codec<Count> CODEC = Codec.either(
						Codec.INT.xmap(amount -> new Count(amount, amount), Count::min),
						Bounds.CODEC.comapFlatMap(Bounds::toCount, Count::toBounds))
				.xmap(either -> either.map(Function.identity(), Function.identity()),
						count -> count.fixed() ? Either.left(count) : Either.right(count));

		public boolean fixed() {
			return min == max;
		}

		private Bounds toBounds() {
			return new Bounds(Optional.of(min), Optional.of(max));
		}

		/** The written form of a range, before the rule that a bound left out is the other one. */
		private record Bounds(Optional<Integer> min, Optional<Integer> max) {
			static final Codec<Bounds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
					Codec.INT.optionalFieldOf("min").forGetter(Bounds::min),
					Codec.INT.optionalFieldOf("max").forGetter(Bounds::max)
			).apply(instance, Bounds::new));

			DataResult<Count> toCount() {
				if (min.isEmpty() && max.isEmpty()) {
					return DataResult.error(() -> "'count' needs a min, a max, or both");
				}
				// A bound left out is the other one, so {"min": 4} is a fixed four rather than an open range.
				int low = min.orElseGet(max::orElseThrow);
				int high = max.orElseGet(min::orElseThrow);
				if (low > high) return DataResult.error(() -> "'count' has a min of " + low + " above its max of " + high);
				return DataResult.success(new Count(low, high));
			}
		}
	}

	/**
	 * @param formula    {@code ore_drops}, {@code uniform_bonus_count} or {@code binomial_with_bonus_count},
	 *                   the three vanilla knows
	 * @param bonusMultiplier {@code uniform_bonus_count} only
	 * @param extra           {@code binomial_with_bonus_count} only
	 * @param probability     {@code binomial_with_bonus_count} only
	 */
	public record Fortune(String formula, Identifier enchantment, int bonusMultiplier, int extra, float probability) {

		private static final Codec<Fortune> OBJECT = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.optionalFieldOf("formula", "ore_drops").forGetter(Fortune::formula),
				Identifier.CODEC.optionalFieldOf("enchantment", FORTUNE).forGetter(Fortune::enchantment),
				Codec.INT.optionalFieldOf("bonus_multiplier", 1).forGetter(Fortune::bonusMultiplier),
				Codec.INT.optionalFieldOf("extra", 3).forGetter(Fortune::extra),
				Codec.FLOAT.optionalFieldOf("probability", 0.5F).forGetter(Fortune::probability)
		).apply(instance, Fortune::new));

		/** A bare formula name takes the defaults; an object sets whichever of them it names. */
		public static final Codec<Fortune> CODEC = Codec.either(Codec.STRING, OBJECT)
				.xmap(either -> either.map(formula -> new Fortune(formula, FORTUNE, 1, 3, 0.5F), Function.identity()),
						Either::right);
	}
}
