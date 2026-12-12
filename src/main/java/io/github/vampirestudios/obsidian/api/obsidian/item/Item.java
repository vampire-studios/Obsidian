package io.github.vampirestudios.obsidian.api.obsidian.item;

import com.electronwill.nightconfig.core.conversion.Path;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import io.github.vampirestudios.obsidian.BaseGson;
import io.github.vampirestudios.obsidian.api.obsidian.ItemDisplayInformation;
import io.github.vampirestudios.obsidian.api.obsidian.PackText;
import io.github.vampirestudios.obsidian.api.obsidian.menu.CustomMenuConfig;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.*;
import java.util.function.Consumer;

public class Item {
	public String template;
	public ItemType type;
	public ItemInformation information;
	public ItemDisplayInformation rendering;
	@SerializedName("use_actions")
	@Path("use_actions")
	public UseActions useActions;
	public DataComponentMap components;
	public boolean damageable = true;
	public List<Object> lore = new ArrayList<>();
	public Map<Identifier, Identifier> drops = new HashMap<>();
	public Map<String, List<Map<String, Object>>> events = new HashMap<>();

	@SerializedName("menu_config")
	public CustomMenuConfig menuConfig;

	public List<PackText> getLore() {
		List<PackText> lore1 = new ArrayList<>();
		if (lore == null) return lore1;
		for (Object o : lore) {
			PackText specialText = switch (o) {
				case String s -> {
					PackText specialText1 = new PackText();
					specialText1.text = s;
					yield specialText1;
				}
				case PackText specialText1 -> specialText1;
				case JsonObject object -> BaseGson.GSON.fromJson(object, PackText.class);
				case Map<?, ?> map -> BaseGson.GSON.fromJson(BaseGson.GSON.toJsonTree(map), PackText.class);
				default -> throw new IllegalStateException("Unexpected value: " + o);
			};
			lore1.add(specialText);
		}
		return lore1;
	}

	public void addLore(Consumer<Component> tooltip) {
		if (lore != null && !lore.isEmpty()) {
			for (PackText text : getLore()) {
				tooltip.accept(text.getName());
			}
		}
	}

	public List<Map<String, Object>> getEventActions(String event) {
		return events.getOrDefault(event, Collections.emptyList());
	}

	public enum ItemType {
		SHEARS,
		BUNDLE,
		CUSTOM_MENU
	}
}