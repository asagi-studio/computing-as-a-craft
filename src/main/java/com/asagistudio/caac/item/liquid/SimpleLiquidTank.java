package com.asagistudio.caac.item.liquid;

import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

/**
 * The Simple Liquid Tank: a hand-held tank of one kind of liquid, up to {@link #CAPACITY_MB} mB (64 buckets). Using it
 * on a liquid's source takes one bucket; sneaking, it places one bucket. Clicking a slot of a Simple Liquid Storage
 * pours in or draws out as much as fits. Its liquid is an item fluid capability, so other mods' machines can fill and
 * empty it. A bar like durability shows how full it is.
 */
public final class SimpleLiquidTank extends Item {
    public static final int CAPACITY_MB = 64_000;
    private static final int BAR_COLOR = 0x4F8FD0;

    public SimpleLiquidTank(Properties properties) { super(properties); }

    public static SimpleFluidContent content(ItemStack stack) { return stack.getOrDefault(ModItems.LIQUID.get(), SimpleFluidContent.EMPTY); }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        boolean place = player.isSecondaryUseActive();
        var hit = getPlayerPOVHitResult(level, player, place ? ClipContext.Fluid.NONE : ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) return InteractionResult.PASS;
        var pos = hit.getBlockPos();
        var at = place && !level.getBlockState(pos).canBeReplaced() ? pos.relative(hit.getDirection()) : pos;
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(at, hit.getDirection(), player.getItemInHand(hand))) return InteractionResult.FAIL;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        var tank = ItemAccess.forPlayerInteraction(player, hand).getCapability(Capabilities.Fluid.ITEM);
        var moved = place ? FluidUtil.tryPlaceFluid(tank, player, level, at, false, null)
                : FluidUtil.tryPickupFluid(tank, player, level, pos, hit.getDirection(), null);
        // The access may have put a new stack in the hand: hand that on, or the old one would be put back.
        return moved.isEmpty() ? InteractionResult.FAIL : InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
    }

    @Override public boolean isBarVisible(ItemStack stack) { return !content(stack).isEmpty(); }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13F * content(stack).getAmount() / CAPACITY_MB); }
    @Override public int getBarColor(ItemStack stack) { return BAR_COLOR; }

    /** "Water 21,500 / 64,000 mB", or "Empty 0 / 64,000 mB". */
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        var held = content(stack);
        var name = held.isEmpty() ? Component.translatable("caac.liquid.empty") : held.copy().getHoverName();
        builder.accept(Component.translatable("caac.liquid.tank_amount", name, LiquidUnits.milli(held.getAmount()),
                LiquidUnits.milli(CAPACITY_MB)).withStyle(net.minecraft.ChatFormatting.GRAY));
        builder.accept(Component.translatable("caac.liquid.tank_use").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
