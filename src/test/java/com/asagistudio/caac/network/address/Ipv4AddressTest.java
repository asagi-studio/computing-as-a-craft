package com.asagistudio.caac.network.address;

import org.junit.Test;
import static org.junit.Assert.assertTrue;

public final class Ipv4AddressTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }

    @Test
    public void parsesIpv4Addresses() {
        for (String invalid : new String[]{"", "256.0.0.1", "01.2.3.4", "1.2.3", "1.2.3.-1"}) {
            assertTrue(invalid, Ipv4Address.parse(invalid).isEmpty());
        }
        assertTrue("unsigned round trip", ip("255.255.255.255").toString().equals("255.255.255.255"));
    }

    @Test
    public void ordersNumerically() {
        assertTrue("10.x before 192.x", ip("10.0.0.2").compareTo(ip("192.168.0.1")) < 0);
        assertTrue("high bit is unsigned", ip("255.255.255.255").compareTo(ip("0.0.0.0")) > 0);
        assertTrue("equal", ip("192.168.0.1").compareTo(ip("192.168.0.1")) == 0);
    }
}
