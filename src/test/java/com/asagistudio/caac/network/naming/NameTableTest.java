package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.HashMap;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class NameTableTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }
    private static HostName name(String label) { return HostName.local(label).name(); }
    private static final Ipv4Subnet LAN = Ipv4Subnet.parse("192.168.20.0/24").orElseThrow();

    @Test
    public void namesAnAddressAndFindsItByName() {
        var table = NameTable.EMPTY.assign(ip("192.168.20.7"), name("kiln1"), LAN).table();
        assertEquals(Optional.of("kiln1"), table.label(ip("192.168.20.7")));
        assertEquals(Optional.of(ip("192.168.20.7")), table.address("kiln1", LAN));
        assertEquals(Optional.empty(), table.address("kiln2", LAN));
    }

    @Test
    public void oneNamePerAddress() {
        var table = NameTable.EMPTY.assign(ip("192.168.20.7"), name("kiln1"), LAN).table()
                .assign(ip("192.168.20.7"), name("oven"), LAN).table();
        assertEquals(Optional.of("oven"), table.label(ip("192.168.20.7")));
        assertEquals(Optional.empty(), table.address("kiln1", LAN));
        assertEquals(1, table.labels().size());
    }

    @Test
    public void aNameIsUsedOncePerLan() {
        var table = NameTable.EMPTY.assign(ip("192.168.20.8"), name("kiln2"), LAN).table();
        var taken = table.assign(ip("192.168.20.7"), name("kiln2"), LAN);
        assertFalse(taken.ok());
        assertEquals("name.taken", taken.error());
        assertEquals(ip("192.168.20.8"), taken.taken());
        // Naming the same address again is no conflict.
        assertTrue(table.assign(ip("192.168.20.8"), name("kiln2"), LAN).ok());
    }

    @Test
    public void aNameLeftOutsideTheSubnetGivesWay() {
        var old = NameTable.EMPTY.assign(ip("10.0.0.5"), name("kiln1"), Ipv4Subnet.parse("10.0.0.0/24").orElseThrow()).table();
        assertEquals(Optional.empty(), old.address("kiln1", LAN));
        var table = old.assign(ip("192.168.20.7"), name("kiln1"), LAN).table();
        assertEquals(Optional.of(ip("192.168.20.7")), table.address("kiln1", LAN));
        assertEquals(Optional.empty(), table.label(ip("10.0.0.5")));
        assertEquals(0, table.within(LAN).labels().size() - 1);
    }

    @Test
    public void clearingRemovesTheName() {
        var table = NameTable.EMPTY.assign(ip("192.168.20.7"), name("kiln1"), LAN).table().clear(ip("192.168.20.7"));
        assertTrue(table.labels().isEmpty());
        assertEquals(table, table.clear(ip("192.168.20.9")));
    }

    @Test
    public void holdsABoundedNumberOfNames() {
        var labels = new HashMap<Ipv4Address, String>();
        var wide = Ipv4Subnet.parse("10.0.0.0/16").orElseThrow();
        for (int i = 0; i < NameTable.MAX_NAMES; i++) labels.put(wide.host(i), "n" + i);
        var full = new NameTable(labels);
        var refused = full.assign(wide.host(NameTable.MAX_NAMES), name("extra"), wide);
        assertEquals("name.full", refused.error());
        assertTrue(full.assign(wide.host(0), name("renamed"), wide).ok());
    }
}
