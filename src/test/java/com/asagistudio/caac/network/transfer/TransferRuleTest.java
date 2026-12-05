package com.asagistudio.caac.network.transfer;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TransferRuleTest {
    @Test
    public void aReceiverThatKeepsDataTakesOnlyWhatFits() {
        assertEquals(TransferRule.Outcome.SEND, TransferRule.decide(true, true));
        assertEquals("a full storage or queue leaves the item with the sender",
                TransferRule.Outcome.KEEP, TransferRule.decide(true, false));
    }

    @Test
    public void anExporterTakesEverythingAndDropsTheRest() {
        assertEquals(TransferRule.Outcome.SEND, TransferRule.decide(false, false));
        assertEquals(TransferRule.Landing.STORED, TransferRule.land(true));
        assertEquals(TransferRule.Landing.DROPPED, TransferRule.land(false));
    }

    @Test
    public void sendEverythingIgnoresTheFilter() {
        assertTrue(TransferRule.passes(FilterMode.ALL, List.of(), "coal"));
        assertTrue(TransferRule.passes(FilterMode.ALL, List.of("iron"), "coal"));
        assertFalse(TransferRule.filterEmptyStops(FilterMode.ALL, true));
    }

    @Test
    public void filterItemsOnlySendsTheNamedKindsAndNothingWhenEmpty() {
        assertTrue(TransferRule.passes(FilterMode.LISTED, List.of("coal", "iron"), "iron"));
        assertFalse(TransferRule.passes(FilterMode.LISTED, List.of("coal"), "iron"));
        assertFalse("an empty filter sends nothing", TransferRule.passes(FilterMode.LISTED, List.of(), "coal"));
        assertTrue(TransferRule.filterEmptyStops(FilterMode.LISTED, true));
        assertFalse(TransferRule.filterEmptyStops(FilterMode.LISTED, false));
    }

    @Test
    public void modesToggleAndOldCardsKeepTheirMeaning() {
        assertEquals(FilterMode.LISTED, FilterMode.ALL.toggled());
        assertEquals(FilterMode.ALL, FilterMode.LISTED.toggled());
        assertEquals("a card saved with filter items sent only those", FilterMode.LISTED, FilterMode.fromOldFilter(false));
        assertEquals("a card saved with an empty filter sent everything", FilterMode.ALL, FilterMode.fromOldFilter(true));
        assertEquals(FilterMode.ALL, FilterMode.byOrdinal(-1));
        assertEquals(FilterMode.LISTED, FilterMode.byOrdinal(FilterMode.LISTED.ordinal()));
    }

    @Test
    public void speedsStepWithinTheSimpleLimit() {
        assertEquals(8, TransferSpeed.SIMPLE_MAX.interval());
        assertEquals(10, TransferSpeed.FAST.interval());
        assertEquals(20, TransferSpeed.SLOW.interval());
        assertEquals(40, TransferSpeed.SLOWEST.interval());
        assertEquals("2.5 items a second is the top", TransferSpeed.SIMPLE_MAX, TransferSpeed.SIMPLE_MAX.faster());
        assertEquals("0.5 a second steps down to stopped", TransferSpeed.STOPPED, TransferSpeed.SLOWEST.slower());
        assertEquals(TransferSpeed.STOPPED, TransferSpeed.STOPPED.slower());
        assertEquals(TransferSpeed.SLOWEST, TransferSpeed.STOPPED.faster());
        assertFalse(TransferSpeed.STOPPED.moves());
        assertTrue(TransferSpeed.SLOWEST.moves());
        assertEquals("0", TransferSpeed.STOPPED.perSecond());
        assertFalse(TransferStatus.STOPPED.fine());
        assertEquals(TransferSpeed.FAST, TransferSpeed.SLOW.faster());
        assertEquals("1.0", TransferSpeed.SLOW.perSecond());
        assertEquals(TransferSpeed.SIMPLE_MAX, TransferSpeed.byOrdinal(99));
    }

    @Test
    public void thePacerLetsOneItemGoPerInterval() {
        var pacer = new Pacer();
        int sent = 0;
        for (int tick = 0; tick < 80; tick++) if (pacer.tick(8)) sent++;
        assertEquals("80 ticks at 8 ticks an item", 10, sent);
        var first = new Pacer();
        assertTrue("the first item goes at once", first.tick(40));
        assertFalse(first.tick(40));
    }

    @Test
    public void locateErrorsReadAsStatuses() {
        assertEquals(TransferStatus.NO_APP, TransferStatus.ofLocateError("no_card"));
        assertEquals(TransferStatus.NO_APP, TransferStatus.ofLocateError("invalid_port"));
        assertEquals(TransferStatus.NETWORK_DOWN, TransferStatus.ofLocateError("router_stopped"));
        assertEquals(TransferStatus.UNREACHABLE, TransferStatus.ofLocateError("no_route"));
        assertFalse(TransferStatus.FULL.fine());
        assertTrue(TransferStatus.SENDING.fine());
    }

    @Test
    public void aConsumerTakesOnlyWhatItsDestinationCanTakeNow() {
        assertTrue(TransferRule.consumerTakes(true));
        assertFalse("a full destination, an exporter too, keeps the event in the topic", TransferRule.consumerTakes(false));
        // A transporter or importer still sends to an exporter without asking: the exporter drops what overflows.
        assertEquals(TransferRule.Outcome.SEND, TransferRule.decide(false, false));
    }
}
