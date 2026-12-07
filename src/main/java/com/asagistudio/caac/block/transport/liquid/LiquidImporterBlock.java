package com.asagistudio.caac.block.transport.liquid;

import com.asagistudio.caac.block.transport.TransportPlateBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Simple Liquid Importer: takes liquid out of the block it sticks to and sends it as data to an address and port. */
public final class LiquidImporterBlock extends TransportPlateBlock {
    private static final MapCodec<LiquidImporterBlock> CODEC = simpleCodec(LiquidImporterBlock::new);
    public LiquidImporterBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<LiquidImporterBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new LiquidImporterBlockEntity(pos, state); }
}
