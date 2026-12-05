package com.asagistudio.caac.block.transport.exporter;

import com.asagistudio.caac.block.transport.TransportPlateBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Simple Item Exporter: turns the data it receives back into items and puts them into the block it sticks to. */
public final class ItemExporterBlock extends TransportPlateBlock {
    private static final MapCodec<ItemExporterBlock> CODEC = simpleCodec(ItemExporterBlock::new);
    public ItemExporterBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<ItemExporterBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ItemExporterBlockEntity(pos, state); }
}
