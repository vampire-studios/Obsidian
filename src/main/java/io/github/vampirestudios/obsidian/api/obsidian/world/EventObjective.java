package io.github.vampirestudios.obsidian.api.obsidian.world;

import com.google.gson.annotations.SerializedName;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import io.github.vampirestudios.obsidian.api.obsidian.block.ProcessingSettings;

/** One shared stage objective. All objectives in a stage must complete. */
public class EventObjective {
	public enum Type { DELIVERY, HOLD_AREA, ACTIVATE_PATTERN, PROCESSING }
	/** Stable within the stage; also the key used in saved progress. */
	public String id;
	/** Optional tracker label. Defaults to a translated instruction for the objective type. */
	public io.github.vampirestudios.obsidian.api.obsidian.PackText name;
	/** Show the objective's centre and distance beneath its tracker row. */
	public boolean marker = false;
	public Type type;
	public Identifier item;
	public Identifier tag;
	public Identifier pattern;
	public Identifier station;
	public String recipe;
	public int count = 1;
	public int ticks = 200;
	public int radius = 4;
	public int x;
	public int y;
	public int z;
	@SerializedName("min_players")
	public int minPlayers = 1;
	public boolean continuous = true;
	/** Points per accepted item or distinct activation. Unattributed objectives default to zero. */
	@SerializedName("contribution_points")
	public Integer contributionPoints;

	public int contributionPoints() {
		return contributionPoints != null ? contributionPoints
				: type == Type.DELIVERY || type == Type.ACTIVATE_PATTERN ? 1 : 0;
	}

	public BlockPos at(BlockPos origin) { return origin.offset(x, y, z); }
	public int target() { return type == Type.HOLD_AREA ? ticks : count; }
	public boolean matches(ItemStack stack) {
		ProcessingSettings.Input input = new ProcessingSettings.Input();
		input.item = item;
		input.tag = tag;
		return input.matches(stack);
	}

	public void validate() {
		// First, so the checks below can name the objective and know its type.
		if (id == null || id.isBlank() || id.length() > 128 || type == null)
			throw new IllegalArgumentException("Each objective needs an id and type DELIVERY, HOLD_AREA, ACTIVATE_PATTERN or PROCESSING");
		if (contributionPoints != null && (contributionPoints < 0 || contributionPoints > 1000))
			throw new IllegalArgumentException("Objective " + id + ": contribution_points must be 0–1000");
		if (contributionPoints() > 0 && type != Type.DELIVERY && type != Type.ACTIVATE_PATTERN)
			throw new IllegalArgumentException("Only DELIVERY and ACTIVATE_PATTERN objectives can award contribution_points");
		if (count < 1 || count > 1000000 || ticks < 1 || ticks > 1200000 || radius < 1 || radius > 128
				|| minPlayers < 1 || minPlayers > 100 || Math.abs((long) x) > 128
				|| Math.abs((long) y) > 128 || Math.abs((long) z) > 128)
			throw new IllegalArgumentException("Objective " + id + ": count 1–1000000, ticks 1–1200000, radius/offsets up to 128, min_players 1–100");
		if (type == Type.DELIVERY && (item == null) == (tag == null))
			throw new IllegalArgumentException("Delivery objective " + id + " needs item OR tag");
		if (type == Type.ACTIVATE_PATTERN && pattern == null)
			throw new IllegalArgumentException("Activation objective " + id + " needs a pattern id");
		if (type == Type.PROCESSING && (station == null || recipe == null || recipe.isBlank()))
			throw new IllegalArgumentException("Processing objective " + id + " needs a station block id and inline recipe id");
	}
}
