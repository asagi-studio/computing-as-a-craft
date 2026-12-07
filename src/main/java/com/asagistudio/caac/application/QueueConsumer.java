package com.asagistudio.caac.application;

import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.item.liquid.LiquidSample;
import com.asagistudio.caac.network.queue.Dispatch;
import com.asagistudio.caac.network.balance.Answer;
import com.asagistudio.caac.network.balance.BalancedTransfer;
import com.asagistudio.caac.network.balance.Request;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.Datum;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.Pacer;
import com.asagistudio.caac.network.transfer.TransferRule;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Simple Consumer on one PC port: reads one Simple CraftMQ ("Read from") and sends its data on by its routes, each
 * "one kind of item or liquid → one address", one event every {@link TransferSettings#SIMPLE_INTERVAL} ticks in all
 * (one item, or up to 1,000 mB of liquid). Before it takes an event out, it asks the destination how much it has room
 * for, and takes only that. A kind whose destination cannot take it waits in the queue while other kinds go ahead; a
 * kind no route names stays in the queue. One CraftMQ has one consumer: a second one says so and does nothing. "Read
 * from" may be a Simple Load Balancer: the consumer then reads the CraftMQs behind it in turn, and the one-consumer
 * rule holds for each of them.
 */
public final class QueueConsumer {
    private Endpoint source = Endpoint.NONE;
    private final Endpoint[] destinations = new Endpoint[TransferSettings.CONSUMER_ROUTES];
    private final SimpleContainer routeItems;
    private final TransferStatus[] routeStatus = new TransferStatus[TransferSettings.CONSUMER_ROUTES];
    private final Pacer pacer = new Pacer();
    private TransferStatus status = TransferStatus.NO_TARGET;

    public QueueConsumer(Runnable changed) {
        Arrays.fill(destinations, Endpoint.NONE);
        Arrays.fill(routeStatus, TransferStatus.IDLE);
        routeItems = new SimpleContainer(TransferSettings.CONSUMER_ROUTES) {
            @Override public void setChanged() { changed.run(); }
        };
    }

    public Endpoint source() { return source; }
    public void setSource(Endpoint source) { this.source = source; }
    public Endpoint destination(int route) { return destinations[route]; }
    public void setDestination(int route, Endpoint destination) { destinations[route] = destination; }
    /** The sample of each route, one slot each (a ghost: it only names the kind of item or liquid). */
    public SimpleContainer routeItems() { return routeItems; }
    public TransferStatus status() { return status; }
    public TransferStatus routeStatus(int route) { return routeStatus[route]; }
    public boolean blank() {
        return !source.set() && routeItems.isEmpty() && Arrays.stream(destinations).noneMatch(Endpoint::set);
    }

    private List<Optional<Datum>> routes() {
        var routes = new ArrayList<Optional<Datum>>();
        for (int i = 0; i < destinations.length; i++)
            routes.add(destinations[i].set() ? LiquidSample.datum(routeItems.getItem(i)) : Optional.empty());
        return routes;
    }

    public void tick(PcBlockEntity pc, int port, boolean powered) {
        if (!powered) { status = TransferStatus.NO_POWER; return; }
        if (!pacer.tick(TransferSettings.SIMPLE_INTERVAL)) return;
        if (!source.set()) { status = TransferStatus.NO_TARGET; return; }
        var found = ItemTransfer.find(pc, source);
        if (!found.ok()) { status = found.status(); return; }
        // A Simple CraftMQ, or a load balancer that reads the CraftMQs behind it in turn.
        if (!(found.host() instanceof PcBlockEntity sourcePc)
                || found.service() != Service.CRAFTMQ && found.service() != Service.BALANCER) { status = TransferStatus.NOT_QUEUE; return; }
        Arrays.fill(routeStatus, TransferStatus.IDLE);
        var answer = found.service() == Service.CRAFTMQ
                ? read(pc, port, sourcePc.queue(source.port()))
                : BalancedTransfer.serve(sourcePc, source.port(), sourcePc.loadBalancer(source.port()), Request.READ, true,
                        leaf -> leaf.device() instanceof PcBlockEntity queuePc
                                ? read(pc, port, queuePc.queue(leaf.port())) : Answer.refuse(TransferStatus.NOT_QUEUE));
        status = answer.done() ? TransferStatus.SENDING : answer.status();
    }

    /**
     * Reads one event of {@code queue} and sends it on by its route, unless another consumer reads that queue. Answers
     * done, idle when nothing can go (an empty topic, or no route asked), or the first route's trouble.
     */
    private Answer read(PcBlockEntity pc, int port, CraftMq queue) {
        long now = pc.getLevel().getGameTime();
        var label = pc.address(net.minecraft.core.Direction.NORTH).map(ip -> ip + ":" + port).orElse("?:" + port);
        if (!queue.claim(pc.getBlockPos(), port, label, now)) return Answer.refuse(TransferStatus.CLAIMED);
        var routes = routes();
        var targets = new ItemTransfer.Target[routes.size()];
        var rooms = new int[routes.size()];
        var asked = new boolean[routes.size()];
        var pick = Dispatch.choose(queue.topic().kinds(), routes, route -> {
            var target = ItemTransfer.target(pc, destinations[route]);
            targets[route] = target;
            asked[route] = true;
            if (target.problem() != null) { routeStatus[route] = target.problem(); return false; }
            var kind = routes.get(route).orElseThrow();
            // Every destination, an exporter too, is asked how much it has room for before the event leaves the topic.
            int room = target.receiver().room(kind, Math.min(kind.mostPerSend(), queue.topic().count(kind)));
            rooms[route] = room;
            boolean ready = TransferRule.consumerTakes(room > 0);
            routeStatus[route] = ready ? TransferStatus.SENDING : target.receiver().refusal(kind);
            return ready;
        });
        TransferStatus status;
        if (pick.isPresent()) {
            var kind = pick.get().kind();
            int route = pick.get().route();
            int sent = targets[route].receiver().offer(kind, rooms[route]);
            queue.take(kind, sent);
            status = TransferStatus.SENDING;
        } else {
            status = firstProblem(asked);
        }
        queue.report(status, Dispatch.unrouted(queue.topic(), routes));
        if (status == TransferStatus.SENDING) return Answer.DONE;
        // What holds the events up lies past the queue (a full destination): the queue itself is fine.
        return status == TransferStatus.IDLE ? Answer.refuse(TransferStatus.IDLE) : Answer.past(status);
    }
    /** The trouble of the first route asked for this queue, or idle when none was asked or all could take. */
    private TransferStatus firstProblem(boolean[] asked) {
        for (int i = 0; i < routeStatus.length; i++) if (asked[i] && !routeStatus[i].fine()) return routeStatus[i];
        return TransferStatus.IDLE;
    }

    public void save(ValueOutput out) {
        source.save(out, "source");
        for (int i = 0; i < destinations.length; i++) destinations[i].save(out, "route_" + i);
        ContainerHelper.saveAllItems(out.child("route_items"), routeItems.getItems());
    }
    public void load(ValueInput in) {
        source = Endpoint.load(in, "source");
        for (int i = 0; i < destinations.length; i++) destinations[i] = Endpoint.load(in, "route_" + i);
        routeItems.getItems().clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("route_items"), routeItems.getItems());
    }
}
