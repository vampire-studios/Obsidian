package io.github.vampirestudios.obsidian.addonapi.command;

import io.github.vampirestudios.obsidian.addonapi.model.ActionDefinition;
import io.github.vampirestudios.obsidian.utils.CommandPermissions;
import net.minecraft.server.permissions.PermissionCheck;

import java.util.List;

public class CommandDefinition {
	public String id;                // "addon:open_main_screen"
	public List<String> path;        // ["addon", "menu", "open"]
	public String description;
	public int permission_level = 0;

	public List<CommandArgumentDef> arguments;
	public List<ActionDefinition> execute;

	public PermissionCheck getPermissionFromInt() {
		return CommandPermissions.forLevel(permission_level);
	}
}
