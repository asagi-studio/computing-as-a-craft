package com.asagistudio.caac.network.transfer;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.service.ServiceLocator;
import java.util.Optional;
import net.minecraft.core.Direction;

/**
 * Finds where items go over the network. Whether an address and port can be reached is decided the same way a
 * terminal connects (routes through Basic Routers, power, the reply's way back). Once it can, items are handed to the
 * application directly: no router carries them hop by hop.
 */
public final class ItemTransfer {
    /** The application found at an address and port, or the {@code caac.*} error that stops the way there. */
    public record Found(ServiceHost host, Service service, String error) {
        public static Found refuse(String error) { return new Found(null, null, error); }
        public boolean ok() { return error == null; }
        public TransferStatus status() { return ok() ? TransferStatus.IDLE : TransferStatus.ofLocateError(error); }
    }
    /** A receiver found at an address and port, or why there is none. */
    public record Target(ItemReceiver receiver, Service service, TransferStatus problem) {}

    private ItemTransfer() {}

    /** The application that {@code sender} reaches at {@code destination}:{@code port}. */
    public static Found find(NetworkDeviceEntity sender, Ipv4Address destination, int port) {
        // A simple device has one address whatever face its cables touch, so any face names it.
        var located = ServiceLocator.locate(sender, Direction.NORTH, destination, port);
        if (located.error() != null) return Found.refuse(located.error());
        return new Found(located.host(), located.service(), null);
    }

    /** Where {@code sender} can hand items at {@code destination}:{@code port}. */
    public static Target target(NetworkDeviceEntity sender, Optional<Ipv4Address> destination, int port) {
        if (destination.isEmpty()) return new Target(null, null, TransferStatus.NO_TARGET);
        var found = find(sender, destination.get(), port);
        if (!found.ok()) return new Target(null, null, found.status());
        var receiver = found.host().receiver(port);
        return receiver.map(r -> new Target(r, found.service(), null))
                .orElseGet(() -> new Target(null, found.service(), TransferStatus.NOT_RECEIVER));
    }
}
