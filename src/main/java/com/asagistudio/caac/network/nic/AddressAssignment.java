package com.asagistudio.caac.network.nic;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpPool;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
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
        var addresses = new LinkedHashMap<NetworkDeviceEntity, Optional<Ipv4Address>>();
        for (var port : lan.ports()) {
            if (port.device() instanceof ServiceHost host && host.runs(Service.DHCP))
                addresses.merge(port.device(), port.device().address(port.face()), AddressAssignment::lower);
        }
        var servers = new ArrayList<DhcpPool.Server>();
        addresses.forEach((server, address) -> {
            var host = (ServiceHost) server;
            for (int port = 0; port < host.servicePorts(); port++) {
                if (address.isPresent() && host.service(port).orElse(null) == Service.DHCP && server instanceof DhcpHost dhcp)
                    servers.add(new DhcpPool.Server(address.get(), dhcp.dhcpScope(port)));
            }
        });
        boolean unaddressed = addresses.values().stream().anyMatch(Optional::isEmpty);
        var offer = DhcpPool.offer(servers, unaddressed, subnet, device.address(face), heldByOthers);
        if (offer.error() != null) return Result.refuse(offer.error());
        // The server must be running to answer: its LAN's router needs power.
        if (!LanPower.of(lan).running()) return Result.refuse("dhcp_no_power");
        return new Result(offer.address(), offer.server(), null);
    }

    /** A device listed through several NICs on one LAN answers from its lowest address there. */
    private static Optional<Ipv4Address> lower(Optional<Ipv4Address> a, Optional<Ipv4Address> b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a.get().compareTo(b.get()) <= 0 ? a : b;
    }
}
