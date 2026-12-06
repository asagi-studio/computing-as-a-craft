package com.asagistudio.caac.network.balance;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RoundRobinTest {
    @Test
    public void goesRoundTheRowsInTurn() {
        var turn = new RoundRobin();
        var picked = new ArrayList<Integer>();
        for (int i = 0; i < 7; i++) picked.add(turn.pick(3, row -> true, true));
        assertEquals(List.of(0, 1, 2, 0, 1, 2, 0), picked);
    }

    @Test
    public void aRowThatCannotServeIsPassedOverAndNotMadeUpFor() {
        // Eight rows, the third (2) full: the item after the second's goes to the fourth, and the third is not owed one.
        var turn = new RoundRobin();
        var full = new boolean[8];
        full[2] = true;
        var picked = new ArrayList<Integer>();
        for (int i = 0; i < 4; i++) picked.add(turn.pick(8, row -> !full[row], true));
        assertEquals(List.of(0, 1, 3, 4), picked);
        // With room again, it serves when its turn comes on the next round, not before.
        full[2] = false;
        for (int i = 0; i < 6; i++) picked.add(turn.pick(8, row -> !full[row], true));
        assertEquals(List.of(0, 1, 3, 4, 5, 6, 7, 0, 1, 2), picked);
    }

    @Test
    public void asksEachRowOnceAndNoneWhenAllRefuse() {
        var turn = new RoundRobin();
        turn.pick(4, row -> true, true);
        var asked = new ArrayList<Integer>();
        assertEquals(-1, turn.pick(4, row -> { asked.add(row); return false; }, true));
        assertEquals("from the row after the last one that served, once round", List.of(1, 2, 3, 0), asked);
        assertEquals("a request nobody served leaves the turn where it was", 1, turn.next());
        assertEquals(-1, turn.pick(0, row -> true, true));
    }

    @Test
    public void lookingAheadMovesNothing() {
        var turn = new RoundRobin();
        assertEquals(0, turn.pick(3, row -> true, false));
        assertEquals(0, turn.pick(3, row -> true, false));
        assertEquals(0, turn.next());
        assertEquals(0, turn.pick(3, row -> true, true));
        assertEquals(1, turn.next());
    }
}
