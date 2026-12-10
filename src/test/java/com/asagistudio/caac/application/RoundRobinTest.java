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
        turn.served(kinds, 0);
        assertArrayEquals(new int[] {1, 0}, turn.order(kinds));
        turn.served(kinds, 1);
        assertArrayEquals(new int[] {0, 1}, turn.order(kinds));
    }

    @Test
    public void aRefusedKindIsPassedOverAndTheTurnGoesOn() {
        // Three kinds; the destination refuses oak_log. After charcoal, oak_log is tried, refused, and coal is served.
        var turn = new RoundRobin<String>();
        var kinds = List.of("charcoal", "oak_log", "coal");
        turn.served(kinds, 0);
        assertArrayEquals(new int[] {1, 2, 0}, turn.order(kinds));
        turn.served(kinds, 2);
        assertArrayEquals(new int[] {0, 1, 2}, turn.order(kinds));
    }

    @Test
    public void aServedKindRestockedAtTheEndStillHandsTheTurnOn() {
        // A, B, C: B is served and runs out; an importer brings B back, now last: A, C, B. C goes next, not A.
        var turn = new RoundRobin<String>();
        turn.served(List.of("A", "B", "C"), 1);
        assertArrayEquals(new int[] {1, 2, 0}, turn.order(List.of("A", "C", "B")));
    }

    @Test
    public void whenTheNextKindLeavesTheTurnGoesOnAfterTheLastServed() {
        var turn = new RoundRobin<String>();
        turn.served(List.of("A", "B", "C"), 0);
        // B, which was next, ran out: C comes after A.
        assertArrayEquals(new int[] {1, 0}, turn.order(List.of("A", "C")));
    }

    @Test
    public void whenBothLeaveTheTurnGoesToTheNextKindLeft() {
        var turn = new RoundRobin<String>();
        turn.served(List.of("charcoal", "oak_log", "coal"), 1);
        // oak_log and coal both left; dirt came in at the end: after coal came charcoal again.
        assertArrayEquals(new int[] {0, 1}, turn.order(List.of("charcoal", "dirt")));
        // Something else took A, C and D after C was served: E is next, not F.
        turn.served(List.of("A", "B", "C", "D", "E", "F"), 2);
        assertArrayEquals(new int[] {1, 2, 0}, turn.order(List.of("B", "E", "F")));
        // Every kind it knew left: it starts at the first.
        assertArrayEquals(new int[] {0, 1}, turn.order(List.of("X", "Y")));
    }
}
