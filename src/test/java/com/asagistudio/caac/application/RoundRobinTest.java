package com.asagistudio.caac.application;

import static org.junit.Assert.assertArrayEquals;

import java.util.List;
import org.junit.Test;

/** Taking kinds in turn: charcoal, oak log, charcoal, oak log... however much charcoal there is. */
public final class RoundRobinTest {
    @Test
    public void startsAtTheFirstKind() {
        assertArrayEquals(new int[] {0, 1, 2}, new RoundRobin<String>().order(List.of("charcoal", "oak_log", "coal")));
        assertArrayEquals(new int[0], new RoundRobin<String>().order(List.of()));
    }

    @Test
    public void theKindAfterTheLastServedGoesFirst() {
        var turn = new RoundRobin<String>();
        var kinds = List.of("charcoal", "oak_log");
        turn.served("charcoal", 0);
        assertArrayEquals(new int[] {1, 0}, turn.order(kinds));
        turn.served("oak_log", 1);
        assertArrayEquals(new int[] {0, 1}, turn.order(kinds));
    }

    @Test
    public void aRefusedKindIsPassedOverAndTheTurnGoesOn() {
        // Three kinds; the destination refuses oak_log. After charcoal, oak_log is tried, refused, and coal is served.
        var turn = new RoundRobin<String>();
        var kinds = List.of("charcoal", "oak_log", "coal");
        turn.served("charcoal", 0);
        var order = turn.order(kinds);
        assertArrayEquals(new int[] {1, 2, 0}, order);
        turn.served("coal", 2);
        assertArrayEquals(new int[] {0, 1, 2}, turn.order(kinds));
    }

    @Test
    public void whenTheLastServedKindLeavesTheTurnStaysWhereItWas() {
        var turn = new RoundRobin<String>();
        turn.served("oak_log", 1);
        // oak_log ran out and left: coal now stands where it stood, and goes next.
        assertArrayEquals(new int[] {1, 0}, turn.order(List.of("charcoal", "coal")));
        // Fewer kinds than where it stood: it wraps round.
        assertArrayEquals(new int[] {0}, turn.order(List.of("charcoal")));
    }
}
