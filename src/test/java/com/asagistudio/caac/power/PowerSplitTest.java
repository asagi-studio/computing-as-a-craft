package com.asagistudio.caac.power;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PowerSplitTest {
    @Test
    public void sharesEquallyWhenEveryoneHasRoom() {
        assertArrayEquals(new int[]{10, 10}, PowerSplit.split(20, new int[]{1000, 1000}));
        assertArrayEquals("the leftover goes to the first", new int[]{7, 7, 6}, PowerSplit.split(20, new int[]{100, 100, 100}));
    }

    @Test
    public void passesOnWhatAFullRouterCannotTake() {
        assertArrayEquals(new int[]{2, 18}, PowerSplit.split(20, new int[]{2, 1000}));
        assertArrayEquals(new int[]{0, 5, 15}, PowerSplit.split(20, new int[]{0, 5, 1000}));
    }

    @Test
    public void keepsWhatNobodyCanTake() {
        assertArrayEquals(new int[]{3, 4}, PowerSplit.split(20, new int[]{3, 4}));
        assertArrayEquals(new int[]{}, PowerSplit.split(20, new int[]{}));
        assertArrayEquals(new int[]{0, 0}, PowerSplit.split(0, new int[]{10, 10}));
    }

    @Test
    public void lessThanOneEachGoesToTheFirst() {
        assertArrayEquals(new int[]{1, 1, 0}, PowerSplit.split(2, new int[]{5, 5, 5}));
    }

    @Test
    public void offeredSharesAddUp() {
        assertEquals(7, PowerSplit.offered(20, 3, 0));
        assertEquals(6, PowerSplit.offered(20, 3, 2));
        assertEquals(20, PowerSplit.offered(20, 3, 0) + PowerSplit.offered(20, 3, 1) + PowerSplit.offered(20, 3, 2));
        assertEquals(0, PowerSplit.offered(20, 0, 0));
    }
}
