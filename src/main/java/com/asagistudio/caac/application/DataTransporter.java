package com.asagistudio.caac.application;

import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.item.liquid.LiquidSample;
import com.asagistudio.caac.network.balance.Answer;
import com.asagistudio.caac.network.balance.BalancedTransfer;
import com.asagistudio.caac.network.balance.Request;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.Datum;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.FilterMode;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import com.asagistudio.caac.network.transfer.Pacer;
import com.asagistudio.caac.network.transfer.TransferRule;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferSpeed;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Optional;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple Data Transporter on one PC port: takes data out of a Simple Storage or a Simple Liquid Storage at "From"
 * and sends it to "To" (a storage, a Simple CraftMQ, an exporter or a Simple Load Balancer), one send at a time at its
 * speed: one item, or up to {@link LiquidUnits#SEND_MB} mB of liquid. "From" may be a load balancer too: it then takes
 * from the storages behind it in turn. Inside each storage it takes the kinds the filter lets through in turn, one
 * at a time (charcoal, oak log, charcoal...), so a kind held by the thousand keeps no other waiting. The filter's slots name items and liquids alike. It takes out only what the
 * destination has room for (an Item Exporter is sent items without asking, and drops what it cannot hold); a
 * destination that takes no such data (liquid to a Simple Storage) leaves it where it is. Its settings stay in the
 * PC when the card is taken out.
 */
public final class DataTransporter {
    private Endpoint from = Endpoint.NONE, to = Endpoint.NONE;
    private TransferSpeed speed = TransferSpeed.SIMPLE_MAX;
    private FilterMode filterMode = FilterMode.ALL;
    private final SimpleContainer filter;
    private final Pacer pacer = new Pacer();
    private TransferStatus status = TransferStatus.NO_TARGET;
    private Optional<Service> statusService = Optional.empty();

    public DataTransporter(Runnable changed) {
        filter = new SimpleContainer(TransferSettings.FILTER_SLOTS) {
            @Override public void setChanged() { changed.run(); }
        };
    }

    public Endpoint from() { return from; }
    public Endpoint to() { return to; }
    public TransferSpeed speed() { return speed; }
    public SimpleContainer filter() { return filter; }
    public FilterMode filterMode() { return filterMode; }
    public void setFilterMode(FilterMode filterMode) { this.filterMode = filterMode; }
    public TransferStatus status() { return status; }
    public Optional<Service> statusService() { return statusService; }
    public void setFrom(Endpoint from) { this.from = from; }
    public void setTo(Endpoint to) { this.to = to; }
    public void setSpeed(TransferSpeed speed) { this.speed = speed; }
    /** Whether the settings are all as a new card starts. */
    public boolean blank() { return !from.set() && !to.set() && speed == TransferSpeed.SIMPLE_MAX && filterMode == FilterMode.ALL && filter.isEmpty(); }

    /** The kinds the filter names: items, and liquids from the samples. */
    private List<Datum> kinds() {
        var kinds = new ArrayList<Datum>();
        for (var stack : filter.getItems()) LiquidSample.datum(stack).ifPresent(kinds::add);
        return kinds;
    }

    public void tick(PcBlockEntity pc, boolean powered) {
        if (!powered) { status(TransferStatus.NO_POWER, null); return; }
        if (!speed.moves()) { status(TransferStatus.STOPPED, null); return; }
        if (TransferRule.filterEmptyStops(filterMode, filter.isEmpty())) { status(TransferStatus.FILTER_EMPTY, null); return; }
        if (!pacer.tick(speed.interval())) return;
        if (!from.set() || !to.set()) { status(TransferStatus.NO_TARGET, null); return; }
        var source = ItemTransfer.find(pc, from);
        if (!source.ok()) { status(source.status(), null); return; }
        // From a Simple (Liquid) Storage, or a load balancer that takes it from the storages behind it in turn.
        if (!(source.host() instanceof PcBlockEntity sourcePc) || source.service() != Service.STORAGE
                && source.service() != Service.LIQUID_STORAGE && source.service() != Service.BALANCER) {
            status(TransferStatus.NOT_STORAGE, source.service());
            return;
        }
        var target = ItemTransfer.target(pc, to);
        if (target.problem() != null) { status(target.problem(), target.service()); return; }
        var kinds = kinds();
        var receiver = target.receiver();
        var answer = source.service() == Service.BALANCER
                ? BalancedTransfer.serve(sourcePc, from.port(), sourcePc.loadBalancer(from.port()), Request.TAKE, true,
                        leaf -> leaf.device() instanceof PcBlockEntity storagePc ? takeFrom(storagePc, leaf.port(), leaf.service(), kinds, receiver)
                                : Answer.refuse(TransferStatus.NOT_STORAGE))
                : takeFrom(sourcePc, from.port(), source.service(), kinds, receiver);
        status(answer.done() ? TransferStatus.SENDING : answer.status(), target.service());
    }
    private Answer takeFrom(PcBlockEntity pc, int port, Service service, List<Datum> kinds, DataReceiver receiver) {
        return service == Service.LIQUID_STORAGE ? takeLiquid(pc.liquids(port), kinds, receiver) : takeOne(pc.storage(port), kinds, receiver);
    }
    /** Where this card stands in each storage it takes from: its own turn, kept while the storage is loaded. */
    private final Map<Object, RoundRobin<Datum>> turns = new WeakHashMap<>();
    private RoundRobin<Datum> turn(Object storage) { return turns.computeIfAbsent(storage, s -> new RoundRobin<>()); }
    /**
     * Sends one item of {@code storage} that the filter lets through to {@code receiver}, taking the kinds in turn:
     * the kind after the one sent last goes first, and a kind the receiver refuses is passed over. Answers done, idle
     * when the storage has nothing to send, or full (or "takes no items") when the receiver has no room for what it has.
     */
    private Answer takeOne(ItemStorage storage, List<Datum> kinds, DataReceiver receiver) {
        var turn = turn(storage);
        var held = new ArrayList<Datum>(storage.kinds());
        for (int index = 0; index < storage.kinds(); index++) held.add(Datum.of(storage.kind(index)));
        TransferStatus waiting = null;
        for (int index : turn.order(held)) {
            var kind = held.get(index);
            if (!TransferRule.passes(filterMode, kinds, kind)) continue;
            var item = storage.kind(index);
            if (receiver.offer(item.toStack(1))) {
                storage.extract(item, 1);
                turn.served(kind, index);
                return Answer.DONE;
            }
            if (waiting == null) waiting = receiver.refusal(kind);
        }
        return waiting != null ? Answer.past(waiting) : Answer.refuse(TransferStatus.IDLE);
    }
    /**
     * Sends up to one send of a liquid in {@code liquids} that the filter lets through, as much as {@code receiver}
     * has room for, taking the liquids in turn like the items; the rest stays in the storage.
     */
    private Answer takeLiquid(LiquidStorage liquids, List<Datum> kinds, DataReceiver receiver) {
        var turn = turn(liquids);
        var held = new ArrayList<Datum>(liquids.kinds());
        for (int index = 0; index < liquids.kinds(); index++) held.add(Datum.of(liquids.liquid(index)));
        TransferStatus waiting = null;
        for (int index : turn.order(held)) {
            var kind = held.get(index);
            if (!TransferRule.passes(filterMode, kinds, kind)) continue;
            var liquid = liquids.liquid(index);
            int room = receiver.room(kind, Math.min(LiquidUnits.SEND_MB, liquids.amount(index)));
            if (room > 0) {
                int sent = receiver.offer(kind, room);
                liquids.drain(liquid, sent);
                turn.served(kind, index);
                return Answer.DONE;
            }
            if (waiting == null) waiting = receiver.refusal(kind);
        }
        return waiting != null ? Answer.past(waiting) : Answer.refuse(TransferStatus.IDLE);
    }
    private void status(TransferStatus status, Service service) {
        this.status = status;
        this.statusService = Optional.ofNullable(service);
    }

    public void save(ValueOutput out) {
        from.save(out, "from");
        to.save(out, "to");
        out.putInt("speed", speed.ordinal());
        out.putInt("filter_mode", filterMode.ordinal());
        ContainerHelper.saveAllItems(out.child("filter"), filter.getItems());
    }
    public void load(ValueInput in) {
        from = Endpoint.load(in, "from");
        to = Endpoint.load(in, "to");
        speed = TransferSpeed.byOrdinal(in.getIntOr("speed", TransferSpeed.SIMPLE_MAX.ordinal()));
        filter.getItems().clear();
        ContainerHelper.loadAllItems(in.childOrEmpty("filter"), filter.getItems());
        // Cards saved before modes existed: a filter with items meant only those items, an empty one everything.
        var mode = in.getInt("filter_mode");
        filterMode = mode.isPresent() ? FilterMode.byOrdinal(mode.get()) : FilterMode.fromOldFilter(filter.isEmpty());
    }
}
