package com.asagistudio.caac.block.cable.lan;

import com.asagistudio.caac.block.ModBlocks;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

public final class CableConnections extends BlockEntity {
    private int blockedFaces;
    public CableConnections(BlockPos pos, BlockState state) { super(ModBlocks.CABLE_CONNECTIONS.get(), pos, state); }

    private static boolean blocked(BlockGetter level, BlockPos pos, Direction face) {
        return level.getBlockEntity(pos) instanceof CableConnections cable
                && (cable.blockedFaces & (1 << face.get3DDataValue())) != 0;
    }
    public static boolean linked(BlockGetter level, BlockPos pos, Direction face, BlockPos next) {
        return !blocked(level, pos, face) && !blocked(level, next, face.getOpposite());
    }
    public boolean toggleWith(CableConnections neighbor, Direction face) {
        if (level == null || neighbor.level != level || !worldPosition.relative(face).equals(neighbor.worldPosition))
            throw new IllegalArgumentException("Expected adjacent cables");
        boolean enable = !linked(level, worldPosition, face, neighbor.worldPosition);
        setFace(face, enable);
        neighbor.setFace(face.getOpposite(), enable);
        com.asagistudio.caac.network.topology.CableTopology.changed();
        return enable;
    }
    private void setFace(Direction face, boolean enable) {
        int bit = 1 << face.get3DDataValue();
        blockedFaces = enable ? blockedFaces & ~bit : blockedFaces | bit;
        setChanged();
        var state = LanCableBlock.withEnd(getBlockState(), face, enable ? LanCableBlock.End.LINKED : LanCableBlock.End.CUT);
        level.setBlock(worldPosition, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }
    @Override public void onLoad() {
        super.onLoad();
        // Upgrade previously cut ends from the legacy "false" model state on chunk load.
        if (blockedFaces != 0 && level instanceof ServerLevel server)
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }
    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (blockedFaces != 0) out.putInt("blocked_faces", blockedFaces);
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        blockedFaces = in.getIntOr("blocked_faces", 0) & 63;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
