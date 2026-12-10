package com.asagistudio.caac.block.tank;

import com.asagistudio.caac.item.ModItems;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * A Simple Liquid Tank as an item. It is only for placing: it is no container in hand (buckets fill and empty the
 * placed tank). Breaking a tank keeps its liquid in the item, shown by a bar like durability and the tooltip
 * "Water: 21,500 / 64,000 mB", and placing it gives the liquid back.
 */
public final class LiquidTankItem extends BlockItem {
    private static final int BAR_COLOR = 0x4F8FD0;

    public LiquidTankItem(Block block, Properties properties) { super(block, properties); }

    public static SimpleFluidContent content(ItemStack stack) { return stack.getOrDefault(ModItems.LIQUID.get(), SimpleFluidContent.EMPTY); }

    @Override public boolean isBarVisible(ItemStack stack) { return !content(stack).isEmpty(); }
    @Override public int getBarWidth(ItemStack stack) { return TankGauge.bar(content(stack).getAmount(), LiquidTankBlockEntity.CAPACITY_MB, 13); }
    @Override public int getBarColor(ItemStack stack) { return BAR_COLOR; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        var held = content(stack).copy();
        builder.accept(LiquidTankBlockEntity.amountText(held.isEmpty() ? FluidResource.EMPTY : FluidResource.of(held), held.getAmount())
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("caac.liquid.tank_use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
