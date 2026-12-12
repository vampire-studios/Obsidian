package io.github.vampirestudios.obsidian.minecraft;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import io.github.vampirestudios.obsidian.utils.CommandPermissions;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /obsidian screen <id> [player]} — opens a pack-defined screen properly, through the server.
 *
 * <p>The client's own {@code /opengui} only draws one to look at; this is the command that opens a menu the
 * server knows about, so its slots hold items and its buttons run the screen's actions. Held to the same
 * permission level as the other authoring commands, since a screen's buttons can do whatever the pack wrote.
 */
public final class JsonGuiCommand {

	private JsonGuiCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, _, _) -> dispatcher.register(
				Commands.literal("obsidian").then(Commands.literal("screen")
						.requires(Commands.hasPermission(CommandPermissions.GAMEMASTERS))
						.then(Commands.argument("gui", IdentifierArgument.id())
								.suggests(SuggestionProviders.serverOnly((_, _, builder) -> SuggestionContext.suggestResource(
										ContentRegistries.GUIS.keySet(), builder)))
								.executes(context -> open(context.getSource(),
										IdentifierArgument.getId(context, "gui"), context.getSource().getPlayerOrException()))
								.then(Commands.argument("player", EntityArgument.player())
										.executes(context -> open(context.getSource(),
												IdentifierArgument.getId(context, "gui"),
												EntityArgument.getPlayer(context, "player"))))))
		));
	}

	private static int open(CommandSourceStack source, Identifier gui, ServerPlayer player) throws CommandSyntaxException {
		if (!ContentRegistries.GUIS.containsKey(gui)) {
			source.sendFailure(Component.literal("No screen called \"" + gui + "\"."));
			return 0;
		}

		JsonGuis.open(player, gui);
		source.sendSuccess(() -> Component.literal("Opened " + gui + " for " + player.getName().getString()), false);
		return 1;
	}
}
