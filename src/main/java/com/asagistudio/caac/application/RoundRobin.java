package com.asagistudio.caac.application;

import java.util.List;

/**
 * Takes kinds out of a storage in turn: after a kind was served, the next try starts at the kind that came after it,
 * so a kind held by the thousand does not keep the others waiting (charcoal, oak log, charcoal, oak log...). A kind the
 * destination refuses is passed over until its next turn. The turn remembers the order as it stood when it served, and
 * goes on at the first kind after the served one that is still held: a served kind that ran out and came back at the
 * end (A, B, C serves B, B runs out and is restocked: A, C, B) still hands the turn to C, and kinds that something else
 * took out in between (A to F, C served, then A, C and D gone: B, E, F) hand it to the next one left (E).
 *
 * @param <K> a kind, compared with {@code equals}
 */
public final class RoundRobin<K> {
    /** The kinds as they stood when one was last served, and which one; empty before any was. */
    private List<K> before = List.of();
    private int served = -1;

    /** The indices of {@code kinds} to try, in turn: the first one still held after the last served first. */
    public int[] order(List<K> kinds) {
        int n = kinds.size();
        var order = new int[n];
        if (n == 0) return order;
        int start = 0;
        for (int step = 1; step <= before.size(); step++) {
            int at = kinds.indexOf(before.get((served + step) % before.size()));
            if (at >= 0) {
                start = at;
                break;
            }
        }
        for (int i = 0; i < n; i++) order[i] = (start + i) % n;
        return order;
    }
    /** The kind at {@code index} of {@code kinds} (as they stood when it was taken) was served. */
    public void served(List<K> kinds, int index) {
        before = List.copyOf(kinds);
        served = index;
    }
}
