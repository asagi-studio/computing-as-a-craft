package com.asagistudio.caac.application;

import java.util.List;

/**
 * Takes kinds out of a storage in turn: after a kind was served, the next try starts at the kind after it, so a kind
 * held by the thousand does not keep the others waiting (charcoal, oak log, charcoal, oak log...). A kind the
 * destination refuses is passed over until its next turn. When the last served kind has left the storage, the turn
 * goes on from where it stood, which now holds the kind that came after it.
 *
 * @param <K> a kind, compared with {@code equals}
 */
public final class RoundRobin<K> {
    private K last;
    private int lastIndex = -1;

    /** The indices of {@code kinds} to try, in turn: the one after the last served first. */
    public int[] order(List<K> kinds) {
        int n = kinds.size();
        var order = new int[n];
        if (n == 0) return order;
        int at = last == null ? -1 : kinds.indexOf(last);
        int start = at >= 0 ? at + 1 : Math.max(lastIndex, 0);
        for (int i = 0; i < n; i++) order[i] = (start + i) % n;
        return order;
    }
    /** {@code kind}, found at {@code index}, was served. */
    public void served(K kind, int index) {
        last = kind;
        lastIndex = index;
    }
}
