package com.asagistudio.caac.application;

import com.asagistudio.caac.network.queue.EventMeter;
import com.asagistudio.caac.network.queue.Topic;
import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.Datum;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple CraftMQ on one PC port: one topic that takes the data sent to its address and port, items and liquid
 * alike, up to {@link TransferSettings#CRAFTMQ_CAPACITY} items' worth (1,000 mB of liquid count as one item), and gives
 * it to the one Simple Consumer that reads it. Data taken out is gone from the queue. The topic stays in the PC when
 * the card is taken out; when the PC breaks its items drop, and its liquid is lost.
 */
public final class CraftMq {
    /** The consumer reading this queue: which PC port it runs on, how it is called, and what it last did. */
    public record Reader(BlockPos pc, int port, String label, TransferStatus status, long unrouted, long seen) {}

    private final Topic<Datum> topic = new Topic<>((long) TransferSettings.CRAFTMQ_CAPACITY * LiquidUnits.ITEM_WEIGHT, Datum::weight);
    private final EventMeter meter = new EventMeter();
    private final Runnable changed;
    private Reader reader;

    public CraftMq(Runnable changed) { this.changed = changed; }

    public Topic<Datum> topic() { return topic; }
    public EventMeter meter() { return meter; }
    /** How many items' worth wait, rounded up, for the lag graph: a little liquid still shows. */
    public int lagUnits() { return (int) ((topic.size() + LiquidUnits.ITEM_WEIGHT - 1) / LiquidUnits.ITEM_WEIGHT); }

    /** Takes data while the topic has room; when it is full, the sender keeps it. */
    public final DataReceiver receiver = new DataReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return topic.room(Datum.of(ItemResource.of(item))) >= 1; }
        @Override public void receive(ItemStack item) { put(Datum.of(ItemResource.of(item)), 1); }
        @Override public boolean takesLiquids() { return true; }
        @Override public int liquidRoom(FluidResource liquid, int most) { return Math.min(most, topic.room(Datum.of(liquid))); }
        @Override public int receiveLiquid(FluidResource liquid, int most) {
            int amount = liquidRoom(liquid, most);
            return amount > 0 && put(Datum.of(liquid), amount) ? amount : 0;
        }
    };
    private boolean put(Datum datum, int amount) {
        if (!topic.offer(datum, amount)) return false;
        meter.recordIn();
        changed.run();
        return true;
    }

    /** Takes out the oldest event of {@code kind}, for the consumer that sends it on. */
    public boolean take(Datum kind) { return take(kind, 1) == 1; }
    /** Takes out up to {@code most} of the oldest {@code kind} (items, or mB of liquid): one event. Answers how much. */
    public int take(Datum kind, int most) {
        int taken = topic.take(kind, most);
        if (taken == 0) return 0;
        meter.recordOut();
        changed.run();
        return taken;
    }

    public void tick(long gameTime) { meter.tick(gameTime, lagUnits()); }

    /**
     * Lets the consumer on {@code port} of the PC at {@code pc} read this queue, unless another one read it within
     * {@link TransferSettings#CONSUMER_CLAIM_TICKS}: one queue has one consumer.
     */
    public boolean claim(BlockPos pc, int port, String label, long gameTime) {
        if (reader != null && !(reader.pc().equals(pc) && reader.port() == port)
                && gameTime - reader.seen() <= TransferSettings.CONSUMER_CLAIM_TICKS) return false;
        var status = reader != null && reader.pc().equals(pc) && reader.port() == port ? reader.status() : TransferStatus.IDLE;
        reader = new Reader(pc.immutable(), port, label, status, reader == null ? 0 : reader.unrouted(), gameTime);
        return true;
    }
    /** What the reading consumer did, and how much of the waiting data (its weight) none of its routes names. */
    public void report(TransferStatus status, long unrouted) {
        if (reader != null) reader = new Reader(reader.pc(), reader.port(), reader.label(), status, unrouted, reader.seen());
    }
    /** The consumer that reads the queue now, if any read it lately. */
    public Optional<Reader> reader(long gameTime) {
        return reader != null && gameTime - reader.seen() <= TransferSettings.CONSUMER_CLAIM_TICKS ? Optional.of(reader) : Optional.empty();
    }

    public void save(ValueOutput out) {
        var runs = out.list("topic", Datum.Amount.CODEC);
        for (var run : topic.runs()) runs.add(new Datum.Amount(run.key(), run.count()));
    }
    public void load(ValueInput in) {
        topic.load(in.listOrEmpty("topic", Datum.Amount.CODEC).stream().map(run -> new Topic.Run<>(run.datum(), run.amount())).toList());
    }
    /** Drops the items the topic holds, as stacks, when the PC breaks. Liquid cannot drop: it is lost. */
    public void drop(Level level, BlockPos pos) {
        for (var run : topic.runs()) {
            if (!(run.key() instanceof Datum.Item item)) continue;
            int left = run.count();
            while (left > 0) {
                int count = Math.min(left, item.resource().getMaxStackSize());
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), item.resource().toStack(count));
                left -= count;
            }
        }
        topic.clear();
    }
}
