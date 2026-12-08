package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.MachineMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.Destination;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * A request from a Simple FA machine's screen: set its address ("set"), take one from DHCP ("auto"), or set where a
 * port's results go ("send", with the port in {@code port}) or clear it ("clear").
 */
public record MachineAction(int menu, String action, int port, String text, int appPort) implements CustomPacketPayload {
    static final Type<MachineAction> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "machine"));
    static final StreamCodec<RegistryFriendlyByteBuf, MachineAction> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeUtf(value.action, 7);
        buf.writeVarInt(value.port);
        buf.writeUtf(value.text, AppMenu.FIELD_MAX);
        buf.writeVarInt(value.appPort);
    }, buf -> new MachineAction(buf.readVarInt(), buf.readUtf(7), buf.readVarInt(), buf.readUtf(AppMenu.FIELD_MAX), buf.readVarInt()));
    @Override public Type<MachineAction> type() { return TYPE; }

    public void apply(ServerPlayer player) {
        if (player.isSpectator() || !(player.containerMenu instanceof MachineMenu open) || open.containerId != menu || !open.stillValid(player)) return;
        var machine = open.machine();
        switch (action) {
            case "auto" -> machine.assign(player, Direction.NORTH, Optional.empty());
            case "set" -> {
                var address = Ipv4Address.parse(text);
                if (address.isEmpty()) NetworkDeviceEntity.message(player, "invalid");
                else machine.assign(player, Direction.NORTH, address);
            }
            case "clear" -> { if (port >= 0 && port < machine.layout().ports()) machine.clearTarget(port); }
            case "send" -> {
                var parsed = Destination.parse(text);
                if (!parsed.ok()) { NetworkDeviceEntity.message(player, parsed.error(), parsed.details().toArray()); return; }
                machine.setTarget(player, port, parsed.destination(), appPort);
            }
            default -> {}
        }
    }
}
