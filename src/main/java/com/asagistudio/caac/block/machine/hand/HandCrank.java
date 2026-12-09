package com.asagistudio.caac.block.machine.hand;

/**
 * How far a hand machine has been turned: {@link #needed()} turns work one material. A turn needs a material and room
 * for the whole result; otherwise the crank does not move and nothing is counted. A turn takes {@link #COOLDOWN} ticks
 * for the crank to go a quarter round, and the crank takes no other turn until then.
 *
 * <p>It also says how the moving parts stand, for the client to draw: the crank's angle, and how far down a press's
 * head is.
 */
public final class HandCrank {
    /** Ticks a turn takes; right-clicks before then are not taken, except in its last {@link #QUEUE} ticks. */
    public static final int COOLDOWN = 10;
    /**
     * The last ticks of a turn in which a click is kept for the next turn, which then starts as this one ends: holding
     * the button (a click every 4 ticks) or clicking fast keeps the crank going without a stop between turns.
     */
    public static final int QUEUE = 5;

    /** What one turn did. */
    public enum Turn {
        /** The crank moved; the material is not worked yet. */
        TURNED,
        /** The crank moved and this turn finished the material. */
        FINISHED,
        /** Nothing to work: the crank did not move. */
        NOTHING,
        /** The result would not fit: the crank did not move. */
        FULL,
        /** The last turn is still going: this click is not taken. */
        BUSY,
        /** The last turn is near its end: the next turn starts as it ends. */
        QUEUED
    }

    private final int needed;
    private int turns;
    /** Quarters the crank has gone round, counted on for ever (kept 0 to 3). */
    private int quarters;
    /** The game time the last turn started, or none. */
    private long turnedAt = Long.MIN_VALUE / 2;
    /** Whether the last turn finished a material. */
    private boolean finished;

    public HandCrank(int needed) { this.needed = needed; }

    /** Turns that work one material. */
    public int needed() { return needed; }

    /** One turn by a player at {@code now}, with a material to work and room for the result or not. */
    public Turn turn(boolean material, boolean fits, long now) {
        if (busy(now)) return Turn.BUSY;
        if (!material) return Turn.NOTHING;
        if (!fits) return Turn.FULL;
        turnedAt = now;
        quarters = (quarters + 1) & 3;
        finished = ++turns >= needed;
        if (finished) turns = 0;
        return finished ? Turn.FINISHED : Turn.TURNED;
    }
    /** Whether the last turn is still going at {@code now}: a click now is not taken. */
    public boolean busy(long now) { return now < turnedAt + COOLDOWN; }
    /** Whether a click at {@code now} comes in the last {@link #QUEUE} ticks of a turn: it is kept for the next turn. */
    public boolean queueable(long now) { return busy(now) && now >= turnedAt + COOLDOWN - QUEUE; }
    /** The game time the last turn ends, and a kept click turns it again. */
    public long endsAt() { return turnedAt + COOLDOWN; }
    /** The turns so far on the material in it, 0 to {@link #needed()} - 1. */
    public int turns() { return turns; }
    /** A new material (or none) starts from nothing. */
    public void reset() { turns = 0; }

    /** How far the last turn has gone at {@code time} (game time and part of a tick), 0 to 1; 1 once it is done. */
    public float progress(double time) {
        double gone = (time - turnedAt) / COOLDOWN;
        return (float) Math.clamp(gone, 0, 1);
    }
    /**
     * The crank's angle in degrees at {@code time}: a quarter for each turn, at the same speed all the way, so turns one
     * after another go round without slowing between them; it stops dead when no turn follows.
     */
    public float angle(double time) {
        float p = progress(time);
        return ((quarters - 1 + p) * 90 + 360) % 360;
    }
    /**
     * How far down a press's head is at {@code time}, 0 (up) to 1 (on the material). Each turn takes it a step further
     * down; the turn that finishes takes it the rest of the way and back up.
     */
    public float depth(double time) {
        float p = progress(time);
        if (finished) {
            if (p >= 1) return 0;
            float before = (needed - 1F) / needed;
            return p < 0.5F ? before + (1 - before) * p * 2 : 1 - (p - 0.5F) * 2;
        }
        return Math.max(0, turns - 1 + p) / needed;
    }

    // ---- Saving, and what the client is sent ----

    public int quarters() { return quarters; }
    public long turnedAt() { return turnedAt; }
    public boolean finished() { return finished; }
    public void load(int savedTurns, int savedQuarters, long savedTurnedAt, boolean savedFinished) {
        turns = Math.clamp(savedTurns, 0, needed - 1);
        quarters = savedQuarters & 3;
        turnedAt = savedTurnedAt;
        finished = savedFinished;
    }
}
