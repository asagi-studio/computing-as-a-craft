package com.asagistudio.caac.block.machine.hand;

/**
 * How far a Hand Crusher has been turned: {@link #TURNS} turns crush one material into its two dusts. A turn needs a
 * material to crush and room for the whole result; otherwise the crank does not move and nothing is counted.
 */
public final class HandCrank {
    /** Turns that crush one material. */
    public static final int TURNS = 8;

    /** What one turn did. */
    public enum Turn {
        /** The crank moved; the material is not crushed yet. */
        TURNED,
        /** The crank moved and this turn crushed the material. */
        FINISHED,
        /** Nothing to crush: the crank did not move. */
        NOTHING,
        /** The result would not fit: the crank did not move. */
        FULL
    }

    private int turns;

    /** One turn by a player, with {@code material} to crush and room for the result or not. */
    public Turn turn(boolean material, boolean fits) {
        if (!material) return Turn.NOTHING;
        if (!fits) return Turn.FULL;
        if (++turns < TURNS) return Turn.TURNED;
        turns = 0;
        return Turn.FINISHED;
    }
    /** The turns so far on the material in it, 0 to {@link #TURNS} - 1. */
    public int turns() { return turns; }
    /** A new material (or none) starts from nothing. */
    public void reset() { turns = 0; }
    public void load(int saved) { turns = Math.clamp(saved, 0, TURNS - 1); }
}
