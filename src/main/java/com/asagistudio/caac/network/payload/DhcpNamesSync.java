package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.naming.NameTable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * The names a DHCP server holds, sent to an open {@link DhcpMenu} after a name was set or cleared there, with the
 * address and name this player sent and why they were refused, when they were. The screen then shows the server's
 * names, not its own guess, and the refusal only while that address is selected and its field still holds that name.
 */
public record DhcpNamesSync(int menu, NameTable names, Optional<DhcpMenu.Refused> refusal) implements CustomPacketPayload {
    static final Type<DhcpNamesSync> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "dhcp_names"));
    private static final int MAX_ERROR = 64, MAX_ARGS = 4, MAX_ARG = 64, MAX_TYPED = DhcpNameEdit.MAX_TYPED;
    static final StreamCodec<RegistryFriendlyByteBuf, DhcpNamesSync> CODEC = StreamCodec.of(DhcpNamesSync::write, DhcpNamesSync::read);
    @Override public Type<DhcpNamesSync> type() { return TYPE; }

    static void write(FriendlyByteBuf buf, DhcpNamesSync value) {
        buf.writeVarInt(value.menu);
        DhcpMenu.writeNames(buf, value.names);
        buf.writeBoolean(value.refusal.isPresent());
        value.refusal.ifPresent(refused -> {
            buf.writeInt(refused.address().bits());
            buf.writeUtf(refused.typed(), MAX_TYPED);
            var refusal = refused.refusal();
            buf.writeUtf(refusal.error(), MAX_ERROR);
            buf.writeVarInt(refusal.args().size());
            for (var arg : refusal.args()) buf.writeUtf(arg, MAX_ARG);
        });
    }
    static DhcpNamesSync read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        var names = DhcpMenu.readNames(buf);
        Optional<DhcpMenu.Refused> refusal = Optional.empty();
        if (buf.readBoolean()) {
            var address = new com.asagistudio.caac.network.address.Ipv4Address(buf.readInt());
            var typed = buf.readUtf(MAX_TYPED);
            var error = buf.readUtf(MAX_ERROR);
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_ARGS) throw new io.netty.handler.codec.DecoderException("Too many arguments: " + count);
            var args = new ArrayList<String>();
            for (int i = 0; i < count; i++) args.add(buf.readUtf(MAX_ARG));
            refusal = Optional.of(new DhcpMenu.Refused(address, typed, new DhcpMenu.Refusal(error, List.copyOf(args))));
        }
        return new DhcpNamesSync(menu, names, refusal);
    }

    /** On the client: hands the names to the DHCP screen still open as {@link #menu}. */
    public void apply(Player player) {
        if (player.containerMenu instanceof DhcpMenu dhcp && dhcp.containerId == menu) dhcp.synced(names, refusal);
    }
}
