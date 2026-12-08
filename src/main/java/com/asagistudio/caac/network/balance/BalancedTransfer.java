package com.asagistudio.caac.network.balance;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.function.Function;
import com.asagistudio.caac.network.transfer.Datum;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.minecraft.world.item.ItemStack;

/**
 * Load balancing in the world: a balancer's rows are reached like any destination from the PC it runs on (a name is
 * looked up on that PC's LAN, a row past a Basic Router is reached by its routes, and a LAN without power, an empty
 * port or a full storage turns the row down). Its address stands for the devices behind it: an item sent there goes
 * on to one of them, and a transporter or consumer that reads from there takes from one of them.
 */
public final class BalancedTransfer {
    private BalancedTransfer() {}

    /** A balancer: the device it runs on and its port. */
    public record Station(NetworkDeviceEntity device, int port) {}

    /**
     * An application a request reached behind the balancers: the device, its port and what runs there ({@code null}
     * for a device without applications, such as a generator), and what takes items there for {@link Request#SEND}.
     */
    public record Leaf(NetworkDeviceEntity device, int port, Service service, DataReceiver receiver) {
        // The same application, however its receiver was found: one request asks it once (Balancing remembers refusals).
        @Override public boolean equals(Object other) {
            return other instanceof Leaf leaf && leaf.device == device && leaf.port == port && leaf.service == service;
        }
        @Override public int hashCode() { return System.identityHashCode(device) * 31 + port; }
    }

    /** What a row reaches from the balancer at {@code from}, for {@code request}. */
    static Balancing.Reach<Station, Leaf> reach(Station from, Endpoint destination, Request request) {
        var target = ItemTransfer.target(from.device(), destination);
        // A device that takes no items is still asked what it runs: it may be a storage to take from, or a queue.
        if (target.problem() != null && target.problem() != TransferStatus.NOT_RECEIVER) return new Balancing.Reach.Refused<>(target.problem());
        var device = target.device();
        var service = target.service();
        int port = destination.port();
        if (service == Service.BALANCER && device instanceof ServiceHost host) {
            var behind = host.balancer(port);
            if (behind.isPresent()) return new Balancing.Reach.Behind<>(new Station(device, port), behind.get());
        }
        if (service == null) {
            // A device without applications: it keeps items of its own (a generator's fuel) unless it only sends them on.
            return request == Request.SEND && target.receiver() != null && !device.requester()
                    ? new Balancing.Reach.Leaf<>(new Leaf(device, port, null, target.receiver()))
                    : new Balancing.Reach.Refused<>(request.wrongKind());
        }
        if (!request.answeredBy(service) || request == Request.SEND && target.receiver() == null)
            return new Balancing.Reach.Refused<>(request.wrongKind());
        return new Balancing.Reach.Leaf<>(new Leaf(device, port, service, target.receiver()));
    }

    /** The loop or depth trouble behind row {@code destination} of the balancer on {@code port} of {@code device}, or null. */
    public static TransferStatus shape(NetworkDeviceEntity device, int port, Endpoint destination) {
        return Balancing.shape(BalancedTransfer::reach, new Station(device, port), destination);
    }

    /**
     * What is wrong with row {@code destination} of a balancer on {@code device} before any item moves: the way there
     * (unreachable, a name that stands for nothing, no application, no power), a device that answers no request (a
     * transporter, a consumer, DHCP, an importer: {@link TransferStatus#NOT_RECEIVER}), or a loop; null when nothing is.
     */
    public static TransferStatus check(NetworkDeviceEntity device, int port, Endpoint destination) {
        if (!destination.set()) return null;
        var reached = reach(new Station(device, port), destination, Request.SEND);
        if (reached instanceof Balancing.Reach.Behind<Station, Leaf>) return shape(device, port, destination);
        if (reached instanceof Balancing.Reach.Leaf<Station, Leaf>) return null;
        var status = ((Balancing.Reach.Refused<Station, Leaf>) reached).status();
        if (status != TransferStatus.NOT_RECEIVER) return status;
        // Not for sending: still a row for taking or reading when it is a storage or a CraftMQ.
        var target = ItemTransfer.target(device, destination);
        return target.service() != null && (Request.TAKE.answeredBy(target.service()) || Request.READ.answeredBy(target.service()))
                ? null : TransferStatus.NOT_RECEIVER;
    }

    /** Shares out one request at the balancer on {@code port} of {@code device}; see {@link Balancing#serve}. */
    public static Answer serve(NetworkDeviceEntity device, int port, Balancer balancer, Request request, boolean commit,
                               Function<Leaf, Answer> leaf) {
        return Balancing.serve(BalancedTransfer::reach, new Station(device, port), balancer, request, commit, leaf);
    }

    /**
     * What takes items sent to a balancer's address: a row that has room now, in turn. It holds nothing itself: an
     * item goes straight on, and when no row has room the sender keeps it. A row is asked whether it has room even
     * when it is an exporter, which never overflows through a balancer.
     */
    public static DataReceiver receiver(NetworkDeviceEntity device, int port, Balancer balancer) {
        return new DataReceiver() {
            @Override public boolean hasRoom(ItemStack item) {
                var kind = Datum.of(ItemResource.of(item));
                return serve(device, port, balancer, Request.SEND, false,
                        leaf -> leaf.receiver().room(kind, 1) > 0 ? Answer.DONE : Answer.refuse(leaf.receiver().refusal(kind))).done();
            }
            @Override public void receive(ItemStack item) {
                var kind = Datum.of(ItemResource.of(item));
                serve(device, port, balancer, Request.SEND, true, leaf -> {
                    if (leaf.receiver().room(kind, 1) <= 0) return Answer.refuse(leaf.receiver().refusal(kind));
                    leaf.receiver().receive(item.copyWithCount(1));
                    return Answer.DONE;
                });
            }
            // Liquid goes to the row the next send would go to, as much as that row has room for.
            @Override public boolean takesLiquids() { return true; }
            @Override public int liquidRoom(FluidResource liquid, int most) {
                var kind = Datum.of(liquid);
                var room = new int[1];
                serve(device, port, balancer, Request.SEND, false, leaf -> {
                    room[0] = leaf.receiver().room(kind, most);
                    return room[0] > 0 ? Answer.DONE : Answer.refuse(leaf.receiver().refusal(kind));
                });
                return room[0];
            }
            @Override public int receiveLiquid(FluidResource liquid, int most) {
                var kind = Datum.of(liquid);
                var sent = new int[1];
                serve(device, port, balancer, Request.SEND, true, leaf -> {
                    int room = leaf.receiver().room(kind, most);
                    if (room <= 0) return Answer.refuse(leaf.receiver().refusal(kind));
                    sent[0] = leaf.receiver().offer(kind, room);
                    return Answer.DONE;
                });
                return sent[0];
            }
        };
    }
}
