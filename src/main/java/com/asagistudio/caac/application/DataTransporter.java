package com.asagistudio.caac.application;

import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.FilterMode;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.Pacer;
import com.asagistudio.caac.network.transfer.TransferRule;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferSpeed;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple Data Transporter on one PC port: takes items out of a Simple Storage at "From" and sends them to "To" (a
 * Simple Storage, a Simple CraftMQ or a Simple Item Exporter), one at a time at its speed. The filter lets through only
 * the kinds it shows, or everything while it is empty. When the destination keeps data and has no room, nothing is
 * taken; an exporter is sent to without asking, and drops what it cannot hold. Its settings stay in the PC when the
 * card is taken out.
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

    public void tick(PcBlockEntity pc, boolean powered) {
        if (!powered) { status(TransferStatus.NO_POWER, null); return; }
        if (!speed.moves()) { status(TransferStatus.STOPPED, null); return; }
        if (TransferRule.filterEmptyStops(filterMode, filter.isEmpty())) { status(TransferStatus.FILTER_EMPTY, null); return; }
        if (!pacer.tick(speed.interval())) return;
        if (!from.set() || !to.set()) { status(TransferStatus.NO_TARGET, null); return; }
        var source = ItemTransfer.find(pc, from.address().get(), from.port());
        if (!source.ok()) { status(source.status(), null); return; }
        if (!(source.host() instanceof PcBlockEntity storagePc) || source.service() != Service.STORAGE) {
            status(TransferStatus.NOT_STORAGE, source.service());
            return;
        }
        var target = ItemTransfer.target(pc, to.address(), to.port());
        if (target.problem() != null) { status(target.problem(), target.service()); return; }
        var kinds = new ArrayList<ItemResource>();
        for (var stack : filter.getItems()) if (!stack.isEmpty()) kinds.add(ItemResource.of(stack));
        var volume = storagePc.storage(from.port());
        boolean waiting = false;
        for (int slot = 0; slot < volume.getContainerSize(); slot++) {
            var stack = volume.getItem(slot);
            if (stack.isEmpty() || !TransferRule.passes(filterMode, kinds, ItemResource.of(stack))) continue;
            var one = stack.copyWithCount(1);
            if (target.receiver().offer(one)) {
                volume.removeItem(slot, 1);
                status(TransferStatus.SENDING, target.service());
                return;
            }
            waiting = true;
        }
        status(waiting ? TransferStatus.FULL : TransferStatus.IDLE, target.service());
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
