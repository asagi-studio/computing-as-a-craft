package com.asagistudio.caac.block.machine;

import java.util.function.IntPredicate;

/**
 * The work of a Simple FA machine, apart from the world: one piece at a time, taking its ports in turn. A port is
 * ready when its materials are there and its result has room; the machine works the next ready port after the one it
 * finished last, and a port that stops being ready (its material taken out) loses the piece's progress.
 */
public final class MachineCore {
    private final int ports;
    private final int duration;
    /** The port being worked, or -1. */
    private int current = -1;
    private int progress;
    /** The port to look at first for the next piece: the one after the last finished. */
    private int next;
    /** Whether the last tick began a new piece. */
    private boolean began;
    /** Whether the last tick finished a piece: that tick was worked too, so it draws the working rate. */
    private boolean finished;

    /** {@code duration} is how many ticks one piece takes. */
    public MachineCore(int ports, int duration) {
        if (ports < 1 || duration < 1) throw new IllegalArgumentException("ports " + ports + ", duration " + duration);
        this.ports = ports;
        this.duration = duration;
    }

    /** One tick of work: answers the port whose piece is done now, or -1. */
    public int tick(IntPredicate ready) {
        began = false;
        finished = false;
        if (current >= 0 && !ready.test(current)) stop();
        if (current < 0) {
            for (int i = 0; i < ports; i++) {
                int port = (next + i) % ports;
                if (ready.test(port)) { current = port; began = true; break; }
            }
            if (current < 0) return -1;
        }
        if (++progress < duration) return -1;
        int done = current;
        next = (done + 1) % ports;
        stop();
        finished = true;
        return done;
    }
    /** Drops the piece in progress, as when the machine loses power. */
    public void stop() {
        current = -1;
        progress = 0;
        finished = false;
    }
    /** Whether the last tick began a new piece: the materials it began with are the ones it may finish. */
    public boolean began() { return began; }
    /**
     * Whether the machine draws its working rate now: a piece is in progress, or the last tick finished one. A piece of
     * {@code duration} ticks draws it for {@code duration} ticks, whichever of the machine and its router ticks first.
     */
    public boolean drawing() { return current >= 0 || finished; }
    /** Whether a piece is in progress. */
    public boolean working() { return current >= 0; }
    /** The port being worked, or -1. */
    public int current() { return current; }
    /** How far the piece on {@code port} has come, in thousandths; 0 for a port not being worked. */
    public int progress(int port) { return port == current ? progress * 1000 / duration : 0; }
    public int duration() { return duration; }
    public int ports() { return ports; }

    /** For saving: the port being worked, its progress, and the port to look at next. */
    public int[] save() { return new int[] {current, progress, next}; }
    public void load(int current, int progress, int next) {
        this.current = current >= 0 && current < ports ? current : -1;
        this.progress = this.current < 0 ? 0 : Math.clamp(progress, 0, duration - 1);
        this.next = Math.floorMod(next, ports);
    }
}
