package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class DestinationTest {
    private static Destination parsed(String typed) {
        var parsed = Destination.parse(typed);
        assertTrue(typed + " " + parsed.error(), parsed.ok());
        return parsed.destination();
    }
    private static String error(String typed) {
        var parsed = Destination.parse(typed);
        assertFalse(typed, parsed.ok());
        return parsed.error();
    }

    @Test
    public void digitsAndDotsAreAnAddress() {
        assertEquals(new Destination.Address(Ipv4Address.parse("192.168.20.7").orElseThrow()), parsed("192.168.20.7"));
        assertEquals("invalid", error("192.168.20"));
        assertEquals("invalid", error("192.168.20.256"));
        assertEquals("invalid", error("1234"));
    }

    @Test
    public void aNameKeepsItsTextAndFoldsCase() {
        var name = parsed("Kiln1.LOCAL");
        assertTrue(name instanceof Destination.Name);
        assertEquals("kiln1.local", name.text());
    }

    @Test
    public void aBareLabelIsReadUnderLocal() {
        assertEquals("kiln1.local", parsed("kiln1").text());
        assertEquals(parsed("kiln1.local"), parsed("kiln1"));
    }

    @Test
    public void anotherDomainWaitsForDns() {
        var parsed = Destination.parse("kiln1.example");
        assertEquals("name.dns_unavailable", parsed.error());
        assertEquals(List.of("kiln1.example"), parsed.details());
    }

    @Test
    public void aBadLabelSaysWhy() {
        assertEquals("name.problem.too_long", error("a".repeat(16) + ".local"));
        assertEquals("name.problem.hyphen_edge", error("-kiln.local"));
        assertEquals("name.problem.characters", error("a.b.local"));
        assertEquals("name.problem.characters", error("kiln1."));
        assertEquals("name.problem.characters", error("kiln_1"));
        assertEquals("name.problem.empty", error(".local"));
    }
}
