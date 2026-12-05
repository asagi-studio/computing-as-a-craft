package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class BasicRouterBlock extends NetworkDeviceBlock {
    private static final MapCodec<BasicRouterBlock> CODEC = simpleCodec(BasicRouterBlock::new);
    public BasicRouterBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<BasicRouterBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BasicRouterBlockEntity(pos, state); }
}
