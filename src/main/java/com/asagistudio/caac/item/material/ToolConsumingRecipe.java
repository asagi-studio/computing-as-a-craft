package com.asagistudio.caac.item.material;

import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;

/**
 * A shaped recipe that uses its crafting tools up: the Forge Hammer and the Wire Cutter go into the hand machine they
 * make (the Hand Press, the Hand Wire Drawer) instead of staying in the grid one use more worn, as they do when they
 * make a plate or wire. Written in a recipe file as a shaped recipe, with this recipe's type.
 */
public final class ToolConsumingRecipe implements CraftingRecipe {
    public static final RecipeSerializer<ToolConsumingRecipe> SERIALIZER = new RecipeSerializer<>(
            ShapedRecipe.MAP_CODEC.xmap(ToolConsumingRecipe::new, ToolConsumingRecipe::shaped),
            ShapedRecipe.STREAM_CODEC.map(ToolConsumingRecipe::new, ToolConsumingRecipe::shaped));
    private final ShapedRecipe shaped;

    public ToolConsumingRecipe(ShapedRecipe shaped) { this.shaped = shaped; }
    /** The shaped recipe it is: its pattern, its ingredients and what it makes. */
    public ShapedRecipe shaped() { return shaped; }

    /** Nothing is left in the grid: the tools are used up with everything else. */
    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput input) { return NonNullList.withSize(input.size(), ItemStack.EMPTY); }
    @Override public boolean matches(CraftingInput input, Level level) { return shaped.matches(input, level); }
    @Override public ItemStack assemble(CraftingInput input) { return shaped.assemble(input); }
    @Override public boolean showNotification() { return shaped.showNotification(); }
    @Override public String group() { return shaped.group(); }
    @Override public CraftingBookCategory category() { return shaped.category(); }
    @Override public PlacementInfo placementInfo() { return shaped.placementInfo(); }
    @Override public List<RecipeDisplay> display() { return shaped.display(); }
    @Override public RecipeSerializer<ToolConsumingRecipe> getSerializer() { return SERIALIZER; }
}
