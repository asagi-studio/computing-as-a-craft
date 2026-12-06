package com.asagistudio.caac.network.service;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.LanNames;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;
import net.minecraft.core.Direction;

/** Finds the host and application that answer a client NIC at an IPv4 address (or a name) and application port. */
public final class ServiceLocator {
    /**
     * On success, {@code host} runs {@code service} on the requested port and {@code lan} is the LAN where the
     * destination address lives, which is {@code address}. Otherwise {@code error} names a {@code caac.*} message with {@code details} as arguments.
     */
    public record Result(ServiceHost host, Service service, CableNetwork lan, Ipv4Address address, String error, List<String> details) {
        static Result refuse(String error) { return new Result(null, null, null, null, error, List.of()); }
    }
    private ServiceLocator() {}

    public static Result locate(NetworkDeviceEntity client, Direction face, Ipv4Address destination, int port) {
        return locate(client, face, new Destination.Address(destination), port);
    }

    /** A name is looked up on the client's own LAN first: a device's names come from its LAN's DHCP server. */
    public static Result locate(NetworkDeviceEntity client, Direction face, Destination destination, int port) {
        face = client.nic(face);
        if (!client.connected(face)) return Result.refuse("disconnected");
        var local = client.address(face);
        if (local.isEmpty()) return Result.refuse("no_ip");
        var lan = CableNetwork.scan(client, face);
        var named = LanNames.lookup(lan, destination);
        if (!named.ok()) return new Result(null, null, null, null, named.error(), named.details());
        var address = named.address();
        var route = Routing.lookup(lan, local.get(), address);
        if (route.error() != null) return new Result(null, null, null, null, route.error(), route.details());
        var matches = route.lan().owners(address);
        if (matches.size() > 1) return Result.refuse("conflict");
        if (matches.isEmpty() || !(matches.getFirst().device() instanceof ServiceHost host)) return Result.refuse("unreachable");
        if (port < 0 || port >= host.servicePorts()) return Result.refuse("invalid_port");
        var running = host.service(port);
        if (running.isEmpty()) return Result.refuse("no_card");
        return new Result(host, running.get(), route.lan(), address, null, List.of());
    }
}
