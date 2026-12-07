package com.asagistudio.caac.block.transport.liquid;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.transport.Importer;
import com.asagistudio.caac.block.transport.LiquidPlateEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Liquid Importer. Every {@link com.asagistudio.caac.network.transfer.TransferSettings#SIMPLE_INTERVAL} ticks
 * it sends up to {@link LiquidUnits#SEND_MB} mB to its destination: first from its buffer, where pipes may pour, then
 * from the block it sticks to (another mod's tank, a cauldron), through that face. It takes out only what the
 * destination has room for; the rest stays. It has no application port: a terminal cannot open it, but it answers ping.
 */
public final class LiquidImporterBlockEntity extends LiquidPlateEntity implements Importer {
    private Endpoint target = Endpoint.NONE;

    public LiquidImporterBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.LIQUID_IMPORTER_ENTITY.get(), pos, state); }

    @Override public int menuKind() { return 6; }
    @Override public String savedTarget() { return target.text(); }
    @Override public int savedApplicationPort() { return target.port(); }
    @Override public Endpoint target() { return target; }
    /** An importer sends data on: it stands in front of a load balancer, never behind one. */
    @Override public boolean requester() { return true; }
    /** Liquid sent here (port 0) joins the buffer while it has room, and goes on like any other. It takes no items. */
    @Override public Optional<DataReceiver> dataReceiver(int port) {
        if (port != 0) return Optional.empty();
        return Optional.of(new DataReceiver() {
            @Override public boolean hasRoom(ItemStack item) { return false; }
            @Override public void receive(ItemStack item) {}
            @Override public boolean takesItems() { return false; }
            @Override public boolean takesLiquids() { return true; }
            @Override public int liquidRoom(FluidResource liquid, int most) { return bufferRoom(liquid, most); }
            @Override public int receiveLiquid(FluidResource liquid, int most) { return fillBuffer(liquid, most); }
        });
    }

    public void setTarget(ServerPlayer player, Ipv4Address destination, int port) { setTarget(player, new Destination.Address(destination), port); }
    @Override public void setTarget(ServerPlayer player, Destination destination, int port) {
        if (port < 0) { message(player, "invalid_port"); return; }
        target = Endpoint.of(destination, port);
        setChanged();
        if (player != null) message(player, "transfer.target_set", destination.text(), Integer.toString(port));
    }

    @Override protected void move() {
        if (!target.set()) { status(TransferStatus.NO_TARGET); return; }
        // Nothing to send, in the buffer or the attached block: the network is not searched at all.
        var tanks = attachedTanks();
        var next = bufferAmount() > 0 ? null : peek(tanks);
        if (bufferAmount() == 0 && next == null) { status(TransferStatus.IDLE); return; }
        if (!supplied()) return;
        var to = ItemTransfer.target(this, target);
        if (to.problem() != null) { status(to.problem(), Optional.ofNullable(to.service())); return; }
        var receiver = to.receiver();
        var service = Optional.ofNullable(to.service());
        if (!receiver.takesLiquids()) { status(TransferStatus.NO_LIQUIDS, service); return; }
        if (bufferAmount() > 0) {
            var liquid = bufferLiquid();
            int sent = receiver.receiveLiquid(liquid, Math.min(LiquidUnits.SEND_MB, bufferAmount()));
            if (sent <= 0) { status(TransferStatus.FULL, service); return; }
            drainBuffer(sent);
            status(TransferStatus.SENDING, service);
            return;
        }
        int room = receiver.liquidRoom(next.resource(), next.amount());
        if (room <= 0) { status(TransferStatus.FULL, service); return; }
        int taken;
        try (var tx = Transaction.openRoot()) {
            taken = tanks.extract(next.resource(), room, tx);
            tx.commit();
        }
        if (taken <= 0) { status(TransferStatus.IDLE); return; }
        int sent = receiver.receiveLiquid(next.resource(), taken);
        // Whatever the destination did not take after all waits in the buffer.
        if (sent < taken) fillBuffer(next.resource(), taken - sent);
        status(TransferStatus.SENDING, service);
    }
    /** The liquid the attached block would give next, and how much of one send, without taking it. */
    private static ResourceStack<FluidResource> peek(ResourceHandler<FluidResource> tanks) {
        if (tanks == null) return null;
        try (var tx = Transaction.openRoot()) {
            return ResourceHandlerUtil.extractFirst(tanks, liquid -> true, LiquidUnits.SEND_MB, tx);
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
