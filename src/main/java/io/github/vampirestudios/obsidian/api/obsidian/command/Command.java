package io.github.vampirestudios.obsidian.api.obsidian.command;

import com.mojang.brigadier.arguments.ArgumentType;
import io.github.vampirestudios.obsidian.minecraft.ModIdArgument;
import io.github.vampirestudios.obsidian.utils.CommandPermissions;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.*;
import net.minecraft.commands.arguments.blocks.BlockPredicateArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.*;
import net.minecraft.commands.arguments.item.FunctionArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemPredicateArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;

import java.util.HashMap;
import java.util.Map;

public class Command {
	public abstract class Node {
		public Map<String, ArgumentNode> arguments;
		public Map<String, LiteralNode> literals;
		public String[] executes;
		public String[] aliases;
		public Integer op_level;

		public PermissionCheck getPermissionFromInt() {
			return CommandPermissions.forLevel(op_level);
		}

		public PermissionSet getPermissionSetFromInt() {
			return switch (op_level) {
				case 0 -> permission -> permission == Permissions.COMMANDS_ENTITY_SELECTORS;
				case 1 -> permission -> permission == Permissions.COMMANDS_MODERATOR;
				case 2 -> permission -> permission == Permissions.COMMANDS_GAMEMASTER;
				case 3 -> permission -> permission == Permissions.COMMANDS_ADMIN;
				case 4 -> permission -> permission == Permissions.COMMANDS_OWNER;
				default -> throw new IllegalStateException("Unexpected value: " + op_level);
			};
		}
	}

	public class CommandNode extends Node {
		public Identifier name;
		public boolean dedicatedOnly = false;
		public String[] executes;
	}

	public class ArgumentNode extends Node {
		public String type;
		public double min;
		public double max;
		public boolean center_integers;

		public ArgumentType<?> getArgumentType(CommandBuildContext commandBuildContext) {
			Map<String, ArgumentType<?>> argumentTypeMap = new HashMap<>();
			//Text stuff
			argumentTypeMap.put("brigadier:string", StringArgument.string());
			argumentTypeMap.put("brigadier:word", StringArgument.word());
			argumentTypeMap.put("brigadier:greedy", StringArgument.greedyString());
			argumentTypeMap.put("component", ComponentArgument.textComponent());
			argumentTypeMap.put("message", MessageArgument.message());

			argumentTypeMap.put("brigadier:bool", BooleanArgument.bool());

			argumentTypeMap.put("angel", AngleArgument.angle());

			//Block Stuff
			argumentTypeMap.put("block_predicate", BlockPredicateArgument.blockPredicate());
			argumentTypeMap.put("block_state", BlockStateArgument.block());

			//Structure Stuff
			argumentTypeMap.put("template_mirror", TemplateMirrorArgument.templateMirror());
			argumentTypeMap.put("template_rotation", TemplateRotationArgument.templateRotation());

			//Entity Stuff
			argumentTypeMap.put("entity_anchor", EntityAnchorArgument.anchor());
			argumentTypeMap.put("entity", EntityArgument.entity());
			argumentTypeMap.put("entities", EntityArgument.entities());
			argumentTypeMap.put("uuid", UuidArgument.uuid());
			argumentTypeMap.put("team", TeamArgument.team());

			//Player Stuff
			argumentTypeMap.put("player", EntityArgument.player());
			argumentTypeMap.put("players", EntityArgument.players());
			argumentTypeMap.put("game_profile", GameProfileArgument.gameProfile());
			argumentTypeMap.put("game_mode", GameModeArgument.gameMode());

			//Item Stuff
			argumentTypeMap.put("item_predicate", ItemPredicateArgument.itemPredicate());
			argumentTypeMap.put("item_slot", SlotArgument.slot());
			argumentTypeMap.put("item", ItemArgument.item());

			//NBT Stuff
			argumentTypeMap.put("nbt_compound_tag", CompoundTagArgument.compoundTag());
			argumentTypeMap.put("nbt_tag", NbtTagArgument.nbtTag());
			argumentTypeMap.put("nbt_path", NbtPathArgument.nbtPath());

			//Number Ranges
			argumentTypeMap.put("float_range", RangeArgument.floatRange());
			argumentTypeMap.put("int_range", RangeArgument.intRange());

			//Math
			argumentTypeMap.put("brigadier:double", DoubleArgument.doubleArg());
			argumentTypeMap.put("brigadier:double_min", DoubleArgument.doubleArg(min));
			argumentTypeMap.put("brigadier:double_min_max", DoubleArgument.doubleArg(min, max));
			argumentTypeMap.put("brigadier:float", FloatArgument.floatArg());
			argumentTypeMap.put("brigadier:float_min", FloatArgument.floatArg((float) min));
			argumentTypeMap.put("brigadier:float_min_max", FloatArgument.floatArg((float) min, (float) max));
			argumentTypeMap.put("brigadier:integer", IntegerArgument.integer());
			argumentTypeMap.put("brigadier:integer_min", IntegerArgument.integer((int) min));
			argumentTypeMap.put("brigadier:integer_min_max", IntegerArgument.integer((int) min, (int) max));
			argumentTypeMap.put("brigadier:long", LongArgument.longArg());
			argumentTypeMap.put("brigadier:long_min", LongArgument.longArg((long) min));
			argumentTypeMap.put("brigadier:long_min_max", LongArgument.longArg((long) min, (long) max));
			argumentTypeMap.put("operation", OperationArgument.operation());

			//Registry Stuff
			argumentTypeMap.put("resource_block", ResourceArgument.resource(Registries.BLOCK));
			argumentTypeMap.put("resource_item", ResourceArgument.resource(Registries.ITEM));
			argumentTypeMap.put("resource_entity", ResourceArgument.resource(Registries.ENTITY_TYPE));
			argumentTypeMap.put("resource_effect", ResourceArgument.resource(Registries.MOB_EFFECT));
			argumentTypeMap.put("resource_enchantment", ResourceArgument.resource(Registries.ENCHANTMENT));
			argumentTypeMap.put("resource_biome", ResourceArgument.resource(Registries.BIOME));
			argumentTypeMap.put("resource_feature", ResourceArgument.resource(Registries.FEATURE));
			argumentTypeMap.put("resource_structure", ResourceArgument.resource(Registries.STRUCTURE));

			argumentTypeMap.put("resource_or_tag_block", ResourceOrTagArgument.resourceOrTag(Registries.BLOCK));
			argumentTypeMap.put("resource_or_tag_item", ResourceOrTagArgument.resourceOrTag(Registries.ITEM));
			argumentTypeMap.put("resource_or_tag_entity", ResourceOrTagArgument.resourceOrTag(Registries.ENTITY_TYPE));
			argumentTypeMap.put("resource_or_tag_effect", ResourceOrTagArgument.resourceOrTag(Registries.MOB_EFFECT));
			argumentTypeMap.put("resource_or_tag_enchantment", ResourceOrTagArgument.resourceOrTag(Registries.ENCHANTMENT));
			argumentTypeMap.put("resource_or_tag_biome", ResourceOrTagArgument.resourceOrTag(Registries.BIOME));
			argumentTypeMap.put("resource_or_tag_feature", ResourceOrTagArgument.resourceOrTag(Registries.FEATURE));
			argumentTypeMap.put("resource_or_tag_structure", ResourceOrTagArgument.resourceOrTag(Registries.STRUCTURE));

			argumentTypeMap.put("resource_key_block", ResourceArgument.resource(Registries.BLOCK));
			argumentTypeMap.put("resource_key_item", ResourceArgument.resource(Registries.ITEM));
			argumentTypeMap.put("resource_key_entity", ResourceArgument.resource(Registries.ENTITY_TYPE));
			argumentTypeMap.put("resource_key_effect", ResourceArgument.resource(Registries.MOB_EFFECT));
			argumentTypeMap.put("resource_key_enchantment", ResourceArgument.resource(Registries.ENCHANTMENT));
			argumentTypeMap.put("resource_key_biome", ResourceArgument.resource(Registries.BIOME));
			argumentTypeMap.put("resource_key_feature", ResourceArgument.resource(Registries.FEATURE));
			argumentTypeMap.put("resource_key_structure", ResourceArgument.resource(Registries.STRUCTURE));

			argumentTypeMap.put("resource_or_tag_key_block", ResourceOrTagArgument.resourceOrTag(Registries.BLOCK));
			argumentTypeMap.put("resource_or_tag_key_item", ResourceOrTagArgument.resourceOrTag(Registries.ITEM));
			argumentTypeMap.put("resource_or_tag_key_entity", ResourceOrTagArgument.resourceOrTag(Registries.ENTITY_TYPE));
			argumentTypeMap.put("resource_or_tag_key_effect", ResourceOrTagArgument.resourceOrTag(Registries.MOB_EFFECT));
			argumentTypeMap.put("resource_or_tag_key_enchantment", ResourceOrTagArgument.resourceOrTag(Registries.ENCHANTMENT));
			argumentTypeMap.put("resource_or_tag_key_biome", ResourceOrTagArgument.resourceOrTag(Registries.BIOME));
			argumentTypeMap.put("resource_or_tag_key_feature", ResourceOrTagArgument.resourceOrTag(Registries.FEATURE));
			argumentTypeMap.put("resource_or_tag_key_structure", ResourceOrTagArgument.resourceOrTag(Registries.STRUCTURE));

			argumentTypeMap.put("resource_location", IdentifierArgument.id());

			//Scoreboard Stuff
			argumentTypeMap.put("objective", ObjectiveArgument.objective());
			argumentTypeMap.put("objective_criteria", ObjectiveCriteriaArgument.criteria());
			argumentTypeMap.put("scoreboard_slot", ScoreboardSlotArgument.displaySlot());
			argumentTypeMap.put("score_holder", ScoreHolderArgument.scoreHolder());
			argumentTypeMap.put("score_holders", ScoreHolderArgument.scoreHolders());

			//Position Stuff
			argumentTypeMap.put("block_pos", BlockPosArgument.blockPos());
			argumentTypeMap.put("column_pos", ColumnPosArgument.columnPos());
			argumentTypeMap.put("vec2", Vec2Argument.vec2());
			argumentTypeMap.put("vec2_centered_integers", Vec2Argument.vec2(center_integers));
			argumentTypeMap.put("vec3", Vec3Argument.vec3());
			argumentTypeMap.put("vec3_centered_integers", Vec3Argument.vec3(center_integers));
			argumentTypeMap.put("rotation", RotationArgument.rotation());
			argumentTypeMap.put("swizzle", SwizzleArgument.swizzle());

			//World stuff
			argumentTypeMap.put("heightmap", HeightmapTypeArgument.heightmap());
			argumentTypeMap.put("dimension", DimensionArgument.dimension());
			argumentTypeMap.put("time", TimeArgument.unboundedTime());

			//Game Tests
//            argumentTypeMap.put("test_class", TestClassNameArgument.testClassName());
//            argumentTypeMap.put("test_argument", TestFunctionArgument.testFunctionArgument());

			//Misc
			argumentTypeMap.put("particle_effect", ParticleArgument.particle());
			argumentTypeMap.put("team_color", TeamColorArgument.teamColor());
			argumentTypeMap.put("hex_color", HexColorArgument.hexColor());
			argumentTypeMap.put("function", FunctionArgument.functions());

			//Custom
			argumentTypeMap.put("mod_id", ModIdArgument.modIdArgument());

			return argumentTypeMap.get(type);
		}
	}

	public class LiteralNode extends Node {
	}

}
