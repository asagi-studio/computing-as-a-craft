package com.asagistudio.caac.item.liquid;

import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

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
        var at = place && !takesLiquid(level, player, pos, content(player.getItemInHand(hand)).copy().getFluid())
                ? pos.relative(hit.getDirection()) : pos;
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(at, hit.getDirection(), player.getItemInHand(hand))) return InteractionResult.FAIL;
        // Outside the build height the world takes no block, but placing would still empty the tank.
        if (place && level.isOutsideBuildHeight(at)) return InteractionResult.FAIL;
        // So too onto a source of the same liquid: the world does not change, but the tank would lose a bucket.
        if (place && level.getFluidState(at).isSourceOfType(content(player.getItemInHand(hand)).copy().getFluid())) return InteractionResult.FAIL;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        var tank = ItemAccess.forPlayerInteraction(player, hand).getCapability(Capabilities.Fluid.ITEM);
        // Placing checks that the block really took the liquid (a block of another mod may say it can, yet not), or the tank keeps it.
        var moved = place ? FluidUtil.tryPlaceFluid(tank, player, level, at, true, null) : pickUp(tank, player, level, pos, hit.getDirection());
        // The access may have put a new stack in the hand: hand that on, or the old one would be put back.
        return moved.isEmpty() ? InteractionResult.FAIL : InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
    }

    /**
     * Whether the liquid goes into the clicked block itself rather than beside it: a block the liquid replaces (grass,
     * air), or, as with a bucket, one that holds it (stairs or a slab take water).
     */
    public static boolean takesLiquid(Level level, Player player, net.minecraft.core.BlockPos pos, net.minecraft.world.level.material.Fluid fluid) {
        var state = level.getBlockState(pos);
        return state.canBeReplaced() || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlockContainer container
                && container.canPlaceLiquid(player, level, pos, state, fluid);
    }

    /**
     * Clicked on a block with a liquid tank of its own (a liquid exporter, another mod's tank), the tank draws one
     * bucket from it before the block has its say, so a block that opens a screen on a click does not open it. A block
     * with nothing to give, and a sneaking click (which places), go on as usual.
     */
    @Override public InteractionResult onItemUseFirst(ItemStack stack, net.minecraft.world.item.context.UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        if (player == null || player.isSecondaryUseActive()) return InteractionResult.PASS;
        var block = level.getCapability(Capabilities.Fluid.BLOCK, context.getClickedPos(), context.getClickedFace());
        if (block == null || !holds(block)) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        var tank = ItemAccess.forPlayerInteraction(player, context.getHand()).getCapability(Capabilities.Fluid.ITEM);
        if (tank == null) return InteractionResult.PASS;
        var moved = fromBlock(block, tank, player, level, context.getClickedPos());
        // Nothing fits (the tank is full, or holds another liquid): the click is still the tank's, and does nothing.
        return moved.isEmpty() ? InteractionResult.FAIL : InteractionResult.SUCCESS;
    }
    private static boolean holds(ResourceHandler<FluidResource> block) {
        for (int i = 0; i < block.size(); i++) if (!block.getResource(i).isEmpty() && block.getAmountAsLong(i) > 0) return true;
        return false;
    }

    /**
     * Takes one bucket: from a liquid's source, or else out of the block's liquid handler (a cauldron, another mod's
     * tank), never more than {@link LiquidUnits#SEND_MB} mB however much the block holds.
     */
    public static FluidStack pickUp(ResourceHandler<FluidResource> tank, Player player, Level level, BlockPos pos, Direction side) {
        var source = FluidUtil.tryPickupFluid(tank, player, level, pos, (TransactionContext) null);
        if (!source.isEmpty()) return source;
        var block = level.getCapability(Capabilities.Fluid.BLOCK, pos, side);
        return block == null ? FluidStack.EMPTY : fromBlock(block, tank, player, level, pos);
    }
    /** Moves one bucket, at most, out of a block's liquid tank into the hand-held tank. */
    private static FluidStack fromBlock(ResourceHandler<FluidResource> block, ResourceHandler<FluidResource> tank, Player player,
                                        Level level, BlockPos pos) {
        ResourceStack<FluidResource> moved;
        try (var tx = Transaction.openRoot()) {
            moved = ResourceHandlerUtil.moveFirst(block, tank, liquid -> true, LiquidUnits.SEND_MB, tx);
            if (moved == null || moved.isEmpty()) return FluidStack.EMPTY;
            tx.commit();
        }
        FluidUtil.triggerSoundAndGameEvent(moved.resource(), level, Vec3.atCenterOf(pos), player, true);
        return moved.resource().toStack(moved.amount());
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
