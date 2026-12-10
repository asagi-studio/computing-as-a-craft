package com.asagistudio.caac.application;

import java.util.ArrayList;
import java.util.List;

/**
 * What a Simple Storage or a Simple Liquid Storage holds, counted by kind: each kind once, with how much of it there
 * is. A kind takes no more room than another, and one kind has no limit of its own; the storage stops at
 * {@link #maxKinds()} kinds or {@link #capacity()} in all. At the limit of kinds, the kinds it holds still go in until
 * it is full; a new kind does not. Kinds keep the order they first came in, which is the order the transporter takes
 * them in turn; a kind whose last one leaves drops out of the order.
 *
 * @param <K> a kind: an item with its components, or a liquid
 */
public final class KindCounts<K> {
    private static final class Entry<K> {
        final K kind;
        long amount;
        Entry(K kind, long amount) { this.kind = kind; this.amount = amount; }
    }

    private final int maxKinds;
    private final long capacity;
    private final Runnable changed;
    private final List<Entry<K>> entries = new ArrayList<>();
    private long total;

    public KindCounts(int maxKinds, long capacity, Runnable changed) {
        this.maxKinds = maxKinds;
        this.capacity = capacity;
        this.changed = changed;
    }

    public int maxKinds() { return maxKinds; }
    public long capacity() { return capacity; }
    /** How many kinds it holds. */
    public int size() { return entries.size(); }
    public boolean isEmpty() { return entries.isEmpty(); }
    public K kind(int index) { return entries.get(index).kind; }
    public long amount(int index) { return entries.get(index).amount; }
    /** Everything held, all kinds together. */
    public long total() { return total; }
    /** The kinds, in the order they came in. */
    public List<K> kinds() {
        var kinds = new ArrayList<K>(entries.size());
        for (var entry : entries) kinds.add(entry.kind);
        return kinds;
    }
    public int indexOf(K kind) {
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).kind.equals(kind)) return i;
        return -1;
    }
    public long amountOf(K kind) {
        int index = indexOf(kind);
        return index < 0 ? 0 : entries.get(index).amount;
    }
    /** Whether nothing more goes in: {@link #capacity()} is reached. */
    public boolean full() { return total >= capacity; }
    /** Whether no new kind goes in: {@link #maxKinds()} kinds are held. */
    public boolean kindsFull() { return entries.size() >= maxKinds; }

    /** How much of {@code kind} goes in now: nothing for a new kind once the kinds are full. */
    public long room(K kind) {
        if (indexOf(kind) < 0 && kindsFull()) return 0;
        return Math.max(0, capacity - total);
    }
    /** Puts in up to {@code most} of {@code kind}, as much as there is room for; answers how much went in. */
    public long add(K kind, long most) {
        long added = Math.min(Math.max(0, most), room(kind));
        if (added == 0) return 0;
        int index = indexOf(kind);
        if (index < 0) entries.add(new Entry<>(kind, added));
        else entries.get(index).amount += added;
        total += added;
        changed.run();
        return added;
    }
    /** Takes out up to {@code most} of {@code kind}; answers how much came out. */
    public long remove(K kind, long most) {
        int index = indexOf(kind);
        if (index < 0 || most <= 0) return 0;
        var entry = entries.get(index);
        long removed = Math.min(most, entry.amount);
        entry.amount -= removed;
        total -= removed;
        if (entry.amount == 0) entries.remove(index);
        changed.run();
        return removed;
    }
    /**
     * Makes {@code index} hold {@code amount} of {@code kind}, beyond the limits: for loading a save and for tests.
     * An index past the end adds the kind (or adds to it when it is held already); an amount of 0 takes the kind out.
     */
    public void set(int index, K kind, long amount) {
        if (index < entries.size()) {
            total -= entries.get(index).amount;
            entries.remove(index);
        }
        if (amount > 0) {
            int same = indexOf(kind);
            if (same >= 0) entries.get(same).amount += amount;
            else entries.add(Math.min(index, entries.size()), new Entry<>(kind, amount));
            total += amount;
        }
        changed.run();
    }
    public void clear() {
        entries.clear();
        total = 0;
        changed.run();
    }
}
