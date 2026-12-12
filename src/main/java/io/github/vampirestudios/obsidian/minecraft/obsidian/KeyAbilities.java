package io.github.vampirestudios.obsidian.minecraft.obsidian;

import io.github.vampirestudios.obsidian.api.EventActionHandler;
import io.github.vampirestudios.obsidian.api.InteractionContext;
import io.github.vampirestudios.obsidian.api.obsidian.KeyBinding;
import io.github.vampirestudios.obsidian.api.obsidian.item.Item;
import io.github.vampirestudios.obsidian.api.obsidian.item.ObsidianItemHolder;
import io.github.vampirestudios.obsidian.network.KeyAbilityPayload;
import io.github.vampirestudios.obsidian.registry.ContentRegistries;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The server's half of a pack key binding: a press arrives as an id, and this decides what, if anything,
 * it does.
 *
 * <p>A press runs two things. First the binding's own {@code press} actions, for abilities every player
 * has. Then, for each item the player is wearing or holding, that item's {@code key_press:<binding id>}
 * event — which is how an ability is tied to a piece of gear without a condition on every action.
 */
public final class KeyAbilities {

	/** No binding fires more often than this, whatever it declares, so a held macro cannot flood the server. */
	private static final int MIN_COOLDOWN = 2;

	private static final Map<UUID, Map<Identifier, Long>> LAST_PRESS = new HashMap<>();
	/** Bindings each player has down. A release is only believed for a press that was accepted. */
	private static final Map<UUID, Set<Identifier>> HELD = new HashMap<>();

	private KeyAbilities() {
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(KeyAbilityPayload.TYPE, KeyAbilityPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(KeyAbilityPayload.TYPE,
				(payload, context) -> context.server().execute(() -> handle(context.player(), payload)));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			LAST_PRESS.remove(handler.player.getUUID());
			HELD.remove(handler.player.getUUID());
		});
	}

	private static void handle(ServerPlayer player, KeyAbilityPayload payload) {
		KeyBinding binding = ContentRegistries.KEY_ABILITIES.getValue(payload.key());
		if (binding == null || !player.isAlive() || player.isSpectator()) return;

		UUID who = player.getUUID();
		if (payload.pressed()) {
			long now = player.level().getGameTime();
			Map<Identifier, Long> presses = LAST_PRESS.computeIfAbsent(who, id -> new HashMap<>());
			Long last = presses.get(payload.key());
			// A clock that ran backwards — a dimension with its own time — must not lock the key forever.
			if (last != null && now >= last && now - last < Math.max(MIN_COOLDOWN, binding.cooldown)) return;
			presses.put(payload.key(), now);
			HELD.computeIfAbsent(who, id -> new HashSet<>()).add(payload.key());
		} else {
			Set<Identifier> held = HELD.get(who);
			if (held == null || !held.remove(payload.key())) return;
		}

		String event = payload.pressed() ? "press" : "release";
		run(binding.getEventActions(event),
				InteractionContext.ofBlock(player.level(), player.blockPosition(), player, null), event);

		String itemEvent = "key_" + event + ":" + payload.key();
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			Item worn = ObsidianItemHolder.of(player.getItemBySlot(slot).getItem());
			if (worn == null) continue;
			// An equipment context that also knows where the player stands, so gear can act on the world.
			run(worn.getEventActions(itemEvent),
					new InteractionContext(player.level(), player, null, player.blockPosition(), null, null, null, slot),
					itemEvent);
		}
	}

	private static void run(List<Map<String, Object>> actions, InteractionContext ctx, String event) {
		for (Map<String, Object> config : actions) {
			if (config == null) continue;
			EventActionHandler.dispatch(ctx, config.get("action") instanceof String name ? name : null, config, event);
		}
	}
}
