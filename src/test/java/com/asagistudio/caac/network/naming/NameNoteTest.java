package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class NameNoteTest {
    private static final Ipv4Address IP = Ipv4Address.parse("192.168.20.7").orElseThrow();
    private static final Destination KILN1 = Destination.parse("kiln1").destination();
    private static NameNote roundTrip(NameNote note) { return NameNote.read(note.value(0), note.value(1), note.value(2)); }

    @Test
    public void anAddressFieldHasNoNote() {
        assertFalse(NameNote.of(new Destination.Address(IP), IP, null).present());
    }

    @Test
    public void aNameTellsItsAddressOrWhyNot() {
        var resolved = NameNote.of(KILN1, IP, null);
        assertTrue(resolved.resolvedNow());
        assertEquals(IP, roundTrip(resolved).address());
        var failed = NameNote.of(KILN1, null, NameLookup.Problem.MULTIPLE_DHCP);
        assertEquals(Optional.of(NameLookup.Problem.MULTIPLE_DHCP), roundTrip(failed).problem());
        assertFalse(roundTrip(failed).resolvedNow());
        assertEquals(NameNote.NONE, roundTrip(NameNote.NONE));
    }

    @Test
    public void highAddressesSurviveTheHalves() {
        var high = Ipv4Address.parse("255.255.255.254").orElseThrow();
        assertEquals(high, roundTrip(NameNote.resolved(high)).address());
    }
}
