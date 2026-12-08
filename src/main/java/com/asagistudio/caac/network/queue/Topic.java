package com.asagistudio.caac.network.queue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
    /** How many units of each kind wait, kept up as runs come and go, so a consumer need not count the runs. */
    private final Map<K, Long> totals = new HashMap<>();
    private long size;
    /** How many runs it has read, all told: for tests that a send reads only what it needs, not the whole topic. */
    private long runsRead;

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
        totals.merge(key, (long) count, Long::sum);
        size += (long) count * weight.applyAsInt(key);
        return true;
    }

    /** The oldest event: what goes next when its destination takes it. */
    public Optional<K> head() { return runs.isEmpty() ? Optional.empty() : Optional.of(runs.getFirst().key()); }

    /** Each kind once, in the order of its oldest event. It reads the runs only until it has met every kind. */
    public List<K> kinds() {
        var kinds = new LinkedHashSet<K>();
        for (int i = 0; i < runs.size() && kinds.size() < totals.size(); i++, runsRead++) kinds.add(runs.get(i).key());
        return List.copyOf(kinds);
    }

    /** How many units of {@code key} wait. */
    public int count(K key) { return (int) Math.min(Integer.MAX_VALUE, totals.getOrDefault(key, 0L)); }
    /** How many runs it has read so far, all told. */
    long runsRead() { return runsRead; }
    /** How many units of each kind wait, without reading the runs. */
    public Map<K, Long> totals() { return Collections.unmodifiableMap(totals); }

    /** Removes the oldest unit of {@code key}. Answers false when there is none. */
    public boolean take(K key) { return take(key, 1) == 1; }
    /** Removes up to {@code most} of the oldest units of {@code key}; answers how many it removed. */
    public int take(K key, int most) {
        if (most <= 0) return 0;
        int first = 0;
        while (first < runs.size() && !runs.get(first).key().equals(key)) { first++; runsRead++; }
        if (first == runs.size()) return 0;
        // One pass from the first run of the kind to where the taking ends: runs taken whole drop out, and the runs
        // that come together where they were join. The rest of the list moves up once, in one block. Removing the runs
        // one by one would shift the rest of the list each time, and a topic of many short runs (a little water, a
        // little lava, again and again) would stall the server.
        int taken = 0, write = first, read = first;
        for (; read < runs.size() && taken < most; read++, runsRead++) {
            var run = runs.get(read);
            if (run.key().equals(key)) {
                int part = Math.min(run.count(), most - taken);
                taken += part;
                if (part == run.count()) continue;
                run = new Run<>(key, run.count() - part);
            }
            write = keep(write, run);
        }
        // The first run left untouched may join the last one kept.
        if (read < runs.size() && write > 0 && write < read && runs.get(write - 1).key().equals(runs.get(read).key())) {
            write = keep(write, runs.get(read++));
        }
        runs.subList(write, read).clear();
        long left = totals.get(key) - taken;
        if (left == 0) totals.remove(key);
        else totals.put(key, left);
        size -= (long) taken * weight.applyAsInt(key);
        return taken;
    }
    /** Puts {@code run} at {@code write}, joining it to the run before when they are of one kind; answers the next place. */
    private int keep(int write, Run<K> run) {
        if (write > 0 && runs.get(write - 1).key().equals(run.key())) {
            runs.set(write - 1, new Run<>(run.key(), runs.get(write - 1).count() + run.count()));
            return write;
        }
        runs.set(write, run);
        return write + 1;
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
        totals.clear();
        size = 0;
    }
}
