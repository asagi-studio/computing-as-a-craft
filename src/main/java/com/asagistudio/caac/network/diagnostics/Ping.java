package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.LanNames;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Direction;

/** Checks whether a NIC reaches a device at an address or name, and back, without naming an application port. */
public final class Ping {
    /**
     * {@code host} answered at {@code address} after the request passed the routers at {@code hops}, which is empty on
     * the same LAN; {@code name} is the address's name on the client's LAN, if it has one. On failure {@code error}
     * names a {@code caac.*} message with {@code details} as arguments.
     */
    public record Result(NetworkDeviceEntity host, Ipv4Address address, Optional<String> name, List<Ipv4Address> hops,
                         String error, List<String> details) {
        static Result refuse(String error) { return new Result(null, null, Optional.empty(), List.of(), error, List.of()); }
    }
    private Ping() {}

    public static Result probe(NetworkDeviceEntity client, Direction face, Ipv4Address destination) {
        return probe(client, face, new Destination.Address(destination));
    }

    public static Result probe(NetworkDeviceEntity client, Direction face, Destination destination) {
        face = client.nic(face);
        if (!client.connected(face)) return Result.refuse("disconnected");
        var local = client.address(face);
        if (local.isEmpty()) return Result.refuse("no_ip");
        var lan = CableNetwork.scan(client, face);
        var named = LanNames.lookup(lan, destination);
        if (!named.ok()) return new Result(null, null, Optional.empty(), List.of(), named.error(), named.details());
        var address = named.address();
        var route = Routing.lookup(lan, local.get(), address);
        if (route.error() != null) return new Result(null, null, Optional.empty(), route.hops(), route.error(), route.details());
        var owners = route.lan().owners(address);
        if (owners.size() > 1) return Result.refuse("conflict");
        if (owners.isEmpty()) return Result.refuse("unreachable");
        var name = destination instanceof Destination.Name n ? Optional.of(n.text()) : LanNames.nameOf(lan, address);
        return new Result(owners.getFirst().device(), address, name, route.hops(), null, List.of());
    }
}
