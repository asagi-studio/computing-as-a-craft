package com.asagistudio.caac.menu;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

/** What the storage screen shows: the search, most first, by name. */
public final class KindOrderTest {
    private static final List<String> NAMES = List.of("Cobblestone", "Raw Iron", "Iron Ingot", "Charcoal", "oak log");
    private static final List<Long> AMOUNTS = List.of(3_000L, 96L, 24L, 640L, 205L);

    @Test
    public void mostFirst() {
        assertEquals(List.of(0, 3, 4, 1, 2), KindOrder.shown(NAMES, AMOUNTS, "", false));
    }

    @Test
    public void byNameAnyCase() {
        assertEquals(List.of(3, 0, 2, 4, 1), KindOrder.shown(NAMES, AMOUNTS, "", true));
    }

    @Test
    public void searchKeepsNamesHoldingItAnyCase() {
        assertEquals(List.of(1, 2), KindOrder.shown(NAMES, AMOUNTS, "iron", false));
        assertEquals(List.of(2, 1), KindOrder.shown(NAMES, AMOUNTS, " IRON ", true));
        assertEquals(List.of(), KindOrder.shown(NAMES, AMOUNTS, "diamond", false));
    }

    @Test
    public void tiesGoByName() {
        assertEquals(List.of(1, 0), KindOrder.shown(List.of("b", "a"), List.of(5L, 5L), "", false));
    }
}
