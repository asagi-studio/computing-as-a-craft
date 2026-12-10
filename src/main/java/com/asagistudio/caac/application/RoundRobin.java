package com.asagistudio.caac.application;

import java.util.List;

/**
 * Takes kinds out of a storage in turn: after a kind was served, the next try starts at the kind that came after it,
 * so a kind held by the thousand does not keep the others waiting (charcoal, oak log, charcoal, oak log...). A kind the
 * destination refuses is passed over until its next turn. The turn remembers which kind was next when it served, so a
 * served kind that ran out and came back at the end of the order (A, B, C serves B, B runs out and is restocked: A, C,
 * B) still hands the turn to C. When that kind has left, the turn goes on after the last served kind, or from where it
 * stood.
 *
 * @param <K> a kind, compared with {@code equals}
 */
public final class RoundRobin<K> {
    private K last, next;
    private int lastIndex = -1;

    /** The indices of {@code kinds} to try, in turn: the one that was next after the last served first. */
    public int[] order(List<K> kinds) {
        int n = kinds.size();
        var order = new int[n];
        if (n == 0) return order;
        int start;
        int at = next == null ? -1 : kinds.indexOf(next);
        if (at >= 0) start = at;
        else {
            at = last == null ? -1 : kinds.indexOf(last);
            start = at >= 0 ? at + 1 : Math.max(lastIndex, 0);
        }
        for (int i = 0; i < n; i++) order[i] = (start + i) % n;
        return order;
    }
    /** The kind at {@code index} of {@code kinds} (as they stood when it was taken) was served. */
    public void served(List<K> kinds, int index) {
        last = kinds.get(index);
        next = kinds.size() > 1 ? kinds.get((index + 1) % kinds.size()) : null;
        lastIndex = index;
    }
}
