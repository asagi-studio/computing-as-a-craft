package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.block.NetworkDeviceBlock;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A Simple Item Importer or Exporter: a small square plate stuck to the face of the block the player clicked, with a
 * small box standing out of it towards the cables. It moves items with the block it sticks to, through that face;
 * LAN cables join it on its other faces. {@code FACING} points away from that block, as a terminal's does.
 */
public abstract class TransportPlateBlock extends NetworkDeviceBlock {
    /** A 12x12 plate, 2 thick, against the block behind, and an 8x8 box, 4 deep, on its front (facing north). */
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateAll(Shapes.or(
            Block.box(2, 2, 14, 14, 14, 16), Block.box(4, 4, 10, 12, 12, 14)));

    protected TransportPlateBlock(Properties properties) {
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
}
