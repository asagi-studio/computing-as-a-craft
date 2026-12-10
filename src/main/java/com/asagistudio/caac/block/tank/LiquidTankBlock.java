package com.asagistudio.caac.block.tank;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;

/**
 * The Simple Liquid Tank's block: a case of iron plate with glass sides, through which the liquid's height shows (its
 * block entity's renderer draws the liquid). Right-clicked with a bucket, or another container of liquid, it pours in
 * or draws out one bucket; with an empty hand, it tells how much it holds. Any other item in hand is used as usual
 * (a block in hand is placed against it).
 */
public final class LiquidTankBlock extends BaseEntityBlock {
    private static final MapCodec<LiquidTankBlock> CODEC = simpleCodec(LiquidTankBlock::new);

    public LiquidTankBlock(Properties properties) { super(properties); }

    @Override protected MapCodec<LiquidTankBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new LiquidTankBlockEntity(pos, state); }

    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                    InteractionHand hand, BlockHitResult hit) {
        // An empty main hand tells the amount, unless the off hand holds something: then the off hand has its turn.
        if (stack.isEmpty()) return hand == InteractionHand.MAIN_HAND && !player.getOffhandItem().isEmpty()
                ? InteractionResult.PASS : InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!(level.getBlockEntity(pos) instanceof LiquidTankBlockEntity tank)) return InteractionResult.PASS;
        // Only a container of liquid (a bucket, another mod's tank) works the tank; anything else is used as usual.
        if (ItemAccess.forStack(stack.copyWithCount(1)).getCapability(Capabilities.Fluid.ITEM) == null) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        // One at a time from a stack of buckets: the filled one goes to the inventory, the rest stay in hand.
        var container = ItemAccess.forPlayerInteraction(player, hand).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (container == null) return InteractionResult.PASS;
        // Nothing moves (the tank is full, holds another liquid, or the bucket is empty and so is the tank): it says what it holds.
        if (tank.bucket(container, player).isEmpty() && player instanceof ServerPlayer server) server.sendOverlayMessage(tank.amountText());
        return InteractionResult.SUCCESS;
    }
    /** With an empty hand, how much it holds: "Water: 21,500 / 64,000 mB". */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof LiquidTankBlockEntity tank) server.sendOverlayMessage(tank.amountText());
        return InteractionResult.SUCCESS;
    }

    /**
     * Broken by a player who gets no drops (in creative), a tank that holds liquid still drops itself with that liquid,
     * as a shulker box with things in it does.
     */
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.preventsBlockDrops() && level.getBlockEntity(pos) instanceof LiquidTankBlockEntity tank && tank.amount() > 0) {
            var stack = new ItemStack(this);
            stack.applyComponents(tank.collectComponents());
            var item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
