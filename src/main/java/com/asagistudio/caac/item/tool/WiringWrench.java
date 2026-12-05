package com.asagistudio.caac.item.tool;

import com.asagistudio.caac.block.cable.lan.CableConnections;
import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import com.asagistudio.caac.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WiringWrench extends Item {
    public WiringWrench(Properties properties) { super(properties); }

    // Project onto the clicked face. The face normal would otherwise always win on a full cube.
    private static Direction targetSide(Level level, BlockPos pos, Direction surface, Vec3 hit) {
        Vec3 offset = hit.subtract(pos.getCenter());
        Direction best = null;
        double bestScore = 0;
        for (Direction side : Direction.values()) {
            if (side.getAxis() == surface.getAxis() || !hasCable(level, pos, pos.relative(side))) continue;
            double score = offset.x * side.getStepX() + offset.y * side.getStepY() + offset.z * side.getStepZ();
            if (score > bestScore) {
                best = side;
                bestScore = score;
            }
        }
        if (best != null) return best;
        // A cable viewed end-on may only have a neighbor directly behind it.
        if (hasCable(level, pos, pos.relative(surface))) return surface;
        if (hasCable(level, pos, pos.relative(surface.getOpposite()))) return surface.getOpposite();
        return null;
    }

    /** Whether {@code pos} holds a cable of the same kind as the clicked one: LAN cable and fiber never link. */
    private static boolean hasCable(Level level, BlockPos clicked, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof LanCableBlock
                && level.getBlockState(pos).is(level.getBlockState(clicked).getBlock());
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof CableConnections cable)) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        context.getItemInHand().remove(ModItems.WRENCH_SELECTION.get());
        Direction side = targetSide(level, pos, context.getClickedFace(), context.getClickLocation());
        if (side == null) {
            player.sendOverlayMessage(Component.translatable("caac.wrench.aim"));
            return InteractionResult.SUCCESS;
        }
        BlockPos next = pos.relative(side);
        if (!level.mayInteract(player, next) || !(level.getBlockEntity(next) instanceof CableConnections neighbor))
            return InteractionResult.FAIL;
        boolean joined = cable.toggleWith(neighbor, side);
        player.sendOverlayMessage(Component.translatable(joined ? "caac.wrench.join" : "caac.wrench.cut"));
        return InteractionResult.SUCCESS;
    }
}
