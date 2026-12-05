package com.asagistudio.caac.network.payload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Registers the client-to-server requests of CaaC's device screens. */
public final class Payloads {
    private Payloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        // 9: names in DHCP, and fields that take them. A client of another version is turned away when it connects.
        var registrar = event.registrar("9");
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
        registrar.playToServer(RouteEdit.TYPE, RouteEdit.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
    }
}
