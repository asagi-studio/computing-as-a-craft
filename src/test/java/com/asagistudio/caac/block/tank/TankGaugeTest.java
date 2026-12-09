package com.asagistudio.caac.block.tank;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** How full a tank looks: the liquid's height behind the glass and the item's bar. */
public class TankGaugeTest {
    private static final int FULL = LiquidTankBlockEntity.CAPACITY_MB;
    private static final float EPS = 1e-6F;

    @Test
    public void anEmptyTankShowsTheFloor() {
        assertEquals(TankGauge.FLOOR, TankGauge.top(0, FULL), EPS);
        assertEquals(TankGauge.FLOOR, TankGauge.top(-5, FULL), EPS);
    }

    @Test
    public void aFullTankReachesTheCeiling() {
        assertEquals(TankGauge.CEILING, TankGauge.top(FULL, FULL), EPS);
        assertEquals("more than it holds stops at the ceiling", TankGauge.CEILING, TankGauge.top(FULL * 2, FULL), EPS);
    }

    @Test
    public void halfFullIsHalfway() {
        assertEquals((TankGauge.FLOOR + TankGauge.CEILING) / 2, TankGauge.top(FULL / 2, FULL), EPS);
    }

    @Test
    public void aDropStillShows() {
        // 1 mB of 64,000 would be far thinner than a pixel: it is drawn a sixteenth thick.
        assertEquals(TankGauge.FLOOR + TankGauge.THINNEST, TankGauge.top(1, FULL), EPS);
    }

    @Test
    public void theBarHasAPixelForAnyLiquid() {
        assertEquals(0, TankGauge.bar(0, FULL, 13));
        assertEquals(1, TankGauge.bar(1, FULL, 13));
        assertEquals(4, TankGauge.bar(21_500, FULL, 13));
        assertEquals(13, TankGauge.bar(FULL, FULL, 13));
        assertEquals(13, TankGauge.bar(FULL + 1, FULL, 13));
    }
}
