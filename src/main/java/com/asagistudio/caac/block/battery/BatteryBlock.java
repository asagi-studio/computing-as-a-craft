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
    @Override protected MapCodec<BatteryBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BatteryBlockEntity(pos, state); }
}
