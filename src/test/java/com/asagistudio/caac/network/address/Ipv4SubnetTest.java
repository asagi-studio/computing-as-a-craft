package com.asagistudio.caac.network.address;

import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class Ipv4SubnetTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }

    @Test
    public void rejectsInvalidSubnets() {
        for (String invalid : new String[]{"192.168.0.7/24", "192.168.0.0/31", "0.0.0.0/32", "0.0.0.0/", "0.0.0.0/-1"}) {
            assertTrue(invalid, Ipv4Subnet.parse(invalid).isEmpty());
        }
    }

    @Test
    public void reservesSubnetBoundaries() {
        var lan = Ipv4Subnet.parse("255.255.255.252/30").orElseThrow();
        assertTrue("gateway", lan.gateway().equals(ip("255.255.255.253")));
        for (String reserved : new String[]{"255.255.255.252", "255.255.255.253", "255.255.255.255", "0.0.0.1"}) {
            assertTrue("reserved or outside subnet", !lan.allowsHost(ip(reserved)));
        }
        var host = ip("255.255.255.254");
        assertTrue("only available host", lan.firstAvailable(Set.of()).orElseThrow().equals(host));
        assertTrue("exhausted LAN", lan.firstAvailable(Set.of(host)).isEmpty());
    }

    @Test
    public void indexesHostsAfterGateway() {
        var lan = Ipv4Subnet.parse("192.168.0.0/24").orElseThrow();
        assertTrue("253 hosts", lan.hostCount() == 253);
        assertTrue("first host", lan.host(0).equals(ip("192.168.0.2")));
        assertTrue("last host", lan.host(252).equals(ip("192.168.0.254")));
        assertTrue("/30 has one host", Ipv4Subnet.parse("10.0.0.0/30").orElseThrow().hostCount() == 1);
        var whole = Ipv4Subnet.parse("0.0.0.0/0").orElseThrow();
        assertTrue("/0 counts past int", whole.hostCount() == (1L << 32) - 3);
        assertTrue("/0 last host", whole.host(whole.hostCount() - 1).equals(ip("255.255.255.254")));
        try {
            lan.host(253);
            assertTrue("index past the last host", false);
        } catch (IndexOutOfBoundsException expected) {
            // The list never asks for a row past hostCount().
        }
    }

    @Test
    public void writesTheDeviceRangeAndBroadcast() {
        assertEquals("192.168.20.2 - .254", Ipv4Subnet.parse("192.168.20.0/24").orElseThrow().hostRange());
        assertEquals("narrow subnets share the first three octets", "10.0.0.66 - .126",
                Ipv4Subnet.parse("10.0.0.64/26").orElseThrow().hostRange());
        assertEquals("a /30 has one device address", "10.0.0.2", Ipv4Subnet.parse("10.0.0.0/30").orElseThrow().hostRange());
        assertEquals("wide subnets show whole addresses", "172.16.0.2 - 172.16.255.254",
                Ipv4Subnet.parse("172.16.0.0/16").orElseThrow().hostRange());
        assertEquals("192.168.20.255", Ipv4Subnet.parse("192.168.20.0/24").orElseThrow().broadcastAddress().toString());
        assertEquals("255.255.255.255", Ipv4Subnet.parse("0.0.0.0/0").orElseThrow().broadcastAddress().toString());
    }
}
