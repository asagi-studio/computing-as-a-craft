package com.asagistudio.caac.network.queue;

import com.asagistudio.caac.network.transfer.TransferSettings;

/**
 * Counts a queue's events in and out once a second and keeps the last {@link TransferSettings#HISTORY_SECONDS}
 * seconds, with the lag at the end of each second: what the CraftMQ screen draws as its two graphs.
 */
public final class EventMeter {
    private final int length;
    private final int[] in, out, lag;
    /** Where the next finished second goes. */
    private int next;
    private int filled;
    private int countingIn, countingOut;
    private long second = Long.MIN_VALUE;

    public EventMeter() { this(TransferSettings.HISTORY_SECONDS); }
    public EventMeter(int length) {
        this.length = length;
        in = new int[length];
        out = new int[length];
        lag = new int[length];
    }

    public void recordIn() { countingIn++; }
    public void recordOut() { countingOut++; }

    /**
     * Called with the game time; when a new second starts, the second just past is written down with
     * {@code currentLag}. Seconds the meter was not told about (the chunk was unloaded) count as quiet.
     */
    public void tick(long gameTime, int currentLag) {
        long now = Math.floorDiv(gameTime, 20);
        if (second == Long.MIN_VALUE) { second = now; return; }
        if (now == second) return;
        long passed = Math.min(now - second, length);
        for (long i = 0; i < passed; i++) {
            in[next] = i == 0 ? countingIn : 0;
            out[next] = i == 0 ? countingOut : 0;
            lag[next] = currentLag;
            next = (next + 1) % length;
            filled = Math.min(filled + 1, length);
        }
        countingIn = countingOut = 0;
        second = now;
    }

    /** Events in per second, oldest first; seconds not yet measured are 0. */
    public int[] inHistory() { return ordered(in); }
    public int[] outHistory() { return ordered(out); }
    /** The lag at the end of each second, oldest first; seconds not yet measured are 0. */
    public int[] lagHistory() { return ordered(lag); }
    public int length() { return length; }

    private int[] ordered(int[] values) {
        var result = new int[length];
        for (int i = 0; i < filled; i++) result[length - filled + i] = values[Math.floorMod(next - filled + i, length)];
        return result;
    }
}
