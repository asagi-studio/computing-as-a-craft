package com.asagistudio.caac.block.terminal;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.*;

public final class TerminalBlock extends NetworkDeviceBlock {
    private static final MapCodec<TerminalBlock> CODEC = simpleCodec(TerminalBlock::new);
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateAll(Block.box(0, 0, 13, 16, 16, 16));

    public TerminalBlock(Properties properties) {
        super(properties);
        registerDefaultState(com.asagistudio.caac.block.CableSides.none(defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH)));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BlockStateProperties.FACING);
        com.asagistudio.caac.block.CableSides.add(builder);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return com.asagistudio.caac.block.CableSides.all(defaultBlockState().setValue(BlockStateProperties.FACING, context.getClickedFace()),
                context.getLevel(), context.getClickedPos());
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(BlockStateProperties.FACING));
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return com.asagistudio.caac.block.CableSides.rotate(state,
                state.setValue(BlockStateProperties.FACING, rotation.rotate(state.getValue(BlockStateProperties.FACING))), rotation);
    }
    /** A cable plugged in or pulled out beside it: the model draws the cable on up to the device, or stops drawing it. */
    @Override protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level,
            net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos pos, Direction face, BlockPos neighbor, BlockState other,
            net.minecraft.util.RandomSource random) {
        return com.asagistudio.caac.block.CableSides.side(super.updateShape(state, level, ticks, pos, face, neighbor, other, random), face, other);
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return com.asagistudio.caac.block.CableSides.mirror(state,
                state.setValue(BlockStateProperties.FACING, mirror.mirror(state.getValue(BlockStateProperties.FACING))), mirror);
    }
    @Override protected MapCodec<TerminalBlock> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TerminalBlockEntity(pos, state); }
}
