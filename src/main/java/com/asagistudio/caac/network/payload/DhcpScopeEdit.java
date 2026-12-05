package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** A change to the DHCP scope shown in an open {@link DhcpMenu}. {@code address} is used only by {@code TOGGLE}. */
public record DhcpScopeEdit(int menu, DhcpMenu.Edit edit, int address) implements CustomPacketPayload {
    static final Type<DhcpScopeEdit> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "dhcp_scope"));
    static final StreamCodec<RegistryFriendlyByteBuf, DhcpScopeEdit> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeEnum(value.edit);
        buf.writeInt(value.address);
    }, buf -> new DhcpScopeEdit(buf.readVarInt(), buf.readEnum(DhcpMenu.Edit.class), buf.readInt()));
    @Override public Type<DhcpScopeEdit> type() { return TYPE; }

    public void apply(ServerPlayer player) {
        if (!player.isSpectator() && player.containerMenu instanceof DhcpMenu dhcp && dhcp.containerId == menu
                && dhcp.stillValid(player)) {
            dhcp.edit(edit, new Ipv4Address(address));
        }
    }
}
