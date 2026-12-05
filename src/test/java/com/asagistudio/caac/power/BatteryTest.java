package com.asagistudio.caac.power;

import org.junit.Test;
import static org.junit.Assert.*;

public final class BatteryTest {
    @Test
    public void startsEmptyAndStopped() {
        var battery = new Battery(20_000);
        assertFalse(battery.running());
        assertEquals(0, battery.stored());
        assertFalse("nothing stored, nothing to run on", battery.tick(2));
    }

    @Test
    public void runsAgainAtOnePercent() {
        var battery = new Battery(20_000);
        assertEquals(200, battery.restartLevel());
        assertEquals(500, new Battery(50_000).restartLevel());
        battery.accept(199);
        assertFalse("one short of 1%", battery.tick(2));
        assertEquals("a stopped router uses nothing", 199, battery.stored());
        battery.accept(1);
        assertTrue("1% restarts it", battery.tick(2));
        assertEquals("restarting takes no tick of use", 200, battery.stored());
        assertTrue(battery.tick(2));
        assertEquals(198, battery.stored());
    }

    @Test
    public void rideOutAShortageOnTheBattery() {
        var battery = new Battery(50_000);
        battery.load(5_000, true);
        for (int tick = 0; tick < 100; tick++) {
            battery.accept(10);
            assertTrue("the battery covers what the supply lacks", battery.tick(16));
        }
        assertEquals(5_000 - 600, battery.stored());
    }

    @Test
    public void stopsWhenATickCannotBeCovered() {
        var battery = new Battery(20_000);
        battery.load(5, true);
        assertTrue(battery.tick(4));
        assertEquals(1, battery.stored());
        assertFalse("1 FE cannot cover 4", battery.tick(4));
        assertEquals("a stopped router's battery is empty", 0, battery.stored());
        battery.accept(150);
        assertFalse("stays stopped below 1%, with no starting state", battery.tick(4));
    }

    @Test
    public void takesOnlyWhatFits() {
        var battery = new Battery(100);
        assertEquals(60, battery.accept(60));
        assertEquals(40, battery.accept(60));
        assertEquals(0, battery.accept(5));
        assertEquals(0, battery.accept(-3));
        assertEquals(100, battery.percent());
        battery.load(99, true);
        assertEquals("rounds down, so 100 means full", 99, battery.percent());
    }

    @Test
    public void loadsSavedState() {
        var battery = new Battery(20_000);
        battery.load(30_000, true);
        assertEquals(20_000, battery.stored());
        assertTrue(battery.running());
        battery.load(0, true);
        assertFalse("running with nothing stored is stopped", battery.running());
        battery.load(-5, false);
        assertEquals(0, battery.stored());
    }
}
