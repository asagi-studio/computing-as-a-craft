package com.asagistudio.caac.block.tank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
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
    public void halfFullIsHalfwayUpTheWindowAboveTheFirstSixteenth() {
        float lowest = TankGauge.WINDOW_BOTTOM + TankGauge.THINNEST;
        assertEquals((lowest + TankGauge.WINDOW_TOP) / 2, TankGauge.top(FULL / 2, FULL), EPS);
    }

    @Test
    public void everyBucketRaisesTheLevel() {
        for (int buckets = 1; buckets < 64; buckets++)
            assertTrue(buckets + " buckets", TankGauge.top(buckets * 1_000, FULL) < TankGauge.top((buckets + 1) * 1_000, FULL));
    }

    @Test
    public void oneBucketShowsInTheWindow() {
        // 1,000 mB of 64,000 would hide behind the frame: it shows a sixteenth above the window's bottom edge.
        assertTrue(TankGauge.top(1_000, FULL) > TankGauge.WINDOW_BOTTOM + TankGauge.THINNEST);
        assertEquals(TankGauge.WINDOW_BOTTOM + TankGauge.THINNEST, TankGauge.top(1, FULL), 1e-4F);
        assertTrue("nearly full stays inside the window", TankGauge.top(FULL - 1, FULL) <= TankGauge.WINDOW_TOP + EPS);
    }

    /** The window the level is drawn across is the clear part of the side texture (column 10, which has no glint). */
    @Test
    public void theWindowIsTheClearGlass() throws IOException {
        var side = javax.imageio.ImageIO.read(TankGaugeTest.class.getClassLoader()
                .getResource("assets/caac/textures/block/simple_liquid_tank_side.png"));
        int top = Math.round(16 - TankGauge.WINDOW_TOP * 16), bottom = Math.round(16 - TankGauge.WINDOW_BOTTOM * 16);
        for (int y = 0; y < 16; y++) {
            boolean clear = side.getRGB(10, y) >>> 24 == 0;
            assertEquals("row " + y, y >= top && y < bottom, clear);
        }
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
