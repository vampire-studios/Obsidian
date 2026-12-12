package io.github.vampirestudios.obsidian.client.screen;

import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingMenu;
import io.github.vampirestudios.obsidian.minecraft.obsidian.ProcessingRecipes;
import io.github.vampirestudios.obsidian.mixins.client.ProcessingRecipeCollectionAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.recipebook.GhostSlots;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/** Vanilla search, pages, craftable filter and ghost slots, restricted to the open station. */
public final class ProcessingRecipeBookComponent extends RecipeBookComponent<ProcessingMenu> {
	private static final WidgetSprites FILTER = new WidgetSprites(
			Identifier.withDefaultNamespace("recipe_book/furnace_filter_enabled"),
			Identifier.withDefaultNamespace("recipe_book/furnace_filter_disabled"),
			Identifier.withDefaultNamespace("recipe_book/furnace_filter_enabled_highlighted"),
			Identifier.withDefaultNamespace("recipe_book/furnace_filter_disabled_highlighted"));
	private List<ItemStack> previousInputs = List.of();
	private List<Integer> ghostCounts = List.of();

	public ProcessingRecipeBookComponent(ProcessingMenu menu) {
		super(menu, List.of(new TabInfo(menu.stationId() == null ? Items.CRAFTING_TABLE
				: BuiltInRegistries.BLOCK.getValue(menu.stationId()).asItem(), ProcessingRecipes.CATEGORY)));
	}

	private static boolean canSupply(List<List<ItemStack>> inputs, int slot, List<ItemStack> available) {
		if (slot == inputs.size()) return true;
		for (ItemStack choice : inputs.get(slot)) {
			if (choice.isEmpty() || choice.getCount() > choice.getMaxStackSize()) continue;
			int count = available.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, choice)).mapToInt(ItemStack::getCount).sum();
			if (count < choice.getCount()) continue;
			List<ItemStack> rest = available.stream().map(ItemStack::copy).toList();
			int needed = choice.getCount();
			for (ItemStack stack : rest) {
				if (!ItemStack.isSameItemSameComponents(stack, choice)) continue;
				int take = Math.min(needed, stack.getCount());
				stack.shrink(take);
				needed -= take;
			}
			if (canSupply(inputs, slot + 1, rest)) return true;
		}
		return false;
	}

	/**
	 * Never open on a station that turned its book off. Whether the book is open is remembered once for every
	 * processing station, so one left open elsewhere would otherwise open here too, with no button to shut it.
	 */
	@Override
	public boolean isVisible() {
		return menu.gui().recipeBook && super.isVisible();
	}

	@Override
	public void setVisible(boolean visible) {
		super.setVisible(visible && menu.gui().recipeBook);
	}

	@Override
	public void toggleVisibility() {
		if (menu.gui().recipeBook) super.toggleVisibility();
	}

	@Override
	protected @NonNull WidgetSprites getFilterButtonTextures() {
		return FILTER;
	}

	@Override
	public void init(int width, int height, Minecraft client) {
		ghostCounts = List.of();
		super.init(width, height, client);
	}

	@Override
	public void slotClicked(SlotWidget widget) {
		if (widget != null && isCraftingSlot(widget.slot())) ghostCounts = List.of();
		super.slotClicked(widget);
	}

	@Override
	public void extractGhostRecipe(GuiGraphicsExtractor graphics, int leftPos, int topPos, boolean bigResult) {
		super.extractGhostRecipe(graphics, leftPos, topPos, bigResult);
		var font = Minecraft.getInstance().font;
		for (int i = 0; i < Math.min(ghostCounts.size(), menu.inputSlots()); i++) {
			if (ghostCounts.get(i) <= 1) continue;
			String count = ghostCounts.get(i).toString();
			Slot slot = menu.slots.get(i);
			graphics.text(font, count, leftPos + slot.x + 17 - font.width(count), topPos + slot.y + 9, 0xFFFFFFFF, true);
		}
	}

	@Override
	protected @NonNull Component getRecipeFilterName() {
		return Component.translatable("gui.obsidian.processing.craftable");
	}

	@Override
	protected boolean isCraftingSlot(Slot slot) {
		return slot.index < menu.layout().slotCount();
	}

	@Override
	protected void selectMatchingRecipes(RecipeCollection collection, StackedItemContents contents) {
		collection.selectRecipes(contents, display -> display instanceof ShapelessCraftingRecipeDisplay recipe
				&& recipe.craftingStation() instanceof SlotDisplay.ItemSlotDisplay(Holder<Item> item)
				&& menu.stationId() != null
				&& item.value() == BuiltInRegistries.BLOCK.getValue(menu.stationId()).asItem());
		var client = Minecraft.getInstance();
		if (client.player == null || client.level == null) return;
		ContextMap context = SlotDisplayContext.fromLevel(client.level);
		List<ItemStack> available = new ArrayList<>();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = client.player.getInventory().getItem(i);
			if (Inventory.isUsableForCrafting(stack)) available.add(stack.copy());
		}
		for (int i = 0; i < menu.inputSlots(); i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (Inventory.isUsableForCrafting(stack)) available.add(stack.copy());
		}
		for (var entry : collection.getRecipes()) {
			if (collection.isCraftable(entry.id()) && entry.display() instanceof ShapelessCraftingRecipeDisplay recipe
					&& !canSupply(recipe.ingredients().stream().map(input -> input.resolveForStacks(context)).toList(), 0, available))
				((ProcessingRecipeCollectionAccessor) collection).obsidian$craftable().remove(entry.id());
		}
	}

	@Override
	public void tick() {
		super.tick();
		boolean changed = previousInputs.size() != menu.inputSlots();
		for (int i = 0; !changed && i < menu.inputSlots(); i++) {
			ItemStack current = menu.slots.get(i).getItem(), previous = previousInputs.get(i);
			changed = current.getCount() != previous.getCount() || !ItemStack.isSameItemSameComponents(current, previous);
		}
		if (changed) {
			previousInputs = menu.slots.subList(0, menu.inputSlots()).stream().map(slot -> slot.getItem().copy()).toList();
			// Hopper insertions and completed batches also change craftability while the screen is open.
			Minecraft client = Minecraft.getInstance();
			slotClicked(new SlotWidget(menu.slots.getFirst(), client, 0, 0, 0, SlotWidget.defaultTooltip(client)));
		}
	}

	@Override
	protected void fillGhostRecipe(GhostSlots ghosts, RecipeDisplay display, ContextMap context) {
		ghostCounts = List.of();
		if (!(display instanceof ShapelessCraftingRecipeDisplay recipe)) return;
		// Vanilla decorates only the result ghost; counted station inputs need their quantities too.
		ghostCounts = recipe.ingredients().stream().map(input -> input.resolveForStacks(context).stream()
				.findFirst().map(ItemStack::getCount).orElse(0)).toList();
		ghosts.setResult(menu.resultSlot(), context, recipe.result());
		for (int i = 0; i < Math.min(recipe.ingredients().size(), menu.inputSlots()); i++)
			ghosts.setInput(menu.slots.get(i), context, recipe.ingredients().get(i));
		if (menu.usesFuel() && menu.slots.get(menu.inputSlots()).getItem().isEmpty()) {
			SlotDisplay fuel = new SlotDisplay.Composite(menu.fuels().stream().map(id -> (SlotDisplay)
					new SlotDisplay.ItemSlotDisplay(BuiltInRegistries.ITEM.getValue(id))).toList());
			ghosts.setInput(menu.slots.get(menu.inputSlots()), context, fuel);
		}
	}
}
