package com.asagistudio.caac.block.machine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** A Simple FA machine's work: one piece at a time, its ports in turn, and a piece lost when its port stops being ready. */
public class MachineCoreTest {
    /** Ticks until a piece is done; answers its port. */
    private static int run(MachineCore core, java.util.function.IntPredicate ready, int ticks) {
        int done = -1;
        for (int i = 0; i < ticks; i++) done = core.tick(ready);
        return done;
    }

    @Test
    public void aPieceTakesTheDuration() {
        var core = new MachineCore(1, 80);
        assertEquals(-1, run(core, p -> true, 79));
        assertTrue(core.working());
        assertEquals(987, core.progress(0));
        assertEquals(0, core.tick(p -> true));
        assertFalse(core.working());
        assertEquals(0, core.progress(0));
    }

    /** A piece of 80 ticks draws the working rate for 80 ticks: the tick that finishes it too. */
    @Test
    public void aPieceDrawsForItsWholeDuration() {
        var core = new MachineCore(1, 80);
        int drawn = 0;
        for (int i = 0; i < 80; i++) {
            core.tick(p -> true);
            if (core.drawing()) drawn++;
        }
        assertEquals(80, drawn);
        core.tick(p -> false);
        assertFalse(core.drawing());
    }

    @Test
    public void portsTakeTurnsWhenBothAreReady() {
        var core = new MachineCore(2, 10);
        assertEquals(0, run(core, p -> true, 10));
        assertEquals(1, run(core, p -> true, 10));
        assertEquals(0, run(core, p -> true, 10));
    }

    @Test
    public void anIdlePortIsPassedOver() {
        var core = new MachineCore(2, 10);
        assertEquals(1, run(core, p -> p == 1, 10));
        assertEquals(1, run(core, p -> p == 1, 10));
        assertEquals(-1, run(core, p -> false, 30));
        assertFalse(core.working());
    }

    @Test
    public void aPortThatStopsBeingReadyLosesItsPiece() {
        var core = new MachineCore(2, 10);
        run(core, p -> p == 0, 6);
        assertEquals(0, core.current());
        // The material is taken out: port 0's progress is gone, and port 1 starts from nothing.
        assertEquals(-1, core.tick(p -> p == 1));
        assertEquals(1, core.current());
        assertEquals(0, core.progress(0));
        assertEquals(100, core.progress(1));
    }

    @Test
    public void saveAndLoadKeepThePiece() {
        var core = new MachineCore(2, 10);
        run(core, p -> p == 1, 4);
        var saved = core.save();
        var loaded = new MachineCore(2, 10);
        loaded.load(saved[0], saved[1], saved[2]);
        assertEquals(1, loaded.current());
        assertEquals(400, loaded.progress(1));
        assertEquals(1, run(loaded, p -> true, 6));
        // Nonsense from a file is dropped, not trusted.
        loaded.load(7, 99, -3);
        assertFalse(loaded.working());
    }

    @Test(expected = IllegalArgumentException.class)
    public void aMachineHasPorts() {
        new MachineCore(0, 10);
    }
}
