package io.github.vampirestudios.obsidian.api;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.vampirestudios.obsidian.utils.CommandPermissions;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.github.vampirestudios.obsidian.minecraft.obsidian.PlayerStateData;
import io.github.vampirestudios.obsidian.network.PlayerStatePayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/**
 * The flags and counters a pack keeps on a player.
 *
 * <p>This is the memory the event actions otherwise lack: "has this player done that", "how many of
 * those do they have". Values live in {@link PlayerStateData} with the world, and every change is sent to
 * the player it belongs to, so a HUD element can show a counter without asking.
 *
 * <p>Keys are plain strings. Prefixing them with the pack's namespace — {@code examplepack:mana} — keeps
 * two packs from sharing a counter by accident, but nothing enforces it.
 */
public final class PlayerState {

	private static final Logger LOGGER = LogManager.getLogger();

	private PlayerState() {
	}

	public static void register() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				send(handler.player, new PlayerStatePayload(true, data(server).all(handler.player.getUUID()))));

		CommandRegistrationCallback.EVENT.register((dispatcher, _, _) -> dispatcher.register(
				Commands.literal("obsidian").then(Commands.literal("state")
						.requires(Commands.hasPermission(CommandPermissions.GAMEMASTERS))
						.then(Commands.argument("player", EntityArgument.player())
								.then(Commands.literal("list").executes(PlayerState::list))
								.then(Commands.literal("get")
										.then(Commands.argument("key", StringArgument.string())
												.suggests(SuggestionProviders.serverOnly(PlayerState::suggestKeys))
												.executes(PlayerState::read)))
								.then(Commands.literal("set")
										.then(Commands.argument("key", StringArgument.string())
												.suggests(SuggestionProviders.serverOnly(PlayerState::suggestKeys))
												.then(Commands.argument("value", DoubleArgument.doubleArg())
														.executes(PlayerState::write))))
								.then(Commands.literal("clear")
										.executes(PlayerState::clearAll)
										.then(Commands.argument("key", StringArgument.string())
												.suggests(SuggestionProviders.serverOnly(PlayerState::suggestKeys))
												.executes(PlayerState::clearOne)))))
		));
	}

	/** A player's value, or zero when it was never set. */
	public static double get(ServerPlayer player, String key) {
		return data(player.level().getServer()).get(player.getUUID(), key);
	}

	public static boolean isSet(ServerPlayer player, String key) {
		return get(player, key) != 0.0D;
	}

	public static void set(ServerPlayer player, String key, double value) {
		if (key.length() > PlayerStatePayload.MAX_KEY_LENGTH) {
			LOGGER.warn("Player state key is longer than {} characters and was ignored: {}", PlayerStatePayload.MAX_KEY_LENGTH, key);
			return;
		}
		if (Double.isNaN(value) || Double.isInfinite(value)) return;

		if (data(player.level().getServer()).set(player.getUUID(), key, value)) {
			send(player, new PlayerStatePayload(false, Map.of(key, value)));
		}
	}

	/**
	 * Adds to a counter and returns what it became. The bounds are optional, and are what keep a resource
	 * such as mana from overfilling or going into debt.
	 */
	public static double add(ServerPlayer player, String key, double amount, @Nullable Double min, @Nullable Double max) {
		double next = get(player, key) + amount;
		if (min != null && next < min) next = min;
		if (max != null && next > max) next = max;
		set(player, key, next);
		return next;
	}

	private static PlayerStateData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(PlayerStateData.TYPE);
	}

	private static void send(ServerPlayer player, PlayerStatePayload payload) {
		if (ServerPlayNetworking.canSend(player, PlayerStatePayload.TYPE)) ServerPlayNetworking.send(player, payload);
	}

	// -- /obsidian state ---------------------------------------------------------------------------

	private static CompletableFuture<Suggestions> suggestKeys(MinecraftServer server,
	                                                         CommandContext<? extends SuggestionContext> context,
	                                                         SuggestionsBuilder builder) {
		try {
			CommandSourceStack source = context.getSource() instanceof CommandSourceStack stack ? stack
					: context.getSource().entity() instanceof ServerPlayer suggesting ? suggesting.createCommandSourceStack()
					: null;
			if (source == null) return builder.buildFuture();
			ServerPlayer player = context.getArgument("player", EntitySelector.class).findSinglePlayer(source);
			return SuggestionContext.suggest(
					data(server).all(player.getUUID()).keySet().stream().map(StringArgumentType::escapeIfRequired),
					builder);
		} catch (CommandSyntaxException | IllegalArgumentException unresolved) {
			return builder.buildFuture();
		}
	}

	private static int list(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, "player");
		Map<String, Double> values = new TreeMap<>(data(context.getSource().getServer()).all(player.getUUID()));
		if (values.isEmpty()) {
			context.getSource().sendSuccess(() -> Component.literal(player.getName().getString() + " has no state set."), false);
			return 0;
		}
		values.forEach((key, value) -> context.getSource().sendSuccess(() -> Component.literal(key + " = " + format(value)), false));
		return values.size();
	}

	private static int read(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, "player");
		String key = StringArgumentType.getString(context, "key");
		double value = get(player, key);
		context.getSource().sendSuccess(() -> Component.literal(key + " = " + format(value)), false);
		return (int) value;
	}

	private static int write(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, "player");
		String key = StringArgumentType.getString(context, "key");
		double value = DoubleArgumentType.getDouble(context, "value");
		set(player, key, value);
		context.getSource().sendSuccess(() -> Component.literal("Set " + key + " to " + format(value) + " for " + player.getName().getString()), true);
		return 1;
	}

	private static int clearOne(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, "player");
		String key = StringArgumentType.getString(context, "key");
		set(player, key, 0.0D);
		context.getSource().sendSuccess(() -> Component.literal("Cleared " + key + " for " + player.getName().getString()), true);
		return 1;
	}

	private static int clearAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, "player");
		boolean cleared = data(context.getSource().getServer()).clear(player.getUUID());
		if (cleared) send(player, new PlayerStatePayload(true, Map.of()));
		context.getSource().sendSuccess(() -> Component.literal("Cleared all state for " + player.getName().getString()), true);
		return cleared ? 1 : 0;
	}

	private static String format(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
	}
}
