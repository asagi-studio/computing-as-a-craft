package com.asagistudio.caac.item.material;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.Nullable;

/**
 * A crafting tool (the Forge Hammer, the Wire Cutter): used in a recipe, it stays in the grid one use more worn, and
 * breaks when it is worn out. Two of them never combine in the grid into one repaired tool: the grid would hand both
 * back as well, one tool more than went in.
 */
public final class CraftingTool extends Item {
    public CraftingTool(Properties properties) { super(properties); }

    /** The tool after one more use, or nothing when that use wears it out. */
    @Override public @Nullable ItemStackTemplate getCraftingRemainder(ItemInstance instance) {
        int damage = instance.getOrDefault(DataComponents.DAMAGE, 0) + 1;
        if (damage >= instance.getOrDefault(DataComponents.MAX_DAMAGE, 0)) return null;
        ItemStack worn = instance instanceof ItemStack stack ? stack.copyWithCount(1) : ((ItemStackTemplate) instance).withCount(1).create();
        worn.setDamageValue(damage);
        return ItemStackTemplate.fromNonEmptyStack(worn);
    }
}
