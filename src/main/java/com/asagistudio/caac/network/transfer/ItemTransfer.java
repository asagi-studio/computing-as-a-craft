package com.asagistudio.caac.network.transfer;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.service.ServiceLocator;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.Optional;
import net.minecraft.core.Direction;

/**
 * Finds where items go over the network. Whether an address can be reached is decided the same way a terminal
 * connects (routes through Basic Routers, power, the reply's way back). Once it can, items are handed to the receiver
 * directly: no router carries them hop by hop.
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
    /** A receiver found at an address and port, or why there is none. {@code service} names an application, if any. */
    public record Target(ItemReceiver receiver, Service service, TransferStatus problem) {}

    private ItemTransfer() {}

    /** The application that {@code sender} reaches at {@code destination}:{@code port}. */
    public static Found find(NetworkDeviceEntity sender, Ipv4Address destination, int port) {
        // A simple device has one address whatever face its cables touch, so any face names it.
        var located = ServiceLocator.locate(sender, Direction.NORTH, destination, port);
        if (located.error() != null) return Found.refuse(located.error());
        return new Found(located.host(), located.service(), null);
    }

    /** The device that answers {@code destination} for {@code sender}, or the {@code caac.*} error on the way. */
    private record Reached(NetworkDeviceEntity device, String error) {}
    private static Reached reach(NetworkDeviceEntity sender, Ipv4Address destination) {
        var face = sender.nic(Direction.NORTH);
        if (!sender.connected(face)) return new Reached(null, "disconnected");
        var local = sender.address(face);
        if (local.isEmpty()) return new Reached(null, "no_ip");
        var route = Routing.lookup(CableNetwork.scan(sender, face), local.get(), destination);
        if (route.error() != null) return new Reached(null, route.error());
        var owners = route.lan().owners(destination);
        if (owners.size() > 1) return new Reached(null, "conflict");
        if (owners.isEmpty()) return new Reached(null, "unreachable");
        return new Reached(owners.getFirst().device(), null);
    }

    /** Where {@code sender} can hand items at {@code destination}:{@code port}. */
    public static Target target(NetworkDeviceEntity sender, Optional<Ipv4Address> destination, int port) {
        if (destination.isEmpty()) return new Target(null, null, TransferStatus.NO_TARGET);
        var reached = reach(sender, destination.get());
        if (reached.error() != null) return new Target(null, null, TransferStatus.ofLocateError(reached.error()));
        if (reached.device() instanceof ServiceHost host) {
            if (port < 0 || port >= host.servicePorts()) return new Target(null, null, TransferStatus.NO_APP);
            var service = host.service(port);
            if (service.isEmpty()) return new Target(null, null, TransferStatus.NO_APP);
            return host.receiver(port).map(r -> new Target(r, service.get(), null))
                    .orElseGet(() -> new Target(null, service.get(), TransferStatus.NOT_RECEIVER));
        }
        return reached.device().itemReceiver(port).map(r -> new Target(r, null, null))
                .orElseGet(() -> new Target(null, null, TransferStatus.NOT_RECEIVER));
    }
}
