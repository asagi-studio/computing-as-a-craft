package com.asagistudio.caac.network.queue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * The one topic of a Simple CraftMQ: events in the order they came, up to a capacity. Order is kept only among events
 * of the same kind: an event may leave before older events of another kind, so a kind whose destination is full does
 * not hold up the rest. Events of one kind that arrive in a row are kept as one run.
 *
 * <p>Each kind has a weight: how much of the capacity one of its units takes. An item is one unit weighing 1,000; a
 * liquid's unit is one mB weighing 1, so 1,000 mB take as much room as one item and the capacity counts both.
 *
 * @param <K> what tells two kinds apart
 */
public final class Topic<K> {
    /** {@code count} units of {@code key} in a row: items, or mB of a liquid. */
    public record Run<K>(K key, int count) {}

    private final long capacity;
    private final ToIntFunction<K> weight;
    private final List<Run<K>> runs = new ArrayList<>();
    private long size;

    /** A topic where every unit weighs 1: {@code capacity} events. */
    public Topic(int capacity) { this(capacity, key -> 1); }
    /** A topic of {@code capacity} weight, each unit of a kind weighing {@code weight}. */
    public Topic(long capacity, ToIntFunction<K> weight) {
        this.capacity = capacity;
        this.weight = weight;
    }

    public long capacity() { return capacity; }
    /** How much of the capacity waits: the lag of the topic. */
    public long size() { return size; }
    public boolean full() { return size >= capacity; }
    public boolean isEmpty() { return size == 0; }
    /** How many units of {@code key} still fit. */
    public int room(K key) { return (int) Math.min(Integer.MAX_VALUE, Math.max(0, capacity - size) / weight.applyAsInt(key)); }

    /** Adds one unit at the end. Answers false, adding nothing, when it does not fit. */
    public boolean offer(K key) { return offer(key, 1); }
    /** Adds {@code count} units of {@code key} at the end. Answers false, adding nothing, when they do not all fit. */
    public boolean offer(K key, int count) {
        if (count <= 0 || room(key) < count) return false;
        if (!runs.isEmpty() && runs.getLast().key().equals(key)) runs.set(runs.size() - 1, new Run<>(key, runs.getLast().count() + count));
        else runs.add(new Run<>(key, count));
        size += (long) count * weight.applyAsInt(key);
        return true;
    }

    /** The oldest event: what goes next when its destination takes it. */
    public Optional<K> head() { return runs.isEmpty() ? Optional.empty() : Optional.of(runs.getFirst().key()); }

    /** Each kind once, in the order of its oldest event. */
    public List<K> kinds() {
        var kinds = new LinkedHashSet<K>();
        for (var run : runs) kinds.add(run.key());
        return List.copyOf(kinds);
    }

    /** How many units of {@code key} wait. */
    public int count(K key) {
        int count = 0;
        for (var run : runs) if (run.key().equals(key)) count += run.count();
        return count;
    }

    /** Removes the oldest unit of {@code key}. Answers false when there is none. */
    public boolean take(K key) { return take(key, 1) == 1; }
    /** Removes up to {@code most} of the oldest units of {@code key}; answers how many it removed. */
    public int take(K key, int most) {
        if (most <= 0) return 0;
        int first = 0;
        while (first < runs.size() && !runs.get(first).key().equals(key)) first++;
        if (first == runs.size()) return 0;
        // One pass from the first run of the kind: runs taken whole drop out, and the runs that come together where
        // they were join. Removing them one by one would shift the rest of the list each time, and a topic of many
        // short runs (a little water, a little lava, again and again) would stall the server.
        int taken = 0, write = first;
        for (int read = first; read < runs.size(); read++) {
            var run = runs.get(read);
            if (taken < most && run.key().equals(key)) {
                int part = Math.min(run.count(), most - taken);
                taken += part;
                if (part == run.count()) continue;
                run = new Run<>(key, run.count() - part);
            }
            if (write > 0 && runs.get(write - 1).key().equals(run.key())) {
                runs.set(write - 1, new Run<>(run.key(), runs.get(write - 1).count() + run.count()));
            } else {
                runs.set(write++, run);
            }
        }
        runs.subList(write, runs.size()).clear();
        size -= (long) taken * weight.applyAsInt(key);
        return taken;
    }

    /** How much of the capacity the units of {@code run} take. */
    public long weightOf(Run<K> run) { return (long) run.count() * weight.applyAsInt(run.key()); }

    /** The runs as they are, oldest first, without copying: for reading the whole topic in one pass. */
    public List<Run<K>> view() { return java.util.Collections.unmodifiableList(runs); }

    /** The events as runs, oldest first, for saving and dropping. */
    public List<Run<K>> runs() { return List.copyOf(runs); }

    /** Replaces the events with {@code saved}, as far as the capacity goes. */
    public void load(List<Run<K>> saved) {
        clear();
        for (var run : saved) {
            int count = Math.min(run.count(), room(run.key()));
            if (count > 0) offer(run.key(), count);
        }
    }

    public void clear() {
        runs.clear();
        size = 0;
    }
}
