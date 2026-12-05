package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class RouterInterfaceTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }

    @Test
    public void parsesAnAddressWithItsPrefix() {
        var link = RouterInterface.parse("10.0.0.2/30").orElseThrow();
        assertEquals(ip("10.0.0.2"), link.address());
        assertEquals(Ipv4Subnet.parse("10.0.0.0/30").orElseThrow(), link.subnet());
        assertEquals("round trip", "10.0.0.2/30", link.toString());
        assertEquals("gateway is allowed", ip("192.168.0.1"), RouterInterface.parse("192.168.0.1/24").orElseThrow().address());
        assertEquals("any host is allowed", ip("192.168.0.254"), RouterInterface.parse("192.168.0.254/24").orElseThrow().address());
    }

    @Test
    public void refusesReservedAndMalformedInterfaces() {
        for (String invalid : new String[]{"10.0.0.0/30", "10.0.0.3/30", "10.0.0.1/31", "10.0.0.1", "10.0.0.1/", "300.0.0.1/24", "10.0.0.1/024"}) {
            assertTrue(invalid, RouterInterface.parse(invalid).isEmpty());
        }
    }

    @Test
    public void simpleRoutersAnswerOnTheGateway() {
        var lan = Ipv4Subnet.parse("192.168.5.0/24").orElseThrow();
        assertEquals(new RouterInterface(ip("192.168.5.1"), lan), RouterInterface.gatewayOf(lan));
    }

    @Test
    public void simpleRoutersTakeTheirGateway() {
        var gateway = RouterInterface.gatewayOf(Ipv4Subnet.parse("192.168.0.0/24").orElseThrow());
        assertEquals("the gateway itself", gateway, RouterInterface.parseGateway("192.168.0.1/24").orElseThrow());
        assertEquals("the network address of older worlds", gateway, RouterInterface.parseGateway("192.168.0.0/24").orElseThrow());
        assertEquals("smallest subnet", ip("10.0.0.1"), RouterInterface.parseGateway("10.0.0.1/30").orElseThrow().address());
        assertEquals("widest subnet", ip("0.0.0.1"), RouterInterface.parseGateway("0.0.0.1/0").orElseThrow().address());
        for (String invalid : new String[]{"192.168.0.7/24", "192.168.0.254/24", "192.168.0.255/24", "10.0.0.2/30",
                "10.0.0.1/31", "192.168.0.1", "192.168.0.1/", "192.168.0.1/024", "300.0.0.1/24"}) {
            assertTrue(invalid, RouterInterface.parseGateway(invalid).isEmpty());
        }
    }
}
