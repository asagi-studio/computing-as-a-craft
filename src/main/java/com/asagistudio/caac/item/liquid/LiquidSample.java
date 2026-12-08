package com.asagistudio.caac.item.liquid;

import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.transfer.Datum;
import com.asagistudio.caac.network.transfer.SampleRule;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * What a filter or route slot shows for a liquid: a ghost item that only names a kind of liquid. Placing a container
 * of liquid (a bucket, another mod's tank, a Simple Liquid Tank) in a filter slot turns it into this sample of its
 * liquid; placing it with Shift keeps the container itself, as an item. Never handed to the player.
 */
public final class LiquidSample extends Item {
    public LiquidSample(Properties properties) { super(properties); }

    /** A sample of {@code liquid}. */
    public static ItemStack of(FluidResource liquid) {
        var stack = new ItemStack(ModItems.LIQUID_SAMPLE.get());
        stack.set(ModItems.LIQUID.get(), SimpleFluidContent.copyOf(liquid.toStack(1_000)));
        return stack;
    }
    /** The liquid a sample names; empty for any other stack. */
    public static Optional<FluidResource> liquid(ItemStack stack) {
        if (!stack.is(ModItems.LIQUID_SAMPLE.get())) return Optional.empty();
        var content = stack.getOrDefault(ModItems.LIQUID.get(), SimpleFluidContent.EMPTY);
        return content.isEmpty() ? Optional.empty() : Optional.of(FluidResource.of(content.copy()));
    }
    /** The liquid a container holds, as the filter would read it; empty for a stack without liquid. */
    public static Optional<FluidResource> contained(ItemStack stack) {
        var held = FluidUtil.getFirstStackContained(stack);
        return held.isEmpty() ? Optional.empty() : Optional.of(FluidResource.of(held));
    }
    /** What a ghost slot shows after a click with {@code carried}: nothing, the item itself, or a sample of its liquid. */
    public static ItemStack ghost(ItemStack carried, boolean shift) {
        var liquid = carried.isEmpty() ? Optional.<FluidResource>empty() : contained(carried);
        return switch (SampleRule.choose(carried.isEmpty(), liquid.isPresent(), shift)) {
            case CLEAR -> ItemStack.EMPTY;
            case LIQUID -> of(liquid.get());
            case ITEM -> carried.copyWithCount(1);
        };
    }
    /** The kind a ghost slot names: a liquid for a sample, the item otherwise; empty for an empty slot. */
    public static Optional<Datum> datum(ItemStack ghost) {
        if (ghost.isEmpty()) return Optional.empty();
        return Optional.of(liquid(ghost).map(Datum::of).orElseGet(() -> Datum.of(ItemResource.of(ghost))));
    }

    /** A sample is called by its liquid: "Water". */
    @Override public Component getName(ItemStack stack) {
        return liquid(stack).map(FluidResource::getHoverName).orElseGet(() -> super.getName(stack));
    }
}
