package com.asagistudio.caac.block.machine.exposure;

import static org.junit.Assert.assertEquals;

import java.util.function.DoubleSupplier;
import org.junit.Test;

/** An exposure's yield: each chip rolled on its own, good under the chance. */
public class ChipYieldTest {
    /** Rolls that come out as {@code values}, in turn. */
    private static DoubleSupplier rolls(double... values) {
        int[] next = {0};
        return () -> values[next[0]++];
    }

    @Test
    public void eachChipRollsOnItsOwn() {
        assertEquals(2, ChipYield.good(2, rolls(0.0, 0.74), ChipYield.GOOD));
        assertEquals(1, ChipYield.good(2, rolls(0.10, 0.90), ChipYield.GOOD));
        assertEquals(1, ChipYield.good(2, rolls(0.75, 0.20), ChipYield.GOOD));
        assertEquals(0, ChipYield.good(2, rolls(0.75, 0.99), ChipYield.GOOD));
    }

    @Test
    public void threeInFourComeOutGood() {
        // Rolls spread evenly over 0 to 1: three quarters fall under the chance.
        int chips = 4000, good = 0;
        for (int i = 0; i < chips; i += ChipYield.CHIPS) {
            int at = i;
            good += ChipYield.good(ChipYield.CHIPS, rolls((at + 0.5) / chips, (at + 1.5) / chips), ChipYield.GOOD);
        }
        assertEquals(3000, good);
        assertEquals(2, ChipYield.CHIPS);
    }
}
