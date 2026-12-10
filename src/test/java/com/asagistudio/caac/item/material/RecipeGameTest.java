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
        if (recipe instanceof ToolConsumingRecipe consuming) recipe = consuming.shaped();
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

    /** The Hand Press and the Hand Wire Drawer take a Forge Hammer and a Wire Cutter, and use them up: nothing stays in the grid. */
    public static void handMachinesUseTheirToolsUp(GameTestHelper test) {
        var manager = test.getLevel().getServer().getRecipeManager();
        for (var made : List.of(new Object[] {"hand_press", ModItems.FORGE_HAMMER.get(), com.asagistudio.caac.block.ModBlocks.HAND_PRESS.get()},
                new Object[] {"hand_wire_drawer", ModItems.WIRE_CUTTER.get(), com.asagistudio.caac.block.ModBlocks.HAND_WIRE_DRAWER.get()})) {
            var recipe = (CraftingRecipe) manager.getRecipes().stream()
                    .filter(h -> h.id().identifier().getNamespace().equals(CaaC.MOD_ID) && h.id().identifier().getPath().equals(made[0]))
                    .findFirst().orElseThrow().value();
            var stick = new ItemStack(Items.STICK);
            var cobble = new ItemStack(Items.COBBLESTONE);
            var tool = new ItemStack((net.minecraft.world.item.Item) made[1]);
            var input = CraftingInput.of(3, 3, List.of(ItemStack.EMPTY, stick, ItemStack.EMPTY, cobble, tool, cobble.copy(), cobble.copy(), cobble.copy(), cobble.copy()));
            test.assertTrue(recipe.matches(input, test.getLevel()), made[0] + " takes a stick, its tool and five cobblestone");
            test.assertTrue(recipe.assemble(input).is(((net.minecraft.world.level.block.Block) made[2]).asItem()), made[0] + " makes its machine");
            test.assertTrue(recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), made[0] + ": the tool is used up");
        }
        test.succeed();
    }

    /** The CaaC tab in the creative inventory holds every CaaC block and item (the filter's liquid sample aside). */
    public static void creativeTabHoldsEverything(GameTestHelper test) {
        var level = test.getLevel();
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        var tab = ModItems.TAB.get();
        int checked = 0;
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(CaaC.MOD_ID) || item == ModItems.LIQUID_SAMPLE.get()) continue;
            test.assertTrue(tab.contains(new ItemStack(item)), id + " is in the CaaC tab");
            checked++;
        }
        test.assertTrue(checked >= 50, "CaaC's items are all checked: " + checked);
        test.assertTrue(tab.contains(new ItemStack(com.asagistudio.caac.block.ModBlocks.HAND_PRESS.get())), "the Hand Press is there");
        test.assertFalse(tab.contains(new ItemStack(ModItems.LIQUID_SAMPLE.get())), "the filter's liquid sample is not");
        // The devices first, the Forge Hammer and the Wire Cutter last.
        var shown = new ArrayList<>(tab.getDisplayItems());
        test.assertTrue(shown.getFirst().is(com.asagistudio.caac.block.ModBlocks.PC.get().asItem()), "the PC comes first: " + shown.getFirst());
        test.assertTrue(shown.get(shown.size() - 2).is(ModItems.FORGE_HAMMER.get()) && shown.getLast().is(ModItems.WIRE_CUTTER.get()),
                "the Forge Hammer and the Wire Cutter come last");
        // In between: the devices (the tank among them), the cards, the wrench and tester, then the materials.
        java.util.function.Function<net.minecraft.world.item.Item, Integer> at = item -> {
            for (int i = 0; i < shown.size(); i++) if (shown.get(i).is(item)) return i;
            return -1;
        };
        // Every item in its group, the groups one after another.
        int last = 0;
        for (var stack : shown) {
            var path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            int group = stack.getItem() instanceof net.minecraft.world.item.BlockItem ? 0
                    : path.endsWith("_card") && !path.equals("blank_card") ? 1
                    : List.of("wiring_wrench", "network_tester").contains(path) ? 2
                    : List.of("forge_hammer", "wire_cutter").contains(path) ? 4 : 3;
            test.assertTrue(group >= last, path + " is out of its group's place");
            last = group;
        }
        test.assertTrue(at.apply(com.asagistudio.caac.block.ModBlocks.HAND_WIRE_DRAWER.get().asItem()) < at.apply(ModItems.CARD.get())
                && at.apply(ModItems.LIQUID_TANK.get()) < at.apply(ModItems.CARD.get()) && at.apply(ModItems.LIQUID_STORAGE_CARD.get()) < at.apply(ModItems.WRENCH.get())
                && at.apply(ModItems.TESTER.get()) < at.apply(ModItems.IRON_PLATE.get())
                && at.apply(ModItems.BASIC_CIRCUIT_BOARD.get()) < at.apply(ModItems.FORGE_HAMMER.get()), "devices, cards, tools, materials, in that order");
        test.succeed();
    }
}
