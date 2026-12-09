package com.asagistudio.caac.block.generator;

import com.asagistudio.caac.block.FacingDeviceBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The Simple Generator: burns coal and charcoal, its fire showing at the front, and powers the routers on its cables. */
public final class GeneratorBlock extends FacingDeviceBlock {
    private static final MapCodec<GeneratorBlock> CODEC = simpleCodec(GeneratorBlock::new);
    /** Like a furnace's, the light of its fire. */
    public static final int FIRE_LIGHT = 10;

    public GeneratorBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<GeneratorBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new GeneratorBlockEntity(pos, state); }
}
