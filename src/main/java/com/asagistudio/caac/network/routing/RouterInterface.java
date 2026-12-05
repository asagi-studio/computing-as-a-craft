package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.Optional;

/** A router face: its own address and the subnet it serves on that LAN. */
public record RouterInterface(Ipv4Address address, Ipv4Subnet subnet) {
    /** A Simple Router, which always answers on the subnet's gateway address. */
    public static RouterInterface gatewayOf(Ipv4Subnet subnet) { return new RouterInterface(subnet.gateway(), subnet); }

    /**
     * Parses a Simple Router's gateway as "address/prefix". The address must be the subnet's gateway (its first host);
     * the network address is also taken, as older worlds typed it, and means the same gateway.
     */
    public static Optional<RouterInterface> parseGateway(String text) {
        var parts = text.split("/", -1);
        if (parts.length != 2 || !parts[1].matches("0|[1-9][0-9]?")) return Optional.empty();
        int prefix = Integer.parseInt(parts[1]);
        return Ipv4Address.parse(parts[0]).flatMap(ip -> Ipv4Subnet.containing(ip, prefix)
                .filter(subnet -> subnet.allowsInterface(subnet.gateway()))
                .filter(subnet -> ip.equals(subnet.gateway()) || ip.equals(subnet.network()))
                .map(RouterInterface::gatewayOf));
    }

    /** Parses "address/prefix" as a Basic Router types it; the network and broadcast addresses are refused. */
    public static Optional<RouterInterface> parse(String text) {
        var parts = text.split("/", -1);
        if (parts.length != 2 || !parts[1].matches("0|[1-9][0-9]?")) return Optional.empty();
        int prefix = Integer.parseInt(parts[1]);
        return Ipv4Address.parse(parts[0]).flatMap(ip -> Ipv4Subnet.containing(ip, prefix)
                .filter(subnet -> subnet.allowsInterface(ip)).map(subnet -> new RouterInterface(ip, subnet)));
    }

    @Override public String toString() { return address + "/" + subnet.prefix(); }
}
