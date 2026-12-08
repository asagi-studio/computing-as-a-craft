package com.asagistudio.caac.power;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SimpleBatteryCoreTest {
    private static SimpleBatteryCore battery() {
        return new SimpleBatteryCore(PowerSettings.BATTERY_CAPACITY, PowerSettings.BATTERY_RATE);
    }

    @Test
    public void takesAtMostItsRateInATick() {
        var battery = battery();
        assertEquals(30, battery.charge(30, 5));
        assertEquals("only 10 FE left of this tick's 40", 10, battery.charge(30, 5));
        assertEquals(0, battery.chargeRoom(5));
        assertEquals("a new tick, a new 40", 40, battery.chargeRoom(6));
        assertEquals(40, battery.stored());
    }

    @Test
    public void givesAtMostItsRateAndItsCharge() {
        var battery = battery();
        battery.load(50);
        assertEquals(40, battery.discharge(100, 1));
        assertEquals(0, battery.discharge(1, 1));
        assertEquals("only what is left", 10, battery.discharge(100, 2));
        assertEquals(0, battery.available(3));
    }

    @Test
    public void inAndOutAreCountedApart() {
        var battery = battery();
        battery.load(1_000);
        assertEquals(40, battery.charge(40, 7));
        assertEquals("charging does not use up the discharge rate", 40, battery.discharge(40, 7));
        assertEquals(1_000, battery.stored());
    }

    @Test
    public void neverHoldsMoreThanItsCapacity() {
        var battery = battery();
        battery.load(PowerSettings.BATTERY_CAPACITY - 5);
        assertEquals(5, battery.charge(40, 1));
        assertEquals(100, battery.percent());
        battery.load(Integer.MAX_VALUE);
        assertEquals(PowerSettings.BATTERY_CAPACITY, battery.stored());
    }

    @Test
    public void lampsShowQuarters() {
        var battery = battery();
        assertEquals(0, battery.lamps());
        battery.load(1);
        assertEquals("any charge lights the first lamp", 1, battery.lamps());
        battery.load(PowerSettings.BATTERY_CAPACITY / 2);
        assertEquals(2, battery.lamps());
        battery.load(PowerSettings.BATTERY_CAPACITY / 2 + 1);
        assertEquals(3, battery.lamps());
        battery.load(PowerSettings.BATTERY_CAPACITY);
        assertEquals(4, battery.lamps());
    }

    @Test
    public void ratesAreAveragedOverTheWindow() {
        var battery = battery();
        battery.load(10_000);
        for (int tick = 0; tick < PowerSettings.WINDOW; tick++) {
            battery.charge(14, tick);
            battery.discharge(6, tick);
            battery.tick();
        }
        assertEquals(14, battery.inRate());
        assertEquals(6, battery.outRate());
        assertEquals(SimpleBatteryCore.State.CHARGING, battery.state());
    }

    @Test
    public void statesFollowTheFlow() {
        int capacity = PowerSettings.BATTERY_CAPACITY;
        assertEquals(SimpleBatteryCore.State.FULL, SimpleBatteryCore.state(capacity, capacity, 0, 0));
        assertEquals(SimpleBatteryCore.State.FULL, SimpleBatteryCore.state(capacity, capacity, 0, 6));
        assertEquals(SimpleBatteryCore.State.CHARGING, SimpleBatteryCore.state(1_000, capacity, 14, 0));
        assertEquals(SimpleBatteryCore.State.DISCHARGING, SimpleBatteryCore.state(1_000, capacity, 0, 18));
        assertEquals(SimpleBatteryCore.State.EMPTY, SimpleBatteryCore.state(0, capacity, 0, 0));
        assertEquals("running down to nothing is empty", SimpleBatteryCore.State.EMPTY, SimpleBatteryCore.state(0, capacity, 0, 6));
        assertEquals("charging from nothing", SimpleBatteryCore.State.CHARGING, SimpleBatteryCore.state(0, capacity, 14, 0));
        assertEquals(SimpleBatteryCore.State.IDLE, SimpleBatteryCore.state(1_000, capacity, 0, 0));
        assertEquals("passing on as much as comes in still charges, not idle",
                SimpleBatteryCore.State.CHARGING, SimpleBatteryCore.state(200_000, capacity, 20, 20));
        assertEquals("passing it on while empty, too", SimpleBatteryCore.State.CHARGING, SimpleBatteryCore.state(0, capacity, 20, 20));
        assertEquals("passing it on while full still shows full (decided 2026-12-08)",
                SimpleBatteryCore.State.FULL, SimpleBatteryCore.state(capacity, capacity, 2, 2));
    }

    @Test
    public void theItemBarShowsHowFullItIs() {
        int capacity = PowerSettings.BATTERY_CAPACITY;
        assertEquals("no bar when empty", 0, SimpleBatteryCore.barWidth(0, capacity, 13));
        assertEquals("a little shows one pixel", 1, SimpleBatteryCore.barWidth(1, capacity, 13));
        assertEquals(10, SimpleBatteryCore.barWidth(312_400, capacity, 13));
        assertEquals(13, SimpleBatteryCore.barWidth(capacity, capacity, 13));
        assertEquals("never past the end", 13, SimpleBatteryCore.barWidth(capacity * 2, capacity, 13));
    }
}
