package com.asagistudio.caac.menu;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The charge reaches a battery's screen in two halves and a check; a screen shows only charges that were held. */
public class BatteryMenuTest {
    private static final int CAPACITY = 400_000;

    private static int send(int stored, int last, boolean newHigh, boolean newLow, boolean newCheck, int before) {
        int high = (newHigh ? stored : before) >>> 16, low = (newLow ? stored : before) & 65535;
        int check = BatteryMenu.check((newCheck ? stored : before) >>> 16, (newCheck ? stored : before) & 65535);
        // As the client holds them: each field a short.
        return BatteryMenu.stored((short) high, (short) low, (short) check, last, CAPACITY);
    }

    @Test
    public void agreeingHalvesShowTheCharge() {
        assertEquals(393_230, send(393_230, 0, true, true, true, 0));
        assertEquals(0, send(0, 5, true, true, true, 0));
        assertEquals(CAPACITY, send(CAPACITY, 0, true, true, true, 0));
    }

    @Test
    public void halfArrivedKeepsTheLastCharge() {
        // 393,210 to 393,230 crosses a 65,536 boundary: the high half alone would read 458,746 (114 %).
        int before = 393_210, after = 393_230;
        assertEquals(before, send(after, before, true, false, false, before));
        assertEquals(before, send(after, before, false, true, false, before));
        assertEquals(before, send(after, before, true, true, false, before));
        assertEquals(before, send(after, before, false, false, true, before));
        assertEquals(after, send(after, before, true, true, true, before));
    }

    @Test
    public void nothingYetIsEmpty() {
        assertEquals(0, BatteryMenu.stored(0, 0, 0, 0, CAPACITY));
    }
}
