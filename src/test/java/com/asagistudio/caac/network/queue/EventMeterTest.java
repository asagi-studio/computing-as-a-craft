package com.asagistudio.caac.network.queue;

import org.junit.Test;
import static org.junit.Assert.*;

public final class EventMeterTest {
    @Test
    public void countsEachSecondAndTheLagAtItsEnd() {
        var meter = new EventMeter(4);
        meter.tick(0, 0);
        for (int i = 0; i < 3; i++) meter.recordIn();
        meter.recordOut();
        meter.tick(20, 2);
        meter.recordIn();
        meter.tick(40, 3);
        assertArrayEquals(new int[] {0, 0, 3, 1}, meter.inHistory());
        assertArrayEquals(new int[] {0, 0, 1, 0}, meter.outHistory());
        assertArrayEquals(new int[] {0, 0, 2, 3}, meter.lagHistory());
    }

    @Test
    public void keepsOnlyTheLastSecondsAndCountsSkippedOnesAsQuiet() {
        var meter = new EventMeter(3);
        meter.tick(0, 0);
        for (int second = 1; second <= 5; second++) {
            for (int i = 0; i < second; i++) meter.recordIn();
            meter.tick(second * 20L, second);
        }
        assertArrayEquals(new int[] {3, 4, 5}, meter.inHistory());
        meter.recordOut();
        meter.tick(10 * 20L, 7);
        assertArrayEquals("a gap of five seconds", new int[] {0, 0, 0}, meter.inHistory());
        assertArrayEquals(new int[] {7, 7, 7}, meter.lagHistory());
    }

    @Test
    public void ticksWithinASecondChangeNothing() {
        var meter = new EventMeter(2);
        meter.tick(0, 0);
        meter.recordIn();
        meter.tick(19, 1);
        assertArrayEquals(new int[] {0, 0}, meter.inHistory());
        meter.tick(20, 1);
        assertArrayEquals(new int[] {0, 1}, meter.inHistory());
    }
}
