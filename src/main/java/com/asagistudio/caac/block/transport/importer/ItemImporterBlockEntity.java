package com.asagistudio.caac.block.transport.importer;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.transport.ItemPlateEntity;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Item Importer. Every {@link com.asagistudio.caac.network.transfer.TransferSettings#SIMPLE_INTERVAL} ticks
 * it sends one item to its destination, an application that takes data (a Simple Storage, a Simple CraftMQ):
 * first from its buffer, where pipes and hoppers may push items, then from the block it sticks to, through the slots
 * that face offers (a furnace's output from below). When the destination cannot take the item, the item stays where
 * it is and the screen says why. It has no application port: a terminal cannot open it, but it answers ping.
 */
public final class ItemImporterBlockEntity extends ItemPlateEntity implements com.asagistudio.caac.block.transport.Importer {
    private Endpoint target = Endpoint.NONE;

    public ItemImporterBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.IMPORTER_ENTITY.get(), pos, state); }

    @Override public int menuKind() { return 4; }
    @Override public String savedTarget() { return target.text(); }
    @Override public int savedApplicationPort() { return target.port(); }
    /** Where the items go: an address or a name, and a port. */
    @Override public Endpoint target() { return target; }
    /** An importer sends items on: it stands in front of a load balancer, never behind one. */
    @Override public boolean requester() { return true; }
    /** Items sent here (port 0) join the buffer while it has room, and go on like any other. */
    @Override public Optional<com.asagistudio.caac.network.transfer.DataReceiver> dataReceiver(int port) {
        if (port != 0) return Optional.empty();
        return Optional.of(new com.asagistudio.caac.network.transfer.DataReceiver() {
            @Override public boolean hasRoom(ItemStack item) { return buffer.canAddItem(item); }
            @Override public void receive(ItemStack item) { buffer.addItem(item); }
        });
    }

    public void setTarget(ServerPlayer player, com.asagistudio.caac.network.address.Ipv4Address destination, int port) {
        setTarget(player, new Destination.Address(destination), port);
    }
    /** Sets where the items go: an address, or a name looked up each time items move. */
    @Override public void setTarget(ServerPlayer player, Destination destination, int port) {
        if (port < 0) { message(player, "invalid_port"); return; }
        target = Endpoint.of(destination, port);
        setChanged();
        if (player != null) message(player, "transfer.target_set", destination.text(), Integer.toString(port));
    }

    @Override protected void move() {
        if (!target.set()) { status(TransferStatus.NO_TARGET); return; }
        // Nothing to send, in the buffer or the attached block: the network is not searched at all.
        var slots = attachedSlots();
        if (firstBufferSlot() < 0 && peek(slots).isEmpty()) { status(TransferStatus.IDLE); return; }
        if (!supplied()) return;
        var to = ItemTransfer.target(this, target);
        if (to.problem() != null) { status(to.problem(), Optional.ofNullable(to.service())); return; }
        var receiver = to.receiver();
        // A device without applications (a generator, another importer) takes items on port 0 and names no service.
        var service = Optional.ofNullable(to.service());
        if (!receiver.takesItems()) { status(TransferStatus.NO_ITEMS, service); return; }
        int slot = firstBufferSlot();
        if (slot >= 0) {
            var item = buffer.getItem(slot);
            if (!receiver.offer(item)) { status(TransferStatus.FULL, service); return; }
            buffer.removeItem(slot, 1);
            status(TransferStatus.SENDING, service);
            return;
        }
        var next = peek(slots);
        if (next.isEmpty()) { status(TransferStatus.IDLE, service); return; }
        if (!receiver.keepsData() || receiver.hasRoom(next)) {
            try (var tx = Transaction.openRoot()) {
                if (slots.extract(ItemResource.of(next), 1, tx) != 1) { status(TransferStatus.IDLE); return; }
                tx.commit();
            }
            receiver.offer(next);
            status(TransferStatus.SENDING, service);
        } else {
            status(TransferStatus.FULL, service);
        }
    }
    private int firstBufferSlot() {
        for (int slot = 0; slot < buffer.getContainerSize(); slot++) if (!buffer.getItem(slot).isEmpty()) return slot;
        return -1;
    }
    /** The item the attached block would give next, without taking it. */
    private static ItemStack peek(net.neoforged.neoforge.transfer.ResourceHandler<ItemResource> slots) {
        if (slots == null) return ItemStack.EMPTY;
        try (var tx = Transaction.openRoot()) {
            var found = ResourceHandlerUtil.extractFirst(slots, resource -> true, 1, tx);
            return found == null ? ItemStack.EMPTY : found.resource().toStack(1);
        }
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putString("target", savedTarget());
        out.putInt("target_port", target.port());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        target = Endpoint.parse(in.getStringOr("target", ""), in.getIntOr("target_port", 0));
    }
}
