package com.asagistudio.caac.power;

import org.junit.Test;
import static org.junit.Assert.*;

/** How a tick of power is shared: routers before batteries, and batteries only for what the routers are short of. */
public final class PowerFlowTest {
    @Test
    public void routersComeBeforeBatteries() {
        // A router with room for its whole tick takes all 20 FE: nothing is left to charge.
        var hand = PowerFlow.hand(20, new int[]{5_000}, new int[]{40});
        assertArrayEquals(new int[]{20}, hand.routers());
        assertArrayEquals(new int[]{0}, hand.batteries());
    }

    @Test
    public void batteriesGetWhatTheRoutersHaveNoRoomFor() {
        // A full router has room for its use (6 FE) only: the other 14 FE charge the battery.
        var hand = PowerFlow.hand(20, new int[]{6}, new int[]{40});
        assertArrayEquals(new int[]{6}, hand.routers());
        assertArrayEquals(new int[]{14}, hand.batteries());
        assertEquals(20, hand.routerTotal() + hand.batteryTotal());
    }

    @Test
    public void batteriesShareEqually() {
        var hand = PowerFlow.hand(20, new int[]{2}, new int[]{40, 40});
        assertArrayEquals(new int[]{9, 9}, hand.batteries());
        assertArrayEquals("a full battery passes its share on", new int[]{0, 18},
                PowerFlow.hand(20, new int[]{2}, new int[]{0, 40}).batteries());
    }

    @Test
    public void withoutRoutersEverythingCharges() {
        var hand = PowerFlow.hand(20, new int[0], new int[]{40});
        assertArrayEquals(new int[]{20}, hand.batteries());
    }

    @Test
    public void whatNobodyTakesStays() {
        var hand = PowerFlow.hand(20, new int[]{3}, new int[]{4});
        assertEquals("the rest stays in the generator's buffer", 7, hand.routerTotal() + hand.batteryTotal());
    }

    @Test
    public void batteriesGiveOnlyTheShortfall() {
        // A full router whose generator is out of fuel is short of its use: 6 FE, not the battery's 40.
        assertArrayEquals(new int[]{6}, PowerFlow.discharge(6, new int[]{40}));
        assertArrayEquals("nothing when the generators cover it", new int[]{0}, PowerFlow.discharge(0, new int[]{40}));
    }

    @Test
    public void batteriesDischargeEquallyUpToTheirRate() {
        assertArrayEquals(new int[]{3, 3}, PowerFlow.discharge(6, new int[]{40, 40}));
        assertArrayEquals("an empty one leaves it to the other", new int[]{0, 6}, PowerFlow.discharge(6, new int[]{0, 40}));
        assertArrayEquals("a router filling its own battery takes each one's rate", new int[]{40, 40},
                PowerFlow.discharge(19_000, new int[]{40, 40}));
    }
}
