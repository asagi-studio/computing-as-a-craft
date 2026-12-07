package com.asagistudio.caac.network.balance;

import java.util.function.IntPredicate;

/**
 * Whose turn it is among a load balancer's rows. Each request starts at the row after the one that last served and
 * goes round once; a row that cannot serve is passed over for this request only, and is not made up for later (when
 * the third row is full, the next item goes to the fourth, and the third serves again on the next round).
 */
public final class RoundRobin {
    private int next;

    /** The row the next request is offered first. */
    public int next() { return next; }

    /**
     * Offers the request to the rows from the cursor on, each at most once, until {@code serves} accepts it. Answers
     * that row, or -1 when none accepts. With {@code advance} the cursor moves to the row after it; without, nothing
     * changes (a look ahead: "would anyone take this?").
     */
    public int pick(int rows, IntPredicate serves, boolean advance) {
        if (rows <= 0) return -1;
        int start = Math.floorMod(next, rows);
        for (int i = 0; i < rows; i++) {
            int row = (start + i) % rows;
            if (!serves.test(row)) continue;
            if (advance) next = (row + 1) % rows;
            return row;
        }
        return -1;
    }
}
