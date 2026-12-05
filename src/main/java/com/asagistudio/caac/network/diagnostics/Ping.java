package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;
import net.minecraft.core.Direction;

/** Checks whether a NIC reaches a device at an address, and back, without naming an application port. */
public final class Ping {
    /**
     * {@code host} answered after the request passed the routers at {@code hops}, which is empty on the same LAN.
     * On failure {@code error} names a {@code caac.*} message with {@code details} as arguments.
     */
    public record Result(NetworkDeviceEntity host, List<Ipv4Address> hops, String error, List<String> details) {
        static Result refuse(String error) { return new Result(null, List.of(), error, List.of()); }
    }
    private Ping() {}

    public static Result probe(NetworkDeviceEntity client, Direction face, Ipv4Address destination) {
        face = client.nic(face);
        if (!client.connected(face)) return Result.refuse("disconnected");
        var local = client.address(face);
        if (local.isEmpty()) return Result.refuse("no_ip");
        var route = Routing.lookup(CableNetwork.scan(client, face), local.get(), destination);
        if (route.error() != null) return new Result(null, route.hops(), route.error(), route.details());
        var owners = route.lan().owners(destination);
        if (owners.size() > 1) return Result.refuse("conflict");
        if (owners.isEmpty()) return Result.refuse("unreachable");
        return new Result(owners.getFirst().device(), route.hops(), null, List.of());
    }
}
