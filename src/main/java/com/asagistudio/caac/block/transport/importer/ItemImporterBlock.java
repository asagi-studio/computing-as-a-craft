package com.asagistudio.caac.block.transport.importer;

import com.asagistudio.caac.block.transport.TransportPlateBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Simple Item Importer: takes items out of the block it sticks to and sends them as data to an address and port. */
public final class ItemImporterBlock extends TransportPlateBlock {
    private static final MapCodec<ItemImporterBlock> CODEC = simpleCodec(ItemImporterBlock::new);
    public ItemImporterBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<ItemImporterBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ItemImporterBlockEntity(pos, state); }
}
