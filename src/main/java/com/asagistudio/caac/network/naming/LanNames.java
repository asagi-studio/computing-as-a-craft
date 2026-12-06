package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.dhcp.DhcpServers;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;
import java.util.Optional;

/**
 * Names on one scanned LAN: {@code .local} names come from the table of that LAN's DHCP server, and from no other LAN.
 * A later DNS server would answer the names of its own domain here, across routers.
 */
public final class LanNames {
    private LanNames() {}

    /** The table that answers {@code .local} names on {@code lan}, or why none does. */
    public static NameLookup.Table table(CableNetwork lan) {
        var found = DhcpServers.on(lan);
        var servers = found.servers().stream()
                .map(server -> new NameLookup.Server(server.address(), server.host().dhcpNames(server.port()))).toList();
        return NameLookup.table(servers, found.unaddressed(), lan.gateways().stream().findFirst().map(CableNetwork.Gateway::subnet));
    }

    public static NameLookup.Answer resolve(CableNetwork lan, HostName name) {
        var table = table(lan);
        if (table.problem() != null) return new NameLookup.Answer(null, table.problem());
        return table.names().address(name.label(), table.subnet()).map(ip -> new NameLookup.Answer(ip, null))
                .orElseGet(() -> new NameLookup.Answer(null, NameLookup.Problem.NOT_FOUND));
    }

    /** The name {@code ip} has on {@code lan}, as {@code kiln1.local}. */
    public static Optional<String> nameOf(CableNetwork lan, Ipv4Address ip) {
        var table = table(lan);
        return table.problem() != null ? Optional.empty() : table.names().label(ip).map(label -> label + "." + HostName.LOCAL);
    }

    /**
     * The address {@code destination} stands for, asked of {@code lan} (the LAN of the device that holds the field).
     * On failure {@code error} names a {@code caac.*} message with the name as its one detail, and {@code problem} why.
     */
    public static Lookup lookup(CableNetwork lan, Destination destination) {
        return switch (destination) {
            case Destination.Address address -> new Lookup(address.ip(), null, null, List.of());
            case Destination.Name name -> {
                var answer = resolve(lan, name.name());
                yield answer.ok() ? new Lookup(answer.address(), null, null, List.of())
                        : new Lookup(null, answer.problem(), answer.problem().key(), List.of(name.text()));
            }
        };
    }
    public record Lookup(Ipv4Address address, NameLookup.Problem problem, String error, List<String> details) {
        public boolean ok() { return address != null; }
    }
}
