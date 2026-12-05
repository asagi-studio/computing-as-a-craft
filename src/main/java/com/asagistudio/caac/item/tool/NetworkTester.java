package com.asagistudio.caac.item.tool;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.cable.lan.CableConnections;
import com.asagistudio.caac.menu.DiagnosticsMenu;
import com.asagistudio.caac.network.diagnostics.Diagnostics;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Right-click a cable to inspect its LAN, or a CaaC device to inspect each of its NICs. Changes nothing. */
public final class NetworkTester extends Item {
    public NetworkTester(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var target = context.getLevel().getBlockEntity(context.getClickedPos());
        if (!(target instanceof CableConnections) && !(target instanceof NetworkDeviceEntity)) return InteractionResult.PASS;
        if (context.getPlayer() instanceof ServerPlayer player) inspect(player, target);
        return InteractionResult.SUCCESS;
    }

    /** Opens a fresh report about a cable's LAN or a device's NICs. */
    public static void inspect(ServerPlayer player, BlockEntity target) {
        if (target.isRemoved()) return;
        if (target instanceof NetworkDeviceEntity device) {
            DiagnosticsMenu.open(player, target, device.getBlockState().getBlock().getName(),
                    Optional.of(Diagnostics.device(device)), Optional.empty(), viewer -> inspect(viewer, target));
        } else {
            var pos = target.getBlockPos();
            DiagnosticsMenu.open(player, target, Component.translatable("caac.diag.lan_title", pos.getX(), pos.getY(), pos.getZ()),
                    Optional.empty(), Optional.of(Diagnostics.lan(CableNetwork.scan(target.getLevel(), pos))), viewer -> inspect(viewer, target));
        }
    }
}
