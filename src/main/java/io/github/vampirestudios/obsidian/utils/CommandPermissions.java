package io.github.vampirestudios.obsidian.utils;

import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

public final class CommandPermissions {
	public static final PermissionCheck ALL = PermissionCheck.AlwaysPass.INSTANCE;
	public static final PermissionCheck MODERATORS = new PermissionCheck.Require(Permissions.COMMANDS_MODERATOR);
	public static final PermissionCheck GAMEMASTERS = new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER);
	public static final PermissionCheck ADMINS = new PermissionCheck.Require(Permissions.COMMANDS_ADMIN);
	public static final PermissionCheck OWNERS = new PermissionCheck.Require(Permissions.COMMANDS_OWNER);

	private CommandPermissions() {
	}

	public static PermissionCheck forLevel(int level) {
		return switch (level) {
			case 0 -> ALL;
			case 1 -> MODERATORS;
			case 2 -> GAMEMASTERS;
			case 3 -> ADMINS;
			case 4 -> OWNERS;
			default -> throw new IllegalStateException("Unexpected permission level: " + level);
		};
	}
}
