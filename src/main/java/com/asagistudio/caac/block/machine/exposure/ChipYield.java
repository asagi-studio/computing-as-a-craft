package com.asagistudio.caac.block.machine.exposure;

import java.util.function.DoubleSupplier;

/**
 * How many of an exposure's chips come out good, apart from the world: each chip on its own, good when its roll
 * (from 0 up to 1) falls under the chance. The rest are defective.
 */
public final class ChipYield {
    private ChipYield() {}

    /** The chance each chip comes out good. */
    public static final double GOOD = 0.75;
    /** Chips one wafer makes. */
    public static final int CHIPS = 2;

    /** How many of {@code chips} are good, rolling {@code roll} once for each. */
    public static int good(int chips, DoubleSupplier roll, double chance) {
        int good = 0;
        for (int i = 0; i < chips; i++) if (roll.getAsDouble() < chance) good++;
        return good;
    }
}
