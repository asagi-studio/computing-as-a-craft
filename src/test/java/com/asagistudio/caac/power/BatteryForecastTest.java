package com.asagistudio.caac.power;

import java.util.OptionalInt;
import org.junit.Test;
import static org.junit.Assert.*;

public final class BatteryForecastTest {
    @Test
    public void minutesToFull() {
        // 87,600 FE to go at 6 FE/t is 14,600 ticks: 12.2 minutes.
        assertEquals(OptionalInt.of(12), BatteryForecast.minutesToFull(312_400, 400_000, 6));
        // 400,000 FE at 40 FE/t is 10,000 ticks: 8.3 minutes.
        assertEquals(OptionalInt.of(8), BatteryForecast.minutesToFull(0, 400_000, 40));
    }

    @Test
    public void minutesLeft() {
        // 312,400 FE at 18 FE/t is 17,356 ticks: 14.5 minutes, rounded to 14.
        assertEquals(OptionalInt.of(14), BatteryForecast.minutesLeft(312_400, 18));
        // A full battery for a LAN using 2 FE/t lasts 200,000 ticks: 167 minutes.
        assertEquals(OptionalInt.of(167), BatteryForecast.minutesLeft(400_000, 2));
    }

    @Test
    public void neverSaysZeroMinutes() {
        assertEquals(OptionalInt.of(1), BatteryForecast.minutesToFull(399_990, 400_000, 40));
        assertEquals(OptionalInt.of(1), BatteryForecast.minutesLeft(10, 40));
    }

    @Test
    public void nothingWhenItDoesNotMoveThatWay() {
        assertTrue(BatteryForecast.minutesToFull(1_000, 400_000, 0).isEmpty());
        assertTrue(BatteryForecast.minutesToFull(1_000, 400_000, -6).isEmpty());
        assertTrue(BatteryForecast.minutesToFull(400_000, 400_000, 6).isEmpty());
        assertTrue(BatteryForecast.minutesLeft(1_000, 0).isEmpty());
        assertTrue(BatteryForecast.minutesLeft(0, 18).isEmpty());
    }
}
