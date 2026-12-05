package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Decides which address a LAN's DHCP server leases to a requesting NIC.
 * The caller reports what it found on the LAN; this class never reads the world.
 */
public final class DhcpPool {
    /** One DHCP application port reachable on the LAN, answering from {@code address}. */
    public record Server(Ipv4Address address, DhcpScope scope) {}
    /** {@code address} and {@code server} are set on success; {@code error} names a {@code caac.*} message otherwise. */
    public record Offer(Ipv4Address address, Ipv4Address server, String error) {
        static Offer refuse(String error) { return new Offer(null, null, error); }
    }
    private DhcpPool() {}

    /**
     * @param servers           every DHCP application port on this LAN whose host has an address here
     * @param unaddressedServer whether a DHCP server device is attached to this LAN without an address
     * @param subnet            the subnet of this LAN's router interface, if one is configured
     * @param current           the requester's present address on this LAN, renewed while the server still offers it
     * @param heldByOthers      addresses held on this LAN by every NIC except the requester's
     */
    public static Offer offer(List<Server> servers, boolean unaddressedServer, Optional<Ipv4Subnet> subnet,
                              Optional<Ipv4Address> current, Set<Ipv4Address> heldByOthers) {
        if (servers.isEmpty()) return Offer.refuse(unaddressedServer ? "dhcp_no_ip" : "no_dhcp");
        if (servers.size() > 1) return Offer.refuse("multiple_dhcp");
        if (subnet.isEmpty()) return Offer.refuse("dhcp_no_router");
        Ipv4Subnet lan = subnet.get();
        Server server = servers.getFirst();
        if (!lan.allowsHost(server.address())) return Offer.refuse("dhcp_outside");
        return current.filter(lan::allowsHost).filter(server.scope()::offers).filter(ip -> !heldByOthers.contains(ip))
                .or(() -> server.scope().firstOffered(lan, heldByOthers))
                .map(ip -> new Offer(ip, server.address(), null))
                .orElseGet(() -> Offer.refuse("exhausted"));
    }
}
