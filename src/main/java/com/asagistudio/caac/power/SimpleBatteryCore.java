package com.asagistudio.caac.power;

/**
 * What a Simple Battery holds and how fast it moves energy, apart from its block. Generators charge it with what the
 * routers on their cables have no room for; routers draw on it for what their generators do not cover. In one tick it
 * takes in at most {@code rate} and gives out at most {@code rate}, each counted on its own, whichever block ticks
 * first. Never reads the world.
 */
public final class SimpleBatteryCore {
    /** What the battery is doing, as its screen and the network tester tell it. */
    public enum State { CHARGING, DISCHARGING, FULL, EMPTY, IDLE }

    private final int capacity;
    private final int rate;
    private int stored;
    private long inAt = Long.MIN_VALUE, outAt = Long.MIN_VALUE;
    private int inThisTick, outThisTick;
    private final RateMeter in = new RateMeter();
    private final RateMeter out = new RateMeter();

    public SimpleBatteryCore(int capacity, int rate) {
        if (capacity <= 0 || rate <= 0) throw new IllegalArgumentException("capacity " + capacity + ", rate " + rate);
        this.capacity = capacity;
        this.rate = rate;
    }

    public int capacity() { return capacity; }
    public int stored() { return stored; }
    /** The charge in whole percent, rounded down, so a battery shows 100 only when full. */
    public int percent() { return (int)(stored * 100L / capacity); }
    /** How many of its four lamps are lit: none when empty, then one per quarter begun. */
    /** How long the bar on a battery item is, of {@code width} pixels: none when empty, at least one when not. */
    public static int barWidth(int stored, int capacity, int width) {
        if (stored <= 0) return 0;
        return Math.max(1, (int) Math.min(width, Math.round((double) width * stored / capacity)));
    }
    public int lamps() { return stored == 0 ? 0 : (int)Math.min(4, (stored * 4L + capacity - 1) / capacity); }

    /** What it can still take at game time {@code now}: its room, and what is left of this tick's rate. */
    public int chargeRoom(long now) { return Math.min(capacity - stored, rate - (inAt == now ? inThisTick : 0)); }
    /** What it can still give at game time {@code now}: its charge, and what is left of this tick's rate. */
    public int available(long now) { return Math.min(stored, rate - (outAt == now ? outThisTick : 0)); }

    /** Takes up to {@code amount} at {@code now} and answers how much it took. */
    public int charge(int amount, long now) {
        int taken = Math.clamp(amount, 0, Math.max(0, chargeRoom(now)));
        if (inAt != now) { inAt = now; inThisTick = 0; }
        inThisTick += taken;
        stored += taken;
        in.add(taken);
        return taken;
    }
    /** Gives up to {@code amount} at {@code now} and answers how much it gave. */
    public int discharge(int amount, long now) {
        int given = Math.clamp(amount, 0, Math.max(0, available(now)));
        if (outAt != now) { outAt = now; outThisTick = 0; }
        outThisTick += given;
        stored -= given;
        out.add(given);
        return given;
    }

    /** Closes this tick for the rates. */
    public void tick() {
        in.tick();
        out.tick();
    }
    /** What came in and went out, per tick, averaged over {@link PowerSettings#WINDOW} ticks. */
    public int inRate() { return in.rate(); }
    public int outRate() { return out.rate(); }

    /**
     * Full when it holds all it can; otherwise charging or discharging by which way more flows (charging when as much
     * comes in as goes out: energy still moves, though the charge holds); empty when nothing is left and nothing comes
     * in; idle when nothing moves.
     */
    public State state() { return state(stored, capacity, inRate(), outRate()); }
    public static State state(int stored, int capacity, int in, int out) {
        if (stored >= capacity) return State.FULL;
        if (in > 0 && in >= out) return State.CHARGING;
        if (out > in) return stored == 0 ? State.EMPTY : State.DISCHARGING;
        return stored == 0 ? State.EMPTY : State.IDLE;
    }

    public void load(int stored) { this.stored = Math.clamp(stored, 0, capacity); }
}
