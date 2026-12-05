package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.RoutesMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Adds a static route, or removes the route for a destination, in an open {@link RoutesMenu}. */
public record RouteEdit(int menu, boolean add, String destination, String nextHop) implements CustomPacketPayload {
    static final Type<RouteEdit> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "route_edit"));
    static final StreamCodec<RegistryFriendlyByteBuf, RouteEdit> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeBoolean(value.add);
        buf.writeUtf(value.destination, 18);
        buf.writeUtf(value.nextHop, 15);
    }, buf -> new RouteEdit(buf.readVarInt(), buf.readBoolean(), buf.readUtf(18), buf.readUtf(15)));
    @Override public Type<RouteEdit> type() { return TYPE; }

    public void apply(ServerPlayer player) {
        if (!player.isSpectator() && player.containerMenu instanceof RoutesMenu routes && routes.containerId == menu
                && routes.stillValid(player)) {
            routes.edit(player, add, destination, nextHop);
        }
    }
}
