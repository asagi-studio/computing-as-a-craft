package com.asagistudio.caac.power;

import org.junit.Test;
import static org.junit.Assert.*;

public final class GeneratorCoreTest {
    /** A fuel slot holding {@code count} coal. */
    private static final class Slot implements GeneratorCore.Fuel {
        int count;
        Slot(int count) { this.count = count; }
        @Override public boolean available() { return count > 0; }
        @Override public void consume() { count--; }
    }

    @Test
    public void burnsOneFuelAtTheRate() {
        var core = new GeneratorCore();
        var slot = new Slot(2);
        assertEquals(PowerSettings.GENERATOR_RATE, core.tick(slot));
        assertEquals("lights one fuel", 1, slot.count);
        assertTrue(core.generating());
        assertEquals(GeneratorCore.State.GENERATING, core.state(true));
        assertEquals(PowerSettings.FUEL_ENERGY - PowerSettings.GENERATOR_RATE, core.burnLeft());
    }

    @Test
    public void stopsBurningWhileTheBufferIsFull() {
        var core = new GeneratorCore();
        var slot = new Slot(5);
        for (int tick = 0; tick < PowerSettings.GENERATOR_BUFFER / PowerSettings.GENERATOR_RATE; tick++) core.tick(slot);
        assertEquals(PowerSettings.GENERATOR_BUFFER, core.buffer());
        int left = core.burnLeft();
        assertEquals(0, core.tick(slot));
        assertEquals("a full buffer keeps the fuel", left, core.burnLeft());
        assertFalse(core.generating());
        assertEquals(GeneratorCore.State.IDLE, core.state(true));
        core.drain(5);
        assertEquals("makes only what fits", 5, core.tick(slot));
        assertEquals(4, slot.count);
    }

    @Test
    public void lightsTheNextFuelWhenTheLastIsSpent() {
        var core = new GeneratorCore();
        var slot = new Slot(1);
        core.load(0, PowerSettings.GENERATOR_RATE + 5, PowerSettings.FUEL_ENERGY);
        core.tick(slot);
        assertEquals(1, slot.count);
        assertEquals(5, core.tick(slot));
        assertEquals("the last of the fuel", 1, slot.count);
        assertEquals(PowerSettings.GENERATOR_RATE, core.tick(slot));
        assertEquals(0, slot.count);
    }

    @Test
    public void runsOutOfFuel() {
        var core = new GeneratorCore();
        var slot = new Slot(0);
        assertEquals(0, core.tick(slot));
        assertEquals(GeneratorCore.State.NO_FUEL, core.state(false));
        assertEquals(0.0, core.burnFraction(), 0);
    }

    @Test
    public void handsOutAtMostTheRate() {
        var core = new GeneratorCore();
        core.load(7, 0, 0);
        assertEquals(7, core.output());
        core.load(9_000, 0, 0);
        assertEquals(PowerSettings.GENERATOR_RATE, core.output());
        core.drain(100);
        assertEquals(8_900, core.buffer());
        core.drain(100_000);
        assertEquals(0, core.buffer());
    }
}
