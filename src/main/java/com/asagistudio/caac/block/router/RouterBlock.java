package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class RouterBlock extends NetworkDeviceBlock {
    private static final MapCodec<RouterBlock> CODEC = simpleCodec(RouterBlock::new);
    public RouterBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<RouterBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new RouterBlockEntity(pos, state); }
}
