package com.asagistudio.caac.network.payload;

import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import java.util.Optional;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.topology.CableKind;

import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public record ConfigAction(int menu, Direction face, String action, String ip, int applicationPort) implements CustomPacketPayload {
    static final Type<ConfigAction> TYPE = new Type<>(Identifier.fromNamespaceAndPath("caac", "configure"));
    static final StreamCodec<RegistryFriendlyByteBuf, ConfigAction> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeVarInt(value.menu);
        buf.writeEnum(value.face);
        buf.writeUtf(value.action, 7);
        buf.writeUtf(value.ip, AppMenu.FIELD_MAX);
        buf.writeVarInt(value.applicationPort);
    }, buf -> new ConfigAction(buf.readVarInt(), buf.readEnum(Direction.class), buf.readUtf(7), buf.readUtf(AppMenu.FIELD_MAX), buf.readVarInt()));
    @Override public Type<ConfigAction> type() { return TYPE; }

    public void apply(ServerPlayer player) {
        if (!player.isSpectator()
                && player.containerMenu instanceof DeviceMenu config && config.containerId == menu
                && config.stillValid(player)) {
            var device = config.device();
            if (device instanceof BasicRouterBlockEntity basic) {
                // A Basic Router's screen names its NIC by the NIC's key face.
                var kind = CableKind.ofKey(face);
                if (action.equals("set")) basic.configure(player, kind, ip);
                if (action.equals("clear")) basic.clear(kind);
                if (action.equals("routes")) basic.openRoutes(player, face);
                return;
            }
            if (device instanceof RouterBlockEntity router) {
                if (action.equals("set")) router.configure(player, face, ip);
                if (action.equals("clear")) router.clear(face);
                return;
            }
            if (action.equals("auto")) {
                device.assign(player, face, Optional.empty());
                return;
            }
            if (action.equals("set")) {
                // A device's own address is always typed as an address.
                var address = Ipv4Address.parse(ip);
                if (address.isEmpty()) { NetworkDeviceEntity.message(player, "invalid"); return; }
                device.assign(player, face, address);
                return;
            }
            // Fields that name another device take an address or a name.
            var parsed = Destination.parse(ip);
            if (!parsed.ok()) { NetworkDeviceEntity.message(player, parsed.error(), parsed.details().toArray()); return; }
            var destination = parsed.destination();
            if (action.equals("connect") && device instanceof TerminalBlockEntity terminal)
                terminal.connect(player, face, destination, applicationPort);
            if (action.equals("ping") && device instanceof TerminalBlockEntity terminal)
                terminal.ping(player, face, destination);
            if (action.equals("send") && device instanceof com.asagistudio.caac.block.transport.importer.ItemImporterBlockEntity importer)
                importer.setTarget(player, destination, applicationPort);
            // The screen, when still this one, hears at once what is saved now, and compares its fields with it.
            if ((action.equals("connect") || action.equals("send")) && player.containerMenu instanceof DeviceMenu open && open.containerId == menu) {
                var saved = com.asagistudio.caac.network.transfer.Endpoint.parse(device.savedTarget(), device.savedApplicationPort());
                open.saved(DeviceMenu.TARGET, saved);
                SavedDestination.send(player, menu, DeviceMenu.TARGET, saved);
            }
        }
    }
}
