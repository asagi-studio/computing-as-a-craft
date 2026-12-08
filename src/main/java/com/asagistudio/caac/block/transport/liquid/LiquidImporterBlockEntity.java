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
        var taken = tanks == null ? null : importFrom(tanks, receiver, buffer);
        if (taken == null) { status(TransferStatus.FULL, service); return; }
        if (taken.amount() <= 0) { status(bufferAmount() > 0 ? TransferStatus.FULL : TransferStatus.IDLE, service); return; }
        status(TransferStatus.SENDING, service);
    }
    /**
     * Sends one send of the attached block's liquid ({@code tanks}) to {@code receiver}, by way of {@code buffer} (slot
     * 0) when it can hold the liquid; see {@link #take}. Answers what came out of the block, as {@link #take} does.
     */
    public static Taken importFrom(ResourceHandler<FluidResource> tanks, DataReceiver receiver, ResourceHandler<FluidResource> buffer) {
        var taken = take(tanks, liquid -> receiver.liquidRoom(liquid, LiquidUnits.SEND_MB), buffer);
        if (taken == null || taken.amount() <= 0) return taken;
        if (taken.buffered()) {
            // It came out into the buffer: one send goes on from there, and the rest waits in the buffer.
            var liquid = buffer.getResource(0);
            int sent = send(receiver, liquid, (int) buffer.getAmountAsLong(0));
            try (var tx = Transaction.openRoot()) { buffer.extract(0, liquid, sent, tx); tx.commit(); }
        } else {
            // It came out past a buffer that holds another liquid: no more than the destination has room for.
            int left = taken.amount() - send(receiver, taken.liquid(), taken.amount());
            if (left > 0) putBack(tanks, taken.liquid(), left);
        }
        return taken;
    }
    /**
     * What {@link #take} took out of the attached block: {@code buffered} when it went straight into the buffer (in the
     * same transaction, so none of it is ever between the block and the buffer).
     */
    public record Taken(FluidResource liquid, int amount, boolean buffered) {
        static final Taken NOTHING = new Taken(FluidResource.EMPTY, 0, false);
    }
    /** Sends {@code amount} mB of {@code liquid} to {@code receiver}, one send at most; answers how much it took. */
    public static int send(DataReceiver receiver, FluidResource liquid, int amount) {
        return receiver.receiveLiquid(liquid, Math.min(LiquidUnits.SEND_MB, amount));
    }
    /**
     * Takes one send out of {@code tanks}: the first liquid it holds that the destination has room for, as {@code room}
     * answers, so a liquid that does not fit does not hold up the next. It takes only the room; but a block that gives
     * whole buckets only (a cauldron) gives nothing so small, and then it takes what the block gives, up to the room and
     * what the buffer has room for together, for the buffer to keep what the destination does not take.
     * <p>
     * When {@code buffer} (slot 0) can take the liquid, what comes out goes into it in the same transaction: it is
     * never out of the block and not yet in the buffer, so nothing that happens when the taking is committed (another
     * mod's pipe filling the buffer) can leave it nowhere to go. Past a buffer holding another liquid it takes no more
     * than the room. Answers {@code null} when no liquid has room, and {@link Taken#NOTHING} when none comes out.
     */
    public static Taken take(ResourceHandler<FluidResource> tanks, ToIntFunction<FluidResource> room, ResourceHandler<FluidResource> buffer) {
        boolean roomy = false;
        var seen = new HashSet<FluidResource>();
        for (int i = 0; i < tanks.size(); i++) {
            var liquid = tanks.getResource(i);
            if (liquid.isEmpty() || tanks.getAmountAsLong(i) <= 0 || !seen.add(liquid)) continue;
            int fits = Math.min(LiquidUnits.SEND_MB, room.applyAsInt(liquid));
            if (fits <= 0) continue;
            roomy = true;
            int spare;
            try (var tx = Transaction.openRoot()) { spare = buffer.insert(0, liquid, Integer.MAX_VALUE, tx); }
            try (var tx = Transaction.openRoot()) {
                int taken = tanks.extract(liquid, spare > 0 ? Math.min(fits, spare) : fits, tx);
                // A block that gives whole buckets (or more) at a time: the fewest buckets it gives, while the buffer has room.
                for (int most = LiquidUnits.SEND_MB; taken <= 0 && most <= spare; most += LiquidUnits.SEND_MB)
                    if (most > fits) taken = tanks.extract(liquid, most, tx);
                if (taken <= 0) continue;
                if (spare > 0 && buffer.insert(0, liquid, taken, tx) != taken) continue;
                tx.commit();
                return new Taken(liquid, taken, spare > 0);
            }
        }
        return roomy ? Taken.NOTHING : null;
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
