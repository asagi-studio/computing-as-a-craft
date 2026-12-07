package com.asagistudio.caac.block.transport.liquid;

import com.asagistudio.caac.block.transport.TransportPlateBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Simple Liquid Exporter: turns the data it receives back into liquid and pours it into the block it sticks to. */
public final class LiquidExporterBlock extends TransportPlateBlock {
    private static final MapCodec<LiquidExporterBlock> CODEC = simpleCodec(LiquidExporterBlock::new);
    public LiquidExporterBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<LiquidExporterBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new LiquidExporterBlockEntity(pos, state); }
}
