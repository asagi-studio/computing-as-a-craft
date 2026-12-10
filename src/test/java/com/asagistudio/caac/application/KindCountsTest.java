package com.asagistudio.caac.application;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** The limits of a storage counted by kind: 54 kinds, 6,912 in all, one kind with no limit of its own. */
public final class KindCountsTest {
    private static KindCounts<String> storage() { return new KindCounts<>(54, 6_912, () -> {}); }

    @Test
    public void oneKindIsOneEntryWithNoLimitOfItsOwn() {
        var s = storage();
        assertEquals(3_000, s.add("cobblestone", 3_000));
        assertEquals(3_000, s.add("cobblestone", 3_000));
        assertEquals(1, s.size());
        assertEquals(6_000, s.amountOf("cobblestone"));
        // Only what fits goes in: 912 of 1,000.
        assertEquals(912, s.add("cobblestone", 1_000));
        assertTrue(s.full());
    }

    @Test
    public void fullStopsEveryKindEvenOnesItHolds() {
        var s = storage();
        s.add("dirt", 6_911);
        s.add("sand", 1);
        assertTrue(s.full());
        assertEquals(0, s.room("dirt"));
        assertEquals(0, s.add("dirt", 1));
        assertEquals(0, s.add("gravel", 1));
    }

    @Test
    public void the55thKindStaysOutButHeldKindsStillGoIn() {
        var s = storage();
        for (int kind = 0; kind < 54; kind++) assertEquals(1, s.add("kind" + kind, 1));
        assertTrue(s.kindsFull());
        assertFalse(s.full());
        assertEquals("A 55th kind does not go in", 0, s.add("kind54", 1));
        assertEquals(0, s.room("kind54"));
        assertEquals("A held kind still goes in", 10, s.add("kind3", 10));
        // When a kind leaves, a new one fits again.
        assertEquals(1, s.remove("kind0", 5));
        assertEquals(1, s.add("kind54", 1));
    }

    @Test
    public void kindsKeepTheOrderTheyCameInAndLeaveWhenEmpty() {
        var s = storage();
        s.add("charcoal", 640);
        s.add("oak_log", 205);
        s.add("charcoal", 1);
        assertEquals(List.of("charcoal", "oak_log"), s.kinds());
        assertEquals(205, s.remove("oak_log", 999));
        assertEquals(List.of("charcoal"), s.kinds());
        assertEquals(641, s.total());
        assertEquals(0, s.remove("oak_log", 1));
    }

    @Test
    public void setGoesPastTheLimitsForLoadingAndTests() {
        var s = storage();
        s.set(0, "stone", 6_912);
        assertTrue(s.full());
        s.set(0, "stone", 0);
        assertTrue(s.isEmpty());
        assertEquals(0, s.total());
        s.set(5, "stone", 3);
        s.set(5, "stone", 4);
        assertEquals("Past the end it adds to the same kind", 7, s.amountOf("stone"));
    }
}
