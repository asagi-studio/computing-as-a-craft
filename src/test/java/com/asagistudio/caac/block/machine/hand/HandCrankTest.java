package com.asagistudio.caac.block.machine.hand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * A crank works one material in its turns; a turn without a material or room for the result does not move it; a click
 * while a turn is still going is not taken; and the crank and a press's head move at an even speed through each turn.
 */
public class HandCrankTest {
    private static final int C = HandCrank.COOLDOWN;

    @Test
    public void eightTurnsCrushOne() {
        var crank = new HandCrank(8);
        long now = 100;
        for (int i = 1; i < 8; i++, now += C) {
            assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true, now));
            assertEquals(i, crank.turns());
        }
        assertEquals(HandCrank.Turn.FINISHED, crank.turn(true, true, now));
        assertEquals("The next material starts from nothing", 0, crank.turns());
        assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true, now + C));
        assertEquals(1, crank.turns());
    }

    @Test
    public void fourTurnsPressOne() {
        var crank = new HandCrank(4);
        for (int i = 0; i < 3; i++) assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true, i * C));
        assertEquals(HandCrank.Turn.FINISHED, crank.turn(true, true, 3 * C));
    }

    @Test
    public void aTurnTakesHalfASecond() {
        var crank = new HandCrank(4);
        assertEquals(10, C);
        assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true, 0));
        // Holding the button clicks every 4 ticks: those during the turn are not taken and change nothing.
        assertEquals(HandCrank.Turn.BUSY, crank.turn(true, true, 4));
        assertEquals(HandCrank.Turn.BUSY, crank.turn(true, true, C - 1));
        assertEquals(1, crank.turns());
        assertEquals(HandCrank.Turn.TURNED, crank.turn(true, true, C));
        assertEquals(2, crank.turns());
        // A busy crank says nothing, even with nothing to work.
        assertEquals(HandCrank.Turn.BUSY, crank.turn(false, true, C + 1));
    }

    @Test
    public void onlyTheEndOfATurnKeepsAClick() {
        var crank = new HandCrank(8);
        crank.turn(true, true, 0);
        assertFalse(crank.queueable(C - HandCrank.QUEUE - 1));
        assertTrue(crank.queueable(C - HandCrank.QUEUE));
        assertTrue(crank.queueable(C - 1));
        assertFalse("Done, a click turns it at once", crank.queueable(C));
        assertEquals(C, crank.endsAt());
        // Holding the button clicks every 4 ticks: one of them always comes in the last ticks of a turn.
        assertTrue(HandCrank.QUEUE >= 4);
    }

    @Test
    public void aFullResultDoesNotTurn() {
        var crank = new HandCrank(8);
        crank.turn(true, true, 0);
        crank.turn(true, true, C);
        assertEquals(HandCrank.Turn.FULL, crank.turn(true, false, 2 * C));
        assertEquals("The turns so far stay", 2, crank.turns());
        assertEquals("A turn that did not move does not wait", HandCrank.Turn.TURNED, crank.turn(true, true, 2 * C));
    }

    @Test
    public void nothingToWorkDoesNotTurn() {
        var crank = new HandCrank(8);
        assertEquals(HandCrank.Turn.NOTHING, crank.turn(false, true, 0));
        assertEquals(HandCrank.Turn.NOTHING, crank.turn(false, false, 0));
        assertEquals(0, crank.turns());
    }

    @Test
    public void theCrankGoesAQuarterRoundAtAnEvenSpeed() {
        var crank = new HandCrank(4);
        assertEquals("Before any turn it stands still", 0, crank.angle(0), 0.001);
        crank.turn(true, true, 100);
        assertEquals("It starts from where it was", 0, crank.angle(100), 0.001);
        float half = crank.angle(100 + C / 2.0);
        assertEquals("Half way through the turn, half a quarter", 45, half, 0.001);
        assertEquals(90, crank.angle(100 + C), 0.001);
        assertEquals("It stays there", 90, crank.angle(500), 0.001);
        assertEquals("The same speed all the way: no slowing at the start", 9, crank.angle(101), 0.001);
        assertEquals("nor at the end", 81, crank.angle(100 + C - 1), 0.001);
        for (int i = 1; i < 4; i++) crank.turn(true, true, 100 + i * C);
        assertEquals("Four turns go all the way round", 0, crank.angle(100 + 4 * C), 0.001);
    }

    @Test
    public void thePressHeadComesDownAStepEachTurn() {
        var crank = new HandCrank(4);
        assertEquals(0, crank.depth(0), 0.001);
        crank.turn(true, true, 0);
        assertEquals(0.125, crank.depth(C / 2.0), 0.001);
        assertEquals(0.25, crank.depth(C), 0.001);
        crank.turn(true, true, C);
        crank.turn(true, true, 2 * C);
        assertEquals(0.75, crank.depth(3 * C), 0.001);
        crank.turn(true, true, 3 * C);
        assertEquals("The last turn takes it down onto the ingot", 1, crank.depth(3.5 * C), 0.001);
        assertEquals("and back up", 0, crank.depth(4 * C), 0.001);
        assertTrue(crank.depth(3.75 * C) > 0 && crank.depth(3.75 * C) < 1);
    }

    @Test
    public void savedTurnsStayInRange() {
        var crank = new HandCrank(8);
        crank.load(5, 2, 40, false);
        assertEquals(5, crank.turns());
        assertEquals(2, crank.quarters());
        assertEquals(40, crank.turnedAt());
        crank.load(99, 7, 0, true);
        assertEquals(7, crank.turns());
        assertEquals(3, crank.quarters());
        crank.load(-3, 0, 0, false);
        assertEquals(0, crank.turns());
        crank.load(3, 0, 0, false);
        crank.reset();
        assertEquals(0, crank.turns());
    }
}
