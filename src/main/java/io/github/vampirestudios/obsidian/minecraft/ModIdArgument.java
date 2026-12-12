package io.github.vampirestudios.obsidian.minecraft;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.github.vampirestudios.obsidian.Obsidian;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ModIdArgument implements SerializableArgument.ContextFree<String> {
	private static final List<String> EXAMPLES = Arrays.asList("fabric-api", "obsidian", "inventorysorter");
	private static final ModIdArgument INSTANCE = new ModIdArgument();
	public static final SerializableArgument.Type<ModIdArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

	public static ArgumentType<String> modIdArgument() {
		return INSTANCE.toBrigadier();
	}

	public static void register() {
		Registry.register(BuiltInRegistries.COMMAND_ARGUMENT_TYPE, Obsidian.id("mod_id"), TYPE);
	}

	@Override
	public SerializableArgument.Type<ModIdArgument> type() {
		return TYPE;
	}

	@Override
	public String parse(final StringReader reader) throws CommandSyntaxException {
		return reader.readUnquotedString();
	}

	@Override
	public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
		return SuggestionContext.suggest(FabricLoader.getInstance().getAllMods().stream().map(modContainer -> modContainer.getMetadata().getId()), builder);
	}

	@Override
	public Collection<String> getExamples() {
		return EXAMPLES;
	}
}
