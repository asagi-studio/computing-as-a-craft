package com.asagistudio.caac.application;

import com.asagistudio.caac.network.queue.EventMeter;
import com.asagistudio.caac.network.queue.Topic;
import com.asagistudio.caac.network.transfer.ItemReceiver;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple CraftMQ on one PC port: one topic that takes the items sent to its address and port, up to
 * {@link TransferSettings#CRAFTMQ_CAPACITY}, and gives them to the one Simple Consumer that reads it. An item taken
 * out is gone from the queue. The topic stays in the PC when the card is taken out, and drops when the PC breaks.
 */
public final class CraftMq {
    private static final Codec<Topic.Run<ItemResource>> RUN_CODEC = RecordCodecBuilder.create(run -> run.group(
            ItemResource.CODEC.fieldOf("item").forGetter(Topic.Run::key),
            Codec.INT.fieldOf("count").forGetter(Topic.Run::count)).apply(run, Topic.Run::new));

    /** The consumer reading this queue: which PC port it runs on, how it is called, and what it last did. */
    public record Reader(BlockPos pc, int port, String label, TransferStatus status, int unrouted, long seen) {}

    private final Topic<ItemResource> topic = new Topic<>(TransferSettings.CRAFTMQ_CAPACITY);
    private final EventMeter meter = new EventMeter();
    private final Runnable changed;
    private Reader reader;

    public CraftMq(Runnable changed) { this.changed = changed; }

    public Topic<ItemResource> topic() { return topic; }
    public EventMeter meter() { return meter; }

    /** Takes items as data while the topic has room; when it is full, the sender keeps them. */
    public final ItemReceiver receiver = new ItemReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return !topic.full(); }
        @Override public void receive(ItemStack item) {
            if (topic.offer(ItemResource.of(item))) {
                meter.recordIn();
                changed.run();
            }
        }
    };

    /** Takes out the oldest event of {@code kind}, for the consumer that sends it on. */
    public boolean take(ItemResource kind) {
        if (!topic.take(kind)) return false;
        meter.recordOut();
        changed.run();
        return true;
    }

    public void tick(long gameTime) { meter.tick(gameTime, topic.size()); }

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
    /** What the reading consumer did, and how many waiting items none of its routes names. */
    public void report(TransferStatus status, int unrouted) {
        if (reader != null) reader = new Reader(reader.pc(), reader.port(), reader.label(), status, unrouted, reader.seen());
    }
    /** The consumer that reads the queue now, if any read it lately. */
    public Optional<Reader> reader(long gameTime) {
        return reader != null && gameTime - reader.seen() <= TransferSettings.CONSUMER_CLAIM_TICKS ? Optional.of(reader) : Optional.empty();
    }

    public void save(ValueOutput out) {
        var runs = out.list("topic", RUN_CODEC);
        for (var run : topic.runs()) runs.add(run);
    }
    public void load(ValueInput in) {
        topic.load(in.listOrEmpty("topic", RUN_CODEC).stream().toList());
    }
    /** Drops what the topic holds, as stacks, when the PC breaks. */
    public void drop(Level level, BlockPos pos) {
        for (var run : topic.runs()) {
            int left = run.count();
            while (left > 0) {
                int count = Math.min(left, run.key().getMaxStackSize());
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), run.key().toStack(count));
                left -= count;
            }
        }
        topic.clear();
    }
}
