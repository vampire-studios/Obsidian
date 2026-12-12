package io.github.vampirestudios.obsidian.minecraft;

import io.github.vampirestudios.obsidian.api.obsidian.menu.CustomMenuConfig;
import io.github.vampirestudios.obsidian.network.StyledContainerPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A crate's rolled rewards, put into its menu one at a time so that opening one is a reveal rather than a
 * list. Shared by the crate menus on vanilla's screen and on Obsidian's, since neither the pacing nor the
 * handing over differs between them.
 *
 * <p>Which slot each reward lands in is decided here, once, before the menu opens — the pack's own
 * {@code reward_slots} when it names them, and otherwise the slots in order, shuffled if the pack asked for
 * that. The same plan is sent to the screen, so the animation waits on exactly the slots the server is going
 * to fill.
 *
 * <p>The reveal itself runs on the server: each reward is placed in the container, which the open menu syncs
 * like any other change. A crate with no interval fills its menu at once, as crates always did.
 */
public final class CrateReveal {

	/** The most a pack can stretch a reveal over, so a mistyped number cannot look like a broken crate. */
	public static final int MAX_INTERVAL = 100;

	private final SimpleContainer contents;
	private final List<CustomMenuConfig.LootPool.Rolled> pending = new ArrayList<>();
	/** One slot per reward, in the order they land. */
	private final List<Integer> plan = new ArrayList<>();
	private final int interval;
	private final @Nullable Identifier defaultSound;
	private final @Nullable Identifier finishSound;
	/** What the pool could have given, for the screen to cycle through while a reward is still coming. */
	private final List<Identifier> candidates;

	private int waited;
	private int revealed;
	private boolean granted;

	/**
	 * @param interval    ticks between rewards appearing; 0 or less fills the menu immediately
	 * @param candidates  every item the pool might give, which the screen cycles through in a slot that has not
	 *                    landed yet. What the player actually gets is placed here, never chosen from that list.
	 * @param rewardSlots the slots the pack wants its rewards in, in order; empty to fill the menu in order
	 * @param shuffle     whether to scatter the rewards across those slots rather than fill them in order
	 */
	public CrateReveal(SimpleContainer contents, List<CustomMenuConfig.LootPool.Rolled> rewards, int interval,
	                   @Nullable Identifier defaultSound, @Nullable Identifier finishSound,
	                   List<Identifier> candidates, List<Integer> rewardSlots, boolean shuffle,
	                   RandomSource random) {
		this.contents = contents;
		this.interval = Math.min(interval, MAX_INTERVAL);
		this.defaultSound = defaultSound;
		this.finishSound = finishSound;
		this.candidates = List.copyOf(candidates);
		for (CustomMenuConfig.LootPool.Rolled reward : rewards) {
			if (!reward.stack().isEmpty()) pending.add(reward);
		}

		planSlots(rewardSlots);
		if (shuffle) Collections.shuffle(plan, new Random(random.nextLong()));
		if (this.interval <= 0) fill();
	}

	/**
	 * Works out where each reward goes. A pack's slot is taken when it exists, is inside the menu and is not
	 * already promised to an earlier reward; anything else falls back to the next unused slot, so a short or
	 * careless list still leaves every reward somewhere to land.
	 */
	private void planSlots(List<Integer> rewardSlots) {
		for (int reward = 0; reward < pending.size(); reward++) {
			Integer wanted = rewardSlots != null && reward < rewardSlots.size() ? rewardSlots.get(reward) : null;
			int slot = wanted != null && wanted >= 0 && wanted < contents.getContainerSize() && !plan.contains(wanted)
					? wanted
					: nextFreeSlot();
			if (slot < 0) break;
			plan.add(slot);
		}
		// A roll with more rewards than the menu has room for is reported where it is rolled; the rest are
		// dropped here rather than piling into one slot.
		while (pending.size() > plan.size()) pending.removeLast();
	}

	private int nextFreeSlot() {
		for (int slot = 0; slot < contents.getContainerSize(); slot++) {
			if (!plan.contains(slot)) return slot;
		}
		return -1;
	}

	/** Whether anything is still to appear, which is what keeps a crate's menu worth watching. */
	public boolean revealing() {
		return revealed < plan.size();
	}

	/**
	 * What the screen is told when the menu opens, so it can animate the wait: which slots are going to fill,
	 * in order, how far apart, and what to cycle through meanwhile.
	 */
	public StyledContainerPayload.Reveal forScreen() {
		return new StyledContainerPayload.Reveal(List.copyOf(plan), interval, candidates);
	}

	/** Called on every tick the menu is open: reveals the next reward when its turn comes. */
	public void tick(Player player) {
		if (!revealing() || interval <= 0 || player.level().isClientSide()) return;
		if (++waited < interval) return;
		waited = 0;
		reveal(player);
	}

	/**
	 * Hands the rewards over, once, revealing anything still to come first — a player who closes the menu early
	 * keeps everything the crate rolled. Anything that does not fit is dropped at their feet.
	 */
	public void grant(Player player) {
		if (granted || player.level().isClientSide()) return;
		granted = true;
		fill();

		for (int slot = 0; slot < contents.getContainerSize(); slot++) {
			ItemStack stack = contents.removeItemNoUpdate(slot);
			if (stack.isEmpty()) continue;
			if (!player.addItem(stack)) player.drop(stack, false, Prediction.PREDICTED);
		}
	}

	private void reveal(@Nullable Player player) {
		if (!revealing()) return;
		CustomMenuConfig.LootPool.Rolled reward = pending.get(revealed);
		contents.setItem(plan.get(revealed), reward.stack());
		revealed++;

		if (player == null) return;
		// The entry's own sound when it has one, so a rare drop can announce itself.
		float pitch = Math.min(1.0F + 0.1F * (revealed - 1), 2.0F);
		play(player, reward.sound() != null ? reward.sound() : defaultSound, pitch);
		if (!revealing()) play(player, finishSound, 1.0F);
	}

	private void play(Player player, @Nullable Identifier id, float pitch) {
		if (id == null) return;
		SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(id);
		if (sound == null) return;
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				sound, SoundSource.PLAYERS, 0.7F, pitch);
	}

	/** Puts everything still pending into the menu at once, without the sounds. */
	private void fill() {
		while (revealing()) reveal(null);
	}
}
