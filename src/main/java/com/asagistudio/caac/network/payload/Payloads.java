package com.asagistudio.caac.network.payload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Registers the requests of CaaC's device screens, and what the server sends back to them. */
public final class Payloads {
    private Payloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        // 12: the Simple Storage and Simple Liquid Storage counted by kind: what they hold, and clicks on their grid.
        // 11: the screens of the Simple FA machines.
        // 10: the slots of a Simple Liquid Storage, sent to its screen.
        // 9: names in DHCP (and the names the server sends back to its screens), and fields that take them. A client of another version is turned away when it connects.
        var registrar = event.registrar("12");
        registrar.playToServer(MachineAction.TYPE, MachineAction.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToServer(ConfigAction.TYPE, ConfigAction.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToServer(DhcpScopeEdit.TYPE, DhcpScopeEdit.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToServer(AppEdit.TYPE, AppEdit.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToServer(DhcpNameEdit.TYPE, DhcpNameEdit.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToClient(SavedDestination.TYPE, SavedDestination.CODEC, (packet, context) -> packet.apply(context.player()));
        registrar.playToClient(DhcpNamesSync.TYPE, DhcpNamesSync.CODEC, (packet, context) -> packet.apply(context.player()));
        registrar.playToClient(LiquidStorageSync.TYPE, LiquidStorageSync.CODEC, (packet, context) -> packet.apply(context.player()));
        registrar.playToClient(StorageSync.TYPE, StorageSync.CODEC, (packet, context) -> packet.apply(context.player()));
        registrar.playToServer(StorageClick.TYPE, StorageClick.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
        registrar.playToServer(RouteEdit.TYPE, RouteEdit.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
    }
}
