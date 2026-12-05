package com.asagistudio.caac.power;

/**
 * A router's battery and whether the router runs. Energy comes in at any time; once a tick the router draws what it
 * and its LAN use. A running router that cannot cover a tick stops with an empty battery; a stopped router uses
 * nothing and runs again once the battery holds {@link PowerSettings#RESTART_PERCENT} percent. There is no starting
 * state between the two. Never reads the world.
 */
public final class Battery {
    private final int capacity;
    private int stored;
    private boolean running;

    public Battery(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity " + capacity);
        this.capacity = capacity;
    }

    public int capacity() { return capacity; }
    public int stored() { return stored; }
    public boolean running() { return running; }
    /** What it can still take. */
    public int room() { return capacity - stored; }
    /** The charge a stopped router waits for. */
    public int restartLevel() { return restartLevel(capacity); }
    public static int restartLevel(int capacity) { return (int)Math.ceil(capacity * (PowerSettings.RESTART_PERCENT / 100.0)); }
    /** The charge in whole percent, rounded down, so a battery shows 100 only when full. */
    public int percent() { return (int)(stored * 100L / capacity); }

    /** Takes up to {@code amount} and answers how much it took. */
    public int accept(int amount) {
        int taken = Math.max(0, Math.min(amount, room()));
        stored += taken;
        return taken;
    }

    /**
     * One tick of use. A running router draws {@code use}; when the battery cannot cover it, the router stops and
     * the battery is empty. A stopped router draws nothing and runs again at the restart level.
     * Answers whether the router runs after the tick.
     */
    public boolean tick(int use) {
        if (running) {
            if (stored >= use) stored -= use;
            else {
                stored = 0;
                running = false;
            }
        } else if (stored >= restartLevel()) {
            running = true;
        }
        return running;
    }

    /** Restores a saved charge and state. A battery saved running with nothing left stays stopped. */
    public void load(int stored, boolean running) {
        this.stored = Math.clamp(stored, 0, capacity);
        this.running = running && this.stored > 0;
    }
}
