package io.github.vampirestudios.obsidian.addon_modules;

import io.github.vampirestudios.obsidian.api.EventActionHandler;
import io.github.vampirestudios.obsidian.api.InteractionContext;
import io.github.vampirestudios.obsidian.api.obsidian.AddonModule;
import io.github.vampirestudios.obsidian.api.obsidian.IAddonPack;
import io.github.vampirestudios.obsidian.api.obsidian.world.Pattern;
import io.github.vampirestudios.obsidian.minecraft.obsidian.PatternMatcher;
import io.github.vampirestudios.obsidian.minecraft.obsidian.DisplayBlockEntity;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import io.github.vampirestudios.obsidian.utils.AddonFormats;
import io.github.vampirestudios.obsidian.utils.BasicAddonInfo;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;

import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.failedRegistering;
import static io.github.vampirestudios.obsidian.configPack.ObsidianAddonLoader.register;

public class Patterns implements AddonModule {

	/** Registered once, the first time a pattern is loaded, rather than per definition. */
	private static boolean hooked = false;

	@Override
	public void init(IAddonPack addon, File file, BasicAddonInfo id) throws IOException {
		Pattern pattern = AddonFormats.read(addon, file, Pattern.class);
		if (pattern == null) return;

		Identifier patternId = Identifier.fromNamespaceAndPath(id.modId(), AddonFormats.baseName(file));
		try {
			pattern.id = patternId;
			pattern.validate();
			register(ContentRegistries.PATTERNS, "pattern", patternId, pattern);
			hookActivation();
		} catch (Exception e) {
			failedRegistering("pattern", file.getName(), e);
		}
	}

	/** One callback serves every pattern; it asks the registry which one the click could belong to. */
	private static void hookActivation() {
		if (hooked) return;
		hooked = true;

		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || player.isSpectator()) return InteractionResult.PASS;

			ItemStack held = player.getItemInHand(hand);
			BlockPos clicked = hit.getBlockPos();
			if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && hand != InteractionHand.MAIN_HAND)
				return InteractionResult.PASS;
			boolean preview = player.isShiftKeyDown() && held.isEmpty() && hand == InteractionHand.MAIN_HAND;
			Pattern closest = null;
			PatternMatcher.Preview closestShape = null;

			for (Pattern pattern : ContentRegistries.PATTERNS) {
				if (!preview && !matchesActivator(pattern, held)) continue;

				PatternMatcher.Match match = preview ? null : PatternMatcher.find(level, clicked, pattern);
				if (match != null && !preview) {
					if (activate(level, player, held, pattern, match)) return InteractionResult.SUCCESS;
				}
				if (!preview && pattern.anchor == null) continue;
				var shape = PatternMatcher.preview(level, clicked, pattern);
				// Incomplete hints need a named anchor, so ordinary building blocks do not claim clicks.
				if (shape != null && (shape.problems().isEmpty() || pattern.anchor != null)
						&& (closestShape == null || shape.problems().size() < closestShape.problems().size())) {
					closest = pattern;
					closestShape = shape;
				}
			}
			// A complete shape with the wrong activator still deserves a useful answer. This second pass
			// deliberately runs only after normal activation has had first chance to handle matching patterns.
			if (!preview && closest == null) {
				for (Pattern pattern : ContentRegistries.PATTERNS) {
					if (matchesActivator(pattern, held)) continue;
					PatternMatcher.Match match = PatternMatcher.find(level, clicked, pattern);
					if (match != null) {
						feedback(level, player, held, pattern, new PatternMatcher.Preview(match, List.of()), false);
						return InteractionResult.PASS;
					}
				}
			}
			if (closest != null) {
				feedback(level, player, held, closest, closestShape, preview);
				// A preview consumes the click so it cannot take an offering off a display.
				return preview ? InteractionResult.SUCCESS : InteractionResult.PASS;
			}
			return InteractionResult.PASS;
		});
	}

	/** No activator means an empty hand activates it; one means that item and nothing else. */
	private static boolean matchesActivator(Pattern pattern, ItemStack held) {
		if (pattern.activator == null) return held.isEmpty();

		Item activator = BuiltInRegistries.ITEM.getValue(pattern.activator);
		return activator != null && held.is(activator);
	}

	/**
	 * Pays for the shape and runs it.
	 *
	 * @return whether the activation happened, so the caller can stop looking
	 */
	private static boolean activate(Level level, Player player, ItemStack held, Pattern pattern,
	                                PatternMatcher.Match match) {
		InteractionContext ctx = InteractionContext.ofBlock(level, match.positions().isEmpty()
				? player.blockPosition() : match.positions().getFirst(), player, match.facing());

		List<OfferingPayment> offerings = offeringPayments(level, player, pattern, match);
		if (offerings == null || !canPay(player, pattern)) {
			feedback(level, player, held, pattern, new PatternMatcher.Preview(match, List.of()), false);
			runEvents(pattern, "on_fail", ctx);
			// Consumed either way: the shape was built and clicked, it just could not be paid for.
			return true;
		}

		// Reserve the activator before inventory payment can consume that same stack.
		if (pattern.consumeActivator && !player.getAbilities().instabuild) {
			held.shrink(1);
		}
		pay(player, pattern);
		for (OfferingPayment offering : offerings) {
			if (offering.consume()) {
				offering.entity().removeItem(offering.slot(), 1);
				offering.entity().setChanged();
			}
		}
		consumePattern(level, pattern, match);

		runEvents(pattern, "on_activate", ctx);
		if (level instanceof ServerLevel server) {
			io.github.vampirestudios.obsidian.minecraft.obsidian.WorldEventManager.onPattern(
					server, ctx.pos(), pattern.id, player);
		}
		return true;
	}

	private static void feedback(Level level, Player player, ItemStack held, Pattern pattern,
	                             PatternMatcher.Preview preview, boolean inspecting) {
		Component name = pattern.name == null ? Component.literal(pattern.id.getPath().replace('_', ' '))
				: pattern.name.getName();
		player.displayClientMessage(Component.translatable("message.obsidian.ritual.title", name), false);
		int shown = 0;
		for (var problem : preview.problems()) {
			if (shown++ >= 6) break;
			player.displayClientMessage(Component.translatable("message.obsidian.ritual.block",
					describe(problem.expected(), false), problem.position().toShortString()), false);
			mark(level, pattern, problem.position());
		}
		if (preview.problems().size() > 6) player.displayClientMessage(Component.translatable(
				"message.obsidian.ritual.more", preview.problems().size() - 6), false);
		if (!preview.problems().isEmpty()) return;
		boolean ready = true;
		if (!matchesActivator(pattern, held)) {
			player.displayClientMessage(Component.translatable("message.obsidian.ritual.activator",
					pattern.activator == null ? Component.translatable("message.obsidian.ritual.empty_hand")
							: describe(pattern.activator.toString(), true)), false);
			ready = false;
		}
		for (var offering : pattern.offerings) {
			for (BlockPos at : preview.match().keyedPositions().getOrDefault(offering.key, List.of())) {
				if (!(level.getBlockEntity(at) instanceof DisplayBlockEntity display)
						|| offering.slot >= display.getContainerSize() || !display.canOpen(player)
						|| !offering.matches(display.getItem(offering.slot))) {
					player.displayClientMessage(Component.translatable("message.obsidian.ritual.offering",
							describe(offering.item != null ? offering.item.toString() : "#" + offering.tag, true),
							offering.slot + 1, at.toShortString()), false);
					mark(level, pattern, at);
					ready = false;
				}
			}
		}
		List<Component> paymentProblems = paymentProblems(player, pattern);
		paymentProblems.forEach(problem -> player.displayClientMessage(problem, false));
		if (!paymentProblems.isEmpty()) ready = false;
		if (ready && inspecting) player.displayClientMessage(Component.translatable("message.obsidian.ritual.ready"), false);
	}

	private static Component describe(String id, boolean item) {
		Identifier parsed = Identifier.tryParse(id);
		if (parsed != null) {
			if (item && BuiltInRegistries.ITEM.containsKey(parsed))
				return new ItemStack(BuiltInRegistries.ITEM.getValue(parsed)).getHoverName();
			if (!item && BuiltInRegistries.BLOCK.containsKey(parsed))
				return BuiltInRegistries.BLOCK.getValue(parsed).getName();
		}
		return Component.literal(id);
	}

	private static void mark(Level level, Pattern pattern, BlockPos at) {
		if (pattern.feedbackParticles && level instanceof ServerLevel server) {
			server.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5,
					4, 0.2, 0.2, 0.2, 0.01);
		}
	}

	private record OfferingPayment(DisplayBlockEntity entity, int slot, boolean consume) {
	}

	private static List<OfferingPayment> offeringPayments(Level level, Player player, Pattern pattern, PatternMatcher.Match match) {
		List<OfferingPayment> payments = new ArrayList<>();
		for (var offering : pattern.offerings) {
			List<BlockPos> positions = match.keyedPositions().get(offering.key);
			if (positions == null || positions.isEmpty()) {
				return null;
			}
			for (BlockPos pos : positions) {
				// A station's slots are its own business; offerings are read off display blocks.
				if (!(level.getBlockEntity(pos) instanceof DisplayBlockEntity entity)
						|| offering.slot >= entity.getContainerSize() || !entity.canOpen(player)
						|| !offering.matches(entity.getItem(offering.slot))) {
					return null;
				}
				payments.add(new OfferingPayment(entity, offering.slot, offering.consume));
			}
		}
		return payments;
	}

	private static boolean canPay(Player player, Pattern pattern) {
		return paymentProblems(player, pattern).isEmpty();
	}

	private static List<Component> paymentProblems(Player player, Pattern pattern) {
		List<Component> problems = new ArrayList<>();
		Pattern.Cost cost = pattern.cost;
		if (cost == null || (player.getAbilities().instabuild && !cost.chargeCreative)) return problems;

		if (player.experienceLevel < cost.experienceLevels)
			problems.add(Component.translatable("message.obsidian.ritual.levels", cost.experienceLevels));

		Map<Identifier, Integer> required = new java.util.LinkedHashMap<>();
		for (Pattern.Cost.Entry entry : cost.items) {
			if (entry.item == null) continue;
			required.merge(entry.item, entry.count(), Math::addExact);
		}
		// The cost and activator must both be available before either is taken.
		if (pattern.activator != null && pattern.consumeActivator && !player.getAbilities().instabuild) {
			required.merge(pattern.activator, 1, Math::addExact);
		}
		for (var entry : required.entrySet()) {
			int found = BuiltInRegistries.ITEM.containsKey(entry.getKey())
					? ContainerHelper.clearOrCountMatchingItems(player.getInventory(),
						stack -> stack.is(BuiltInRegistries.ITEM.getValue(entry.getKey())), entry.getValue(), true) : 0;
			if (found < entry.getValue()) problems.add(Component.translatable("message.obsidian.ritual.cost",
					entry.getValue() - found, describe(entry.getKey().toString(), true)));
		}
		return problems;
	}

	private static void pay(Player player, Pattern pattern) {
		Pattern.Cost cost = pattern.cost;
		if (cost == null) return;
		if (player.getAbilities().instabuild && !cost.chargeCreative) return;

		if (cost.experienceLevels > 0) player.giveExperienceLevels(-cost.experienceLevels);

		for (Pattern.Cost.Entry entry : cost.items) {
			if (entry.item == null) continue;
			Item item = BuiltInRegistries.ITEM.getValue(entry.item);
			if (item == null) continue;

			ContainerHelper.clearOrCountMatchingItems(player.getInventory(),
					stack -> stack.is(item), entry.count(), false);
		}
	}

	/** Removes the shape, or turns it into {@code replace_with}. */
	private static void consumePattern(Level level, Pattern pattern, PatternMatcher.Match match) {
		if (!pattern.consumePattern) return;

		Block replacement = pattern.replaceWith == null
				? Blocks.AIR
				: BuiltInRegistries.BLOCK.getValue(pattern.replaceWith);
		BlockState state = (replacement == null ? Blocks.AIR : replacement).defaultBlockState();

		match.positions().forEach(pos -> level.setBlockAndUpdate(pos, state));
	}

	private static void runEvents(Pattern pattern, String event, InteractionContext ctx) {
		for (Map<String, Object> actionConfig : pattern.getEventActions(event)) {
			EventActionHandler.dispatch(ctx, (String) actionConfig.get("action"), actionConfig, event);
		}
	}

	@Override
	public String getType() {
		return "world/pattern";
	}
}
