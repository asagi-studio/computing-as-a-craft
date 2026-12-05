package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.AppMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** A field set on an open application screen ({@link AppMenu}): "from", "to", "faster", "source", "route0"... */
public record AppEdit(int menu, String action, String ip, int port) implements CustomPacketPayload {
    static final Type<AppEdit> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "app_edit"));
    static final StreamCodec<RegistryFriendlyByteBuf, AppEdit> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeUtf(value.action, 8);
        buf.writeUtf(value.ip, AppMenu.FIELD_MAX);
        buf.writeVarInt(value.port);
    }, buf -> new AppEdit(buf.readVarInt(), buf.readUtf(8), buf.readUtf(AppMenu.FIELD_MAX), buf.readVarInt()));
    @Override public Type<AppEdit> type() { return TYPE; }

    public void apply(ServerPlayer player) {
        if (!player.isSpectator() && player.containerMenu instanceof AppMenu app && app.containerId == menu && app.stillValid(player)) {
            app.edit(player, action, ip, port);
        }
    }
}
