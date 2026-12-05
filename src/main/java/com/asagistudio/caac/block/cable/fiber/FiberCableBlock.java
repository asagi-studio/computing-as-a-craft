package com.asagistudio.caac.block.cable.fiber;

import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import com.asagistudio.caac.block.router.BasicRouterBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fiber optic cable: links Basic Routers to each other. It plugs into Basic Routers only, so PCs, terminals and
 * Simple Routers stay on LAN cables, and every network of fiber is a router-to-router link.
 */
public final class FiberCableBlock extends LanCableBlock {
    private static final MapCodec<FiberCableBlock> CODEC = simpleCodec(FiberCableBlock::new);
    public FiberCableBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<FiberCableBlock> codec() { return CODEC; }
    @Override protected boolean attaches(BlockState neighbor) { return neighbor.getBlock() instanceof BasicRouterBlock; }
}
