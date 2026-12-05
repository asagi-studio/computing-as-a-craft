package com.asagistudio.caac.application;

import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.queue.Dispatch;
import com.asagistudio.caac.network.service.Service;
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
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple Consumer on one PC port: reads one Simple CraftMQ ("Read from") and sends its items on by its routes,
 * each "one kind of item → one address", {@link TransferSettings#SIMPLE_INTERVAL} ticks an item in all. A kind whose
 * destination cannot take it waits in the queue while other kinds go ahead; a kind no route names stays in the queue.
 * One CraftMQ has one consumer: a second one says so and does nothing.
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
    /** The item of each route, one slot each (a ghost: it only names the kind). */
    public SimpleContainer routeItems() { return routeItems; }
    public TransferStatus status() { return status; }
    public TransferStatus routeStatus(int route) { return routeStatus[route]; }
    public boolean blank() {
        return !source.set() && routeItems.isEmpty() && Arrays.stream(destinations).noneMatch(Endpoint::set);
    }

    private List<Optional<ItemResource>> routes() {
        var routes = new ArrayList<Optional<ItemResource>>();
        for (int i = 0; i < destinations.length; i++) {
            var item = routeItems.getItem(i);
            routes.add(item.isEmpty() || !destinations[i].set() ? Optional.empty() : Optional.of(ItemResource.of(item)));
        }
        return routes;
    }

    public void tick(PcBlockEntity pc, int port, boolean powered) {
        if (!powered) { status = TransferStatus.NO_POWER; return; }
        if (!pacer.tick(TransferSettings.SIMPLE_INTERVAL)) return;
        if (!source.set()) { status = TransferStatus.NO_TARGET; return; }
        var found = ItemTransfer.find(pc, source.address().get(), source.port());
        if (!found.ok()) { status = found.status(); return; }
        if (!(found.host() instanceof PcBlockEntity queuePc) || found.service() != Service.CRAFTMQ) { status = TransferStatus.NOT_QUEUE; return; }
        var queue = queuePc.queue(source.port());
        long now = pc.getLevel().getGameTime();
        var label = pc.address(net.minecraft.core.Direction.NORTH).map(ip -> ip + ":" + port).orElse("?:" + port);
        if (!queue.claim(pc.getBlockPos(), port, label, now)) { status = TransferStatus.CLAIMED; return; }
        var routes = routes();
        var targets = new ItemTransfer.Target[routes.size()];
        Arrays.fill(routeStatus, TransferStatus.IDLE);
        var pick = Dispatch.choose(queue.topic().kinds(), routes, route -> {
            var target = ItemTransfer.target(pc, destinations[route].address(), destinations[route].port());
            targets[route] = target;
            if (target.problem() != null) { routeStatus[route] = target.problem(); return false; }
            var item = routes.get(route).orElseThrow().toStack(1);
            boolean room = TransferRule.consumerTakes(target.receiver().hasRoom(item));
            routeStatus[route] = room ? TransferStatus.SENDING : TransferStatus.FULL;
            return room;
        });
        if (pick.isPresent()) {
            var kind = pick.get().kind();
            if (queue.take(kind)) targets[pick.get().route()].receiver().offer(kind.toStack(1));
            status = TransferStatus.SENDING;
        } else {
            status = queue.topic().isEmpty() || Arrays.stream(routeStatus).allMatch(s -> s == TransferStatus.IDLE)
                    ? TransferStatus.IDLE : firstProblem();
        }
        queue.report(status, Dispatch.unrouted(queue.topic(), routes));
    }
    private TransferStatus firstProblem() {
        for (var s : routeStatus) if (!s.fine()) return s;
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
