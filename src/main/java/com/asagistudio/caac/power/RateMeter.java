package com.asagistudio.caac.power;

/**
 * The average of what came in over the last {@link PowerSettings#WINDOW} ticks, so a screen shows a steady
 * "FE/t" even though generators and pipes hand energy over on their own ticks. Never reads the world.
 */
public final class RateMeter {
    private final int[] ticks = new int[PowerSettings.WINDOW];
    private int current;
    private int index;
    private int sum;

    /** Counts energy that came in during this tick. */
    public void add(int amount) { current += Math.max(0, amount); }

    /** Closes this tick. */
    public void tick() {
        sum += current - ticks[index];
        ticks[index] = current;
        index = (index + 1) % ticks.length;
        current = 0;
    }

    /** The average per tick, rounded to the nearest whole FE. */
    public int rate() { return Math.round((float)sum / ticks.length); }
}
