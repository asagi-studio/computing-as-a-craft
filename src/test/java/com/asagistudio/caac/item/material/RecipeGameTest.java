package com.asagistudio.caac.item.material;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.item.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** CaaC's recipes, as the server loaded them with the vanilla ones: none shares a layout, and the tools wear and stay. */
public final class RecipeGameTest {
    private RecipeGameTest() {}

    private static ItemStack first(Optional<Ingredient> ingredient) {
        return ingredient.flatMap(i -> i.items().findFirst()).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** The grid a player fills to make the recipe, with the first item each ingredient takes. */
    private static CraftingInput laidOut(CraftingRecipe recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return CraftingInput.of(shaped.getWidth(), shaped.getHeight(), shaped.getIngredients().stream().map(RecipeGameTest::first).toList());
        }
        var items = new ArrayList<ItemStack>();
        for (Ingredient ingredient : recipe.placementInfo().ingredients()) items.add(first(Optional.of(ingredient)));
        int width = Math.min(3, items.size()), height = (items.size() + 2) / 3;
        while (items.size() < width * height) items.add(ItemStack.EMPTY);
        return CraftingInput.of(width, height, items);
    }

    /** Laid out in the grid, each CaaC recipe makes its own result and matches no other recipe, vanilla's included. */
    public static void noRecipeSharesALayout(GameTestHelper test) {
        var level = test.getLevel();
        List<RecipeHolder<?>> crafting = level.getServer().getRecipeManager().getRecipes().stream()
                .filter(holder -> holder.value() instanceof CraftingRecipe).toList();
        int checked = 0;
        for (var holder : crafting) {
            if (!holder.id().identifier().getNamespace().equals(CaaC.MOD_ID)) continue;
            var input = laidOut((CraftingRecipe) holder.value());
            test.assertTrue(((CraftingRecipe) holder.value()).matches(input, level), holder.id() + " matches its own layout");
            for (var other : crafting) {
                if (other == holder) continue;
                test.assertFalse(((CraftingRecipe) other.value()).matches(input, level), holder.id() + " shares its layout with " + other.id());
            }
            checked++;
        }
        test.assertTrue(checked >= 30, "CaaC's crafting recipes are all loaded: " + checked);
        test.succeed();
    }

    private static ItemStack worn(net.minecraft.world.level.Level level, CraftingRecipe recipe, ItemStack material, ItemStack tool) {
        var input = CraftingInput.of(2, 1, List.of(material, tool));
        if (!recipe.matches(input, level)) throw new AssertionError(recipe + " takes " + material + " and " + tool);
        return recipe.getRemainingItems(input).get(1);
    }

    /** Making a plate or wire leaves the tool in the grid one use more worn; the last use breaks it. */
    public static void toolsWearAndStay(GameTestHelper test) {
        var manager = test.getLevel().getServer().getRecipeManager();
        for (var made : List.of(
                new Object[] {"iron_plate", new ItemStack(Items.IRON_INGOT), ModItems.FORGE_HAMMER.get()},
                new Object[] {"copper_plate", new ItemStack(Items.COPPER_INGOT), ModItems.FORGE_HAMMER.get()},
                new Object[] {"copper_wire", new ItemStack(ModItems.COPPER_PLATE.get()), ModItems.WIRE_CUTTER.get()})) {
            var recipe = (CraftingRecipe) manager.getRecipes().stream()
                    .filter(h -> h.id().identifier().getNamespace().equals(CaaC.MOD_ID) && h.id().identifier().getPath().equals(made[0]))
                    .findFirst().orElseThrow().value();
            var tool = new ItemStack((net.minecraft.world.item.Item) made[2]);
            test.assertTrue(tool.getMaxDamage() == 128, made[2] + " lasts 128 uses: " + tool.getMaxDamage());

            var left = worn(test.getLevel(), recipe, (ItemStack) made[1], tool);
            test.assertTrue(left.is((net.minecraft.world.item.Item) made[2]) && left.getDamageValue() == 1, made[0] + ": the tool stays, worn by one: " + left);

            var older = tool.copy();
            older.setDamageValue(126);
            left = worn(test.getLevel(), recipe, (ItemStack) made[1], older);
            test.assertTrue(left.getDamageValue() == 127, made[0] + ": one use left: " + left);

            var last = tool.copy();
            last.setDamageValue(127);
            left = worn(test.getLevel(), recipe, (ItemStack) made[1], last);
            test.assertTrue(left.isEmpty(), made[0] + ": the last use breaks the tool: " + left);
        }
        test.succeed();
    }
}
