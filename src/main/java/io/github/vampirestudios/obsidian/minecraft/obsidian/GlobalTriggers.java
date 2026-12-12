package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.EventActionHandler;
import io.github.vampirestudios.obsidian.api.InteractionContext;
import io.github.vampirestudios.obsidian.api.obsidian.world.Trigger;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Fires the events of every {@code world/trigger} file.
 *
 * <p>Each context is built around the player the event is about, standing where they stand — so the
 * player actions reach them and the positional ones happen at their feet. Where the event involves a
 * second party it is the target: the killer on {@code player_death}, the victim on {@code kill_entity}.
 */
public final class GlobalTriggers {

	/** An action here can cause the very event it answers — damage on {@code player_hurt}, say. */
	private static final int MAX_DEPTH = 4;
	private static int depth;

	private GlobalTriggers() {
	}

	public static void register() {
		ServerPlayerEvents.JOIN.register(player -> fire("player_join", at(player, null)));
		ServerPlayerEvents.LEAVE.register(player -> fire("player_leave", at(player, null)));
		// "alive" is true when the old body was never killed, which is the trip back from the End.
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (!alive) fire("player_respawn", at(newPlayer, null));
		});
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
				fire("dimension_change", at(player, null)));

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			LivingEntity killer = source.getEntity() instanceof LivingEntity living ? living : null;
			if (entity instanceof ServerPlayer player) fire("player_death", at(player, killer));
			if (killer instanceof ServerPlayer player && killer != entity) {
				// Where the victim fell rather than where the killer stands: that is where a drop belongs.
				fire("kill_entity", new InteractionContext(entity.level(), player, entity, entity.blockPosition(),
						null, null, entity.position(), null));
			}
		});

		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (!(entity instanceof ServerPlayer player) || damageTaken <= 0.0F) return;
			LivingEntity attacker = source.getEntity() instanceof LivingEntity living && living != entity ? living : null;
			fire("player_hurt", at(player, attacker));
		});

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (!level.isClientSide() && !player.isSpectator() && entity instanceof LivingEntity living) {
				fire("attack_entity", at(player, living));
			}
			return InteractionResult.PASS;
		});

		// Before the break, not after it, so conditions can still ask what the block was.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (!level.isClientSide()) fire("break_block", InteractionContext.ofBlock(level, pos, player, null));
			return true;
		});
	}

	private static InteractionContext at(Player player, @Nullable LivingEntity other) {
		return InteractionContext.ofBlock(player.level(), player.blockPosition(), player, null).withTarget(other);
	}

	/** Runs every trigger file's actions for one event. */
	public static void fire(String event, InteractionContext ctx) {
		if (ctx.level().isClientSide() || depth >= MAX_DEPTH) return;

		depth++;
		try {
			for (Trigger trigger : ContentRegistries.TRIGGERS) {
				run(trigger.getEventActions(event), ctx, event);
			}
		} finally {
			depth--;
		}
	}

	/** Runs the {@code repeat} lists that are due this tick, once for each living, online player. */
	public static void tick(MinecraftServer server) {
		int now = server.getTickCount();
		for (Trigger trigger : ContentRegistries.TRIGGERS) {
			if (trigger.repeat == null) continue;
			for (Trigger.Repeat repeat : trigger.repeat) {
				if (repeat == null || repeat.actions == null || repeat.actions.isEmpty()) continue;
				if (now % Math.max(1, repeat.every) != 0) continue;

				for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
					if (player.isAlive()) run(repeat.actions, at(player, null), "repeat");
				}
			}
		}
	}

	private static void run(List<Map<String, Object>> actions, InteractionContext ctx, String event) {
		for (Map<String, Object> config : actions) {
			if (config == null) continue;
			EventActionHandler.dispatch(ctx, config.get("action") instanceof String name ? name : null, config, event);
		}
	}
}
