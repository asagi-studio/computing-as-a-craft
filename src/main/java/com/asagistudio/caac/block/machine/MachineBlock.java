package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.block.FacingDeviceBlock;
import com.mojang.serialization.MapCodec;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A Simple FA machine's block: a box with its front to the player who placed it, lit while its LAN has power. */
public final class MachineBlock extends FacingDeviceBlock {
    private final BiFunction<BlockPos, BlockState, ? extends MachineBlockEntity> entity;
    private final MapCodec<MachineBlock> codec;

    public MachineBlock(Properties properties, BiFunction<BlockPos, BlockState, ? extends MachineBlockEntity> entity) {
        super(properties);
        this.entity = entity;
        this.codec = simpleCodec(p -> new MachineBlock(p, entity));
    }
    @Override protected MapCodec<MachineBlock> codec() { return codec; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return entity.apply(pos, state); }
}
