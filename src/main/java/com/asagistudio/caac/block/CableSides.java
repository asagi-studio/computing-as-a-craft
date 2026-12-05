package com.asagistudio.caac.block;

import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Which faces of a small device (a terminal, an item importer or exporter) have a LAN cable plugged in, so its model can
 * draw the cable on up to the device: such a device is smaller than its block, and a cable only reaches the block's
 * edge. A face counts when the cable there plugs into this device, as the cable itself decides
 * ({@link LanCableBlock#attaches}). Only the look depends on it; the network reads the cables.
 */
public final class CableSides {
    public static final Map<Direction, BooleanProperty> SIDES = new EnumMap<>(Direction.class);
    static {
        for (Direction face : Direction.values()) SIDES.put(face, BooleanProperty.create("cable_" + face.getSerializedName()));
    }
    private CableSides() {}

    public static void add(StateDefinition.Builder<Block, BlockState> builder) { SIDES.values().forEach(builder::add); }
    public static BlockState none(BlockState state) {
        for (var side : SIDES.values()) state = state.setValue(side, false);
        return state;
    }
    /** {@code state} with every face looked at again. */
    public static BlockState all(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction face : Direction.values()) state = side(state, face, level.getBlockState(pos.relative(face)));
        return state;
    }
    /** {@code state} with {@code face} set from the block beside it. */
    public static BlockState side(BlockState state, Direction face, BlockState neighbor) {
        boolean cabled = neighbor.getBlock() instanceof LanCableBlock cable && cable.attaches(state);
        return state.setValue(SIDES.get(face), cabled);
    }
    /**
     * {@code state} with the faces whose neighbours are loaded looked at again: for a block saved before the faces
     * were kept, which loads with none, or one whose neighbours changed while it was unloaded.
     */
    public static BlockState loaded(BlockState state, LevelReader level, BlockPos pos) {
        if (!state.hasProperty(SIDES.get(Direction.NORTH))) return state;
        for (Direction face : Direction.values()) {
            var next = pos.relative(face);
            if (level.hasChunkAt(next)) state = side(state, face, level.getBlockState(next));
        }
        return state;
    }
    /** The faces reflected with the block: each face's cable moves to the face the mirror sends it to. */
    public static BlockState mirror(BlockState original, BlockState mirrored, Mirror mirror) {
        for (Direction face : Direction.values())
            mirrored = mirrored.setValue(SIDES.get(mirror.mirror(face)), original.getValue(SIDES.get(face)));
        return mirrored;
    }
    /** The faces turned with the block. */
    public static BlockState rotate(BlockState original, BlockState rotated, Rotation rotation) {
        for (Direction face : Direction.values())
            rotated = rotated.setValue(SIDES.get(rotation.rotate(face)), original.getValue(SIDES.get(face)));
        return rotated;
    }
}
