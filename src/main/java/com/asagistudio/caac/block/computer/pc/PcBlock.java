package com.asagistudio.caac.block.computer.pc;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class PcBlock extends NetworkDeviceBlock {
    private static final MapCodec<PcBlock> CODEC = simpleCodec(PcBlock::new);
    public PcBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<PcBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PcBlockEntity(pos, state); }
}
