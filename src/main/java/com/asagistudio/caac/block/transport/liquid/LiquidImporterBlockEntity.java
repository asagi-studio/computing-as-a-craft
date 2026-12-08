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
import java.util.HashSet;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Liquid Importer. Every {@link com.asagistudio.caac.network.transfer.TransferSettings#SIMPLE_INTERVAL} ticks
 * it sends up to {@link LiquidUnits#SEND_MB} mB to its destination: first from its buffer, where pipes may pour, then
 * from the block it sticks to (another mod's tank, a cauldron), through that face: the first of its liquids that fits.
 * It takes out only what the destination has room for; the rest stays.
 * It has no application port: a terminal cannot open it, but it answers ping.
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
        if (bufferAmount() == 0 && !holds(tanks)) { status(TransferStatus.IDLE); return; }
        if (!supplied()) return;
        var to = ItemTransfer.target(this, target);
        if (to.problem() != null) { status(to.problem(), Optional.ofNullable(to.service())); return; }
        var receiver = to.receiver();
        var service = Optional.ofNullable(to.service());
        if (!receiver.takesLiquids()) { status(TransferStatus.NO_LIQUIDS, service); return; }
        if (bufferAmount() > 0) {
            var liquid = bufferLiquid();
            int sent = receiver.receiveLiquid(liquid, Math.min(LiquidUnits.SEND_MB, bufferAmount()));
            if (sent > 0) {
                drainBuffer(sent);
                status(TransferStatus.SENDING, service);
                return;
            }
            // The buffer's liquid does not fit: another liquid of the attached block may still go.
        }
        var taken = tanks == null ? null : take(tanks, liquid -> receiver.liquidRoom(liquid, LiquidUnits.SEND_MB),
                liquid -> bufferRoom(liquid, BUFFER_MB));
        if (taken == null) { status(TransferStatus.FULL, service); return; }
        if (taken.isEmpty()) { status(bufferAmount() > 0 ? TransferStatus.FULL : TransferStatus.IDLE, service); return; }
        int sent = send(receiver, taken.resource(), taken.amount());
        // Whatever the destination did not take after all (or more than one send: a block that gives two buckets at a
        // time) waits in the buffer, or, should it not fit, goes back.
        int left = taken.amount() - sent;
        if (left > 0) left -= fillBuffer(taken.resource(), left);
        if (left > 0) putBack(tanks, taken.resource(), left);
        status(TransferStatus.SENDING, service);
    }
    /** Sends {@code amount} mB of {@code liquid} to {@code receiver}, one send at most; answers how much it took. */
    public static int send(DataReceiver receiver, FluidResource liquid, int amount) {
        return receiver.receiveLiquid(liquid, Math.min(LiquidUnits.SEND_MB, amount));
    }
    /**
     * Takes one send out of {@code tanks}: the first liquid it holds that the destination has room for, as {@code room}
     * answers, so a liquid that does not fit does not hold up the next. It takes only the room; but a block that gives
     * whole buckets only (a cauldron) gives nothing so small, and then it takes what the block gives, up to the room and
     * {@code spare} together (what the buffer still holds of that liquid), for the buffer to keep what the destination
     * does not take. Answers {@code null} when no liquid has room, and an empty stack when none comes out.
     */
    public static ResourceStack<FluidResource> take(ResourceHandler<FluidResource> tanks, ToIntFunction<FluidResource> room,
                                                    ToIntFunction<FluidResource> spare) {
        boolean roomy = false;
        var seen = new HashSet<FluidResource>();
        for (int i = 0; i < tanks.size(); i++) {
            var liquid = tanks.getResource(i);
            if (liquid.isEmpty() || tanks.getAmountAsLong(i) <= 0 || !seen.add(liquid)) continue;
            int fits = Math.min(LiquidUnits.SEND_MB, room.applyAsInt(liquid));
            if (fits <= 0) continue;
            roomy = true;
            int taken = extract(tanks, liquid, fits);
            int most = fits + Math.max(0, spare.applyAsInt(liquid));
            if (taken <= 0 && most > fits) taken = extract(tanks, liquid, most);
            if (taken > 0) return new ResourceStack<>(liquid, taken);
        }
        return roomy ? new ResourceStack<>(FluidResource.EMPTY, 0) : null;
    }
    /** Whether the attached block holds any liquid at all. */
    private static boolean holds(ResourceHandler<FluidResource> tanks) {
        if (tanks == null) return false;
        for (int i = 0; i < tanks.size(); i++) if (!tanks.getResource(i).isEmpty() && tanks.getAmountAsLong(i) > 0) return true;
        return false;
    }
    private static void putBack(ResourceHandler<FluidResource> tanks, FluidResource liquid, int amount) {
        try (var tx = Transaction.openRoot()) {
            tanks.insert(liquid, amount, tx);
            tx.commit();
        }
    }
    private static int extract(ResourceHandler<FluidResource> tanks, FluidResource liquid, int most) {
        try (var tx = Transaction.openRoot()) {
            int taken = tanks.extract(liquid, most, tx);
            tx.commit();
            return taken;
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
