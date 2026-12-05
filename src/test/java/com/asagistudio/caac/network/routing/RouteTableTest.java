package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.List;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class RouteTableTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }
    private static Ipv4Subnet net(String value) { return Ipv4Subnet.parse(value).orElseThrow(); }
    private static StaticRoute route(String destination, String nextHop) { return new StaticRoute(net(destination), ip(nextHop)); }
    /** R2 in the guide: a host LAN on 192.168.2.0/24 and a link to R1 on 10.0.0.0/30. */
    private static final List<RouterInterface> R2 = List.of(new RouterInterface(ip("192.168.2.1"), net("192.168.2.0/24")),
            new RouterInterface(ip("10.0.0.2"), net("10.0.0.0/30")));

    @Test
    public void addsAndReplacesByDestination() {
        var added = RouteTable.EMPTY.add(route("192.168.1.0/24", "10.0.0.1"), R2);
        assertNull(added.error());
        assertEquals(List.of(route("192.168.1.0/24", "10.0.0.1")), added.table().routes());
        var replaced = added.table().add(new StaticRoute(net("192.168.1.0/24"), ip("192.168.2.9")), R2);
        assertEquals("same destination replaces", List.of(route("192.168.1.0/24", "192.168.2.9")), replaced.table().routes());
        var removed = replaced.table().remove(net("192.168.1.0/24"));
        assertEquals(RouteTable.EMPTY, removed.table());
        assertEquals("route_missing", removed.table().remove(net("192.168.1.0/24")).error());
    }

    @Test
    public void refusesRoutesThatCannotWork() {
        assertEquals("route_connected", RouteTable.EMPTY.add(route("192.168.2.0/24", "10.0.0.1"), R2).error());
        assertEquals("next_hop_self", RouteTable.EMPTY.add(route("192.168.1.0/24", "10.0.0.2"), R2).error());
        assertEquals("next_hop_not_connected", RouteTable.EMPTY.add(route("192.168.1.0/24", "172.16.0.1"), R2).error());
        assertEquals("broadcast is not a router", "invalid_host", RouteTable.EMPTY.add(route("192.168.1.0/24", "10.0.0.3"), R2).error());
        assertEquals("network is not a router", "invalid_host", RouteTable.EMPTY.add(route("192.168.1.0/24", "10.0.0.0"), R2).error());
    }

    @Test
    public void capsTheTable() {
        var table = RouteTable.EMPTY;
        for (int i = 0; i < RouteTable.MAX_ROUTES; i++) table = table.add(route("172.16." + i + ".0/24", "10.0.0.1"), R2).table();
        assertEquals(RouteTable.MAX_ROUTES, table.routes().size());
        assertEquals("too_many_routes", table.add(route("172.17.0.0/24", "10.0.0.1"), R2).error());
        assertNull("replacing still works when full", table.add(route("172.16.0.0/24", "192.168.2.9"), R2).error());
    }

    @Test
    public void picksTheLongestMatchingPrefix() {
        var table = RouteTable.EMPTY.add(route("0.0.0.0/0", "10.0.0.1"), R2).table()
                .add(route("172.16.0.0/16", "192.168.2.20"), R2).table()
                .add(route("172.16.5.0/24", "192.168.2.30"), R2).table();
        assertEquals(Optional.of(ip("192.168.2.30")), table.lookup(ip("172.16.5.9")).map(StaticRoute::nextHop));
        assertEquals(Optional.of(ip("192.168.2.20")), table.lookup(ip("172.16.9.9")).map(StaticRoute::nextHop));
        assertEquals("default route", Optional.of(ip("10.0.0.1")), table.lookup(ip("8.8.8.8")).map(StaticRoute::nextHop));
        assertEquals("kept in destination order", net("0.0.0.0/0"), table.routes().getFirst().destination());
        assertEquals(Optional.empty(), RouteTable.EMPTY.lookup(ip("8.8.8.8")));
    }
}
