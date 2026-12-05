package com.asagistudio.caac.network.nic;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.dhcp.DhcpPool;
import com.asagistudio.caac.network.dhcp.DhcpServers;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.power.LanPower;
import java.util.*;
import net.minecraft.core.Direction;

/** Decides a NIC's IPv4 address: a typed address is validated, an automatic request goes to the LAN's DHCP server. */
public final class AddressAssignment {
    /** {@code address} is set on success, with {@code dhcpServer} when DHCP leased it; {@code error} names a {@code caac.*} message otherwise. */
    public record Result(Ipv4Address address, Ipv4Address dhcpServer, String error) {
        public static Result refuse(String error) { return new Result(null, null, error); }
    }
    private AddressAssignment() {}

    public static Result decide(NetworkDeviceEntity device, Direction face, Optional<Ipv4Address> requested) {
        face = device.nic(face);
        if (!device.connected(face)) return Result.refuse("disconnected");
        var lan = CableNetwork.scan(device, face);
        if (lan.gateways().size() > 1) return Result.refuse("multiple_routers");
        var subnet = lan.gateways().stream().findFirst().map(CableNetwork.Gateway::subnet);
        var heldByOthers = lan.addressesExcept(new CableNetwork.Port(device, face));
        if (requested.isPresent()) {
            Ipv4Address ip = requested.get();
            if (subnet.isPresent() && !subnet.get().allowsHost(ip)) return Result.refuse("invalid_host");
            if (heldByOthers.contains(ip)) return Result.refuse("conflict");
            return new Result(ip, null, null);
        }
        var found = DhcpServers.on(lan);
        var servers = found.servers().stream()
                .map(server -> new DhcpPool.Server(server.address(), server.host().dhcpScope(server.port()))).toList();
        boolean unaddressed = found.unaddressed();
        var offer = DhcpPool.offer(servers, unaddressed, subnet, device.address(face), heldByOthers);
        if (offer.error() != null) return Result.refuse(offer.error());
        // The server must be running to answer: its LAN's router needs power.
        if (!LanPower.of(lan).running()) return Result.refuse("dhcp_no_power");
        return new Result(offer.address(), offer.server(), null);
    }
}
