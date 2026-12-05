package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.HostName;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Names an address on the DHCP screen of an open {@link DhcpMenu}; an empty label clears its name. */
public record DhcpNameEdit(int menu, int address, String label) implements CustomPacketPayload {
    static final Type<DhcpNameEdit> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "dhcp_name"));
    /** Longer than a label may be, so a too-long one arrives and is refused with a reason. */
    private static final int MAX_TYPED = HostName.MAX_LABEL * 2;
    static final StreamCodec<RegistryFriendlyByteBuf, DhcpNameEdit> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeInt(value.address);
        buf.writeUtf(value.label, MAX_TYPED);
    }, buf -> new DhcpNameEdit(buf.readVarInt(), buf.readInt(), buf.readUtf(MAX_TYPED)));
    @Override public Type<DhcpNameEdit> type() { return TYPE; }

    public void apply(ServerPlayer player) {
        if (!player.isSpectator() && player.containerMenu instanceof DhcpMenu dhcp && dhcp.containerId == menu
                && dhcp.stillValid(player)) {
            dhcp.name(player, new Ipv4Address(address), label);
        }
    }
}
