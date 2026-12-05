package com.asagistudio.caac.power;

import org.junit.Test;
import static org.junit.Assert.*;

public final class RateMeterTest {
    @Test
    public void averagesTheLastWindow() {
        var meter = new RateMeter();
        assertEquals(0, meter.rate());
        for (int tick = 0; tick < PowerSettings.WINDOW; tick++) {
            meter.add(20);
            meter.tick();
        }
        assertEquals(20, meter.rate());
        for (int tick = 0; tick < PowerSettings.WINDOW / 2; tick++) meter.tick();
        assertEquals("half the window without supply", 10, meter.rate());
        for (int tick = 0; tick < PowerSettings.WINDOW; tick++) meter.tick();
        assertEquals(0, meter.rate());
    }

    @Test
    public void countsEverythingInOneTick() {
        var meter = new RateMeter();
        for (int tick = 0; tick < PowerSettings.WINDOW; tick++) {
            meter.add(3);
            meter.add(1);
            meter.add(-5);
            meter.tick();
        }
        assertEquals(4, meter.rate());
    }
}
