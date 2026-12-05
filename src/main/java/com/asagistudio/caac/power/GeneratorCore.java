package com.asagistudio.caac.power;

/**
 * What a Simple Generator does each tick, apart from its block: it burns one fuel at a time into its buffer, at
 * {@link PowerSettings#GENERATOR_RATE}, and stops (without wasting the fuel it is burning) while the buffer is full.
 * It lights the next fuel only when the last is spent and the buffer has room. Never reads the world.
 */
public final class GeneratorCore {
    /** What the generator is doing, as its screen and the network tester tell it. */
    public enum State { GENERATING, IDLE, NO_FUEL }

    /** Where the generator takes its next fuel from. */
    public interface Fuel {
        /** Whether one fuel is there to burn. */
        boolean available();
        /** Takes one fuel. */
        void consume();
    }

    private int buffer;
    private int burnLeft;
    private int burnTotal;
    private boolean generated;

    public int buffer() { return buffer; }
    public int burnLeft() { return burnLeft; }
    /** How much of the burning fuel is left, from 1 when lit to 0 when spent. */
    public double burnFraction() { return burnTotal == 0 ? 0 : (double)burnLeft / burnTotal; }
    /** Whether it made energy in the last tick. */
    public boolean generating() { return generated; }

    public State state(boolean fuelWaiting) {
        if (generated) return State.GENERATING;
        return burnLeft > 0 || fuelWaiting ? State.IDLE : State.NO_FUEL;
    }

    /** One tick of burning. Answers how much it made. */
    public int tick(Fuel fuel) {
        int room = PowerSettings.GENERATOR_BUFFER - buffer;
        if (burnLeft == 0 && room > 0 && fuel.available()) {
            fuel.consume();
            burnLeft = burnTotal = PowerSettings.FUEL_ENERGY;
        }
        int made = Math.min(PowerSettings.GENERATOR_RATE, Math.min(burnLeft, room));
        buffer += made;
        burnLeft -= made;
        if (burnLeft == 0) burnTotal = 0;
        generated = made > 0;
        return made;
    }

    /** What it can hand out this tick. */
    public int output() { return Math.min(buffer, PowerSettings.GENERATOR_RATE); }

    /** Takes what the routers accepted out of the buffer. */
    public void drain(int amount) { buffer -= Math.clamp(amount, 0, buffer); }

    public void load(int buffer, int burnLeft, int burnTotal) {
        this.buffer = Math.clamp(buffer, 0, PowerSettings.GENERATOR_BUFFER);
        this.burnLeft = Math.max(0, burnLeft);
        this.burnTotal = this.burnLeft == 0 ? 0 : Math.max(burnTotal, this.burnLeft);
    }
    public int burnTotal() { return burnTotal; }
}
