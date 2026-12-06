package com.asagistudio.caac.network.transfer;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.LanNames;
import com.asagistudio.caac.network.naming.NameLookup;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.service.ServiceLocator;
import com.asagistudio.caac.network.topology.CableNetwork;
import net.minecraft.core.Direction;

/**
 * Finds where items go over the network. Whether an address can be reached is decided the same way a terminal
 * connects (routes through Basic Routers, power, the reply's way back). Once it can, items are handed to the receiver
 * directly: no router carries them hop by hop. A name is looked up each time, on the sender's own LAN.
 *
 * <p>Items go to an application that takes them (a Simple Storage, a Simple CraftMQ, a Simple Item Exporter) or to a
 * CaaC device that keeps items of its own (a Simple Generator's fuel). Such a device has no application ports; the
 * Simple tier names it with port 0.
 */
public final class ItemTransfer {
    /** The application found at an address and port, or the {@code caac.*} error that stops the way there. */
    public record Found(ServiceHost host, Service service, String error) {
        public static Found refuse(String error) { return new Found(null, null, error); }
        public boolean ok() { return error == null; }
        public TransferStatus status() { return ok() ? TransferStatus.IDLE : TransferStatus.ofLocateError(error); }
    }
    /**
     * A receiver found at an endpoint, or why there is none. {@code service} names an application, if any. For a name,
     * {@code address} is what it stood for, or {@code nameProblem} says why it stood for nothing. {@code device} is the
     * device that answers the address, when the way there is open.
     */
    public record Target(ItemReceiver receiver, Service service, TransferStatus problem, Ipv4Address address,
                         NameLookup.Problem nameProblem, NetworkDeviceEntity device) {
        Target(ItemReceiver receiver, Service service, TransferStatus problem) { this(receiver, service, problem, null, null, null); }
        Target at(Reached reached) { return new Target(receiver, service, problem, reached.address(), null, reached.device()); }
    }

    private ItemTransfer() {}

    /** The application that {@code sender} reaches at {@code destination}:{@code port}. */
    public static Found find(NetworkDeviceEntity sender, Endpoint endpoint) {
        if (!endpoint.set()) return Found.refuse("no_target");
        // A simple device has one address whatever face its cables touch, so any face names it.
        var located = ServiceLocator.locate(sender, Direction.NORTH, endpoint.destination().get(), endpoint.port());
        if (located.error() != null) return Found.refuse(located.error());
        return new Found(located.host(), located.service(), null);
    }

    /** The device that answers {@code destination} for {@code sender}, or the {@code caac.*} error on the way. */
    private record Reached(NetworkDeviceEntity device, Ipv4Address address, NameLookup.Problem nameProblem, String error) {
        static Reached refuse(String error) { return new Reached(null, null, null, error); }
    }
    private static Reached reach(NetworkDeviceEntity sender, Destination destination) {
        var face = sender.nic(Direction.NORTH);
        if (!sender.connected(face)) return Reached.refuse("disconnected");
        var local = sender.address(face);
        if (local.isEmpty()) return Reached.refuse("no_ip");
        var lan = CableNetwork.scan(sender, face);
        var named = LanNames.lookup(lan, destination);
        if (!named.ok()) return new Reached(null, null, named.problem(), named.error());
        var route = Routing.lookup(lan, local.get(), named.address());
        if (route.error() != null) return new Reached(null, named.address(), null, route.error());
        var owners = route.lan().owners(named.address());
        if (owners.size() > 1) return new Reached(null, named.address(), null, "conflict");
        if (owners.isEmpty()) return new Reached(null, named.address(), null, "unreachable");
        return new Reached(owners.getFirst().device(), named.address(), null, null);
    }

    /** Where {@code sender} can hand items at {@code endpoint}. */
    public static Target target(NetworkDeviceEntity sender, Endpoint endpoint) {
        if (!endpoint.set()) return new Target(null, null, TransferStatus.NO_TARGET);
        var reached = reach(sender, endpoint.destination().get());
        int port = endpoint.port();
        if (reached.error() != null)
            return new Target(null, null, TransferStatus.ofLocateError(reached.error()), reached.address(), reached.nameProblem(), null);
        if (reached.device() instanceof ServiceHost host) {
            if (port < 0 || port >= host.servicePorts()) return new Target(null, null, TransferStatus.NO_APP).at(reached);
            var service = host.service(port);
            if (service.isEmpty()) return new Target(null, null, TransferStatus.NO_APP).at(reached);
            return host.receiver(port).map(r -> new Target(r, service.get(), null))
                    .orElseGet(() -> new Target(null, service.get(), TransferStatus.NOT_RECEIVER)).at(reached);
        }
        return reached.device().itemReceiver(port).map(r -> new Target(r, null, null))
                .orElseGet(() -> new Target(null, null, TransferStatus.NOT_RECEIVER)).at(reached);
    }
}
