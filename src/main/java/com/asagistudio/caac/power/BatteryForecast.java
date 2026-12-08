package com.asagistudio.caac.power;

import java.util.OptionalInt;

/**
 * How long until a Simple Battery is full, or how long it lasts, at the rate it moves now, in whole minutes of game
 * time (20 ticks a second). Rounded to the nearest minute, and never less than one, so the screen says "about 1 min"
 * rather than "about 0 min". Never reads the world.
 */
public final class BatteryForecast {
    private BatteryForecast() {}
    private static final int TICKS_PER_MINUTE = 20 * 60;

    /** Minutes until full while {@code netIn} more comes in than goes out each tick; empty when it does not fill. */
    public static OptionalInt minutesToFull(int stored, int capacity, int netIn) {
        if (netIn <= 0 || stored >= capacity) return OptionalInt.empty();
        return OptionalInt.of(minutes(Math.ceil((double)(capacity - stored) / netIn)));
    }
    /** Minutes until empty while {@code netOut} more goes out than comes in each tick; empty when it does not run down. */
    public static OptionalInt minutesLeft(int stored, int netOut) {
        if (netOut <= 0 || stored <= 0) return OptionalInt.empty();
        return OptionalInt.of(minutes(Math.ceil((double)stored / netOut)));
    }
    private static int minutes(double ticks) {
        return (int)Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(ticks / TICKS_PER_MINUTE)));
    }
}
