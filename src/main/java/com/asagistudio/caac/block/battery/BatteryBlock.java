package com.asagistudio.caac.block.battery;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * The Simple Battery: stores what generators have to spare and gives it to routers when their generators fall short.
 * It is never on or off; the lamps on its sides show how much it holds, one per quarter.
 */
public final class BatteryBlock extends NetworkDeviceBlock {
    private static final MapCodec<BatteryBlock> CODEC = simpleCodec(BatteryBlock::new);
    /** How many of the four lamps on its sides are lit. */
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 4);

    public BatteryBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CHARGE, 0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CHARGE);
    }
    /**
     * Broken by a player who gets no drops (in creative), a battery that holds power still drops itself with that power,
     * as a shulker box with things in it does.
     */
    @Override public BlockState playerWillDestroy(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!level.isClientSide() && player.preventsBlockDrops() && level.getBlockEntity(pos) instanceof BatteryBlockEntity battery && battery.core().stored() > 0) {
            var stack = new net.minecraft.world.item.ItemStack(this);
            stack.applyComponents(battery.collectComponents());
            var item = new net.minecraft.world.entity.item.ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
    @Override protected MapCodec<BatteryBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BatteryBlockEntity(pos, state); }
}
