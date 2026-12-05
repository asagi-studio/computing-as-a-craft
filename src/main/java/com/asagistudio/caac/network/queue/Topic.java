package com.asagistudio.caac.network.queue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * The one topic of a Simple CraftMQ: events in the order they came, one item each, up to a capacity. Order is kept
 * only among events of the same kind of item: an event may leave before older events of another kind, so a kind whose
 * destination is full does not hold up the rest. Events of one kind that arrive in a row are kept as one run.
 *
 * @param <K> what tells two kinds of item apart
 */
public final class Topic<K> {
    /** {@code count} events of {@code key} in a row. */
    public record Run<K>(K key, int count) {}

    private final int capacity;
    private final List<Run<K>> runs = new ArrayList<>();
    private int size;

    public Topic(int capacity) { this.capacity = capacity; }

    public int capacity() { return capacity; }
    /** How many events wait: the lag of the topic. */
    public int size() { return size; }
    public boolean full() { return size >= capacity; }
    public boolean isEmpty() { return size == 0; }

    /** Adds one event at the end. Answers false, adding nothing, when the topic is full. */
    public boolean offer(K key) {
        if (full()) return false;
        if (!runs.isEmpty() && runs.getLast().key().equals(key)) runs.set(runs.size() - 1, new Run<>(key, runs.getLast().count() + 1));
        else runs.add(new Run<>(key, 1));
        size++;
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

    public int count(K key) {
        int count = 0;
        for (var run : runs) if (run.key().equals(key)) count += run.count();
        return count;
    }

    /** Removes the oldest event of {@code key}. Answers false when there is none. */
    public boolean take(K key) {
        for (int i = 0; i < runs.size(); i++) {
            var run = runs.get(i);
            if (!run.key().equals(key)) continue;
            if (run.count() > 1) {
                runs.set(i, new Run<>(key, run.count() - 1));
            } else {
                runs.remove(i);
                // The runs on either side may now be of the same kind.
                if (i > 0 && i < runs.size() && runs.get(i - 1).key().equals(runs.get(i).key())) {
                    runs.set(i - 1, new Run<>(runs.get(i).key(), runs.get(i - 1).count() + runs.get(i).count()));
                    runs.remove(i);
                }
            }
            size--;
            return true;
        }
        return false;
    }

    /** The runs as they are, oldest first, without copying: for reading the whole topic in one pass. */
    public List<Run<K>> view() { return java.util.Collections.unmodifiableList(runs); }

    /** The events as runs, oldest first, for saving and dropping. */
    public List<Run<K>> runs() { return List.copyOf(runs); }

    /** Replaces the events with {@code saved}, as far as the capacity goes. */
    public void load(List<Run<K>> saved) {
        runs.clear();
        size = 0;
        for (var run : saved) for (int i = 0; i < run.count() && offer(run.key()); i++) { }
    }

    public void clear() {
        runs.clear();
        size = 0;
    }
}
