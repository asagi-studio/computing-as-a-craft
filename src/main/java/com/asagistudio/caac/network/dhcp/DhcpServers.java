package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/** The DHCP servers found on one LAN: what Auto IP and name lookups ask. */
public final class DhcpServers {
    /** A DHCP application on {@code port} of {@code host}, answering from {@code address}. */
    public record Found(DhcpHost host, int port, Ipv4Address address) {}
    /** {@code unaddressed} tells whether a DHCP server device is attached without an address. */
    public record OnLan(List<Found> servers, boolean unaddressed) {}

    private DhcpServers() {}

    public static OnLan on(CableNetwork lan) {
        var addresses = new LinkedHashMap<NetworkDeviceEntity, Optional<Ipv4Address>>();
        for (var port : lan.ports()) {
            if (port.device() instanceof ServiceHost host && host.runs(Service.DHCP))
                addresses.merge(port.device(), lan.addressOf(port), DhcpServers::lower);
        }
        var servers = new ArrayList<Found>();
        addresses.forEach((server, address) -> {
            var host = (ServiceHost) server;
            for (int port = 0; port < host.servicePorts(); port++) {
                if (address.isPresent() && host.service(port).orElse(null) == Service.DHCP && server instanceof DhcpHost dhcp)
                    servers.add(new Found(dhcp, port, address.get()));
            }
        });
        return new OnLan(servers, addresses.values().stream().anyMatch(Optional::isEmpty));
    }

    /** A device listed through several NICs on one LAN answers from its lowest address there. */
    private static Optional<Ipv4Address> lower(Optional<Ipv4Address> a, Optional<Ipv4Address> b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a.get().compareTo(b.get()) <= 0 ? a : b;
    }
}
