package com.asagistudio.caac.block.battery;

import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.power.SimpleBatteryCore;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

/**
 * A Simple Battery as an item. Breaking a battery keeps its power in the item, and placing it gives the power back.
 * A bar like durability shows how full it is, and the tooltip tells "312,400 / 400,000 FE".
 */
public final class BatteryItem extends BlockItem {
    private static final int BAR_COLOR = 0x3FA34A;

    public BatteryItem(Block block, Properties properties) { super(block, properties); }

    /** The power {@code stack} holds, in FE. */
    public static int stored(ItemStack stack) { return stack.getOrDefault(ModItems.STORED_ENERGY.get(), 0); }

    @Override public boolean isBarVisible(ItemStack stack) { return stored(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return SimpleBatteryCore.barWidth(stored(stack), PowerSettings.BATTERY_CAPACITY, 13); }
    @Override public int getBarColor(ItemStack stack) { return BAR_COLOR; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("caac.battery.item_stored", String.format(Locale.US, "%,d", stored(stack)),
                String.format(Locale.US, "%,d", PowerSettings.BATTERY_CAPACITY)).withStyle(ChatFormatting.GRAY));
    }
}
