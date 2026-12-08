package com.asagistudio.caac.block.machine.hand;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Eight turns crush one material; a turn without a material or room for the dust does not move the crank. */
public class HandCrankTest {
    @Test
    public void eightTurnsCrushOne() {
        var crank = new HandCrank();
        for (int i = 1; i < HandCrank.TURNS; i++) {
            assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true));
            assertEquals(i, crank.turns());
        }
        assertEquals(HandCrank.Turn.FINISHED, crank.turn(true, true));
        assertEquals("The next material starts from nothing", 0, crank.turns());
        assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true));
        assertEquals(1, crank.turns());
    }

    @Test
    public void aFullResultDoesNotTurn() {
        var crank = new HandCrank();
        crank.turn(true, true);
        crank.turn(true, true);
        assertEquals(HandCrank.Turn.FULL, crank.turn(true, false));
        assertEquals("The turns so far stay", 2, crank.turns());
    }

    @Test
    public void nothingToCrushDoesNotTurn() {
        var crank = new HandCrank();
        assertEquals(HandCrank.Turn.NOTHING, crank.turn(false, true));
        assertEquals(HandCrank.Turn.NOTHING, crank.turn(false, false));
        assertEquals(0, crank.turns());
    }

    @Test
    public void savedTurnsStayInRange() {
        var crank = new HandCrank();
        crank.load(5);
        assertEquals(5, crank.turns());
        crank.load(99);
        assertEquals(HandCrank.TURNS - 1, crank.turns());
        crank.load(-3);
        assertEquals(0, crank.turns());
        crank.load(3);
        crank.reset();
        assertEquals(0, crank.turns());
    }
}
