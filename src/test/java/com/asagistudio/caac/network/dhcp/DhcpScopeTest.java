package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class DhcpScopeTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }
    private static final Ipv4Subnet LAN = Ipv4Subnet.parse("192.168.0.0/24").orElseThrow();

    @Test
    public void newScopeOffersEveryHost() {
        assertTrue("first host", DhcpScope.ALL.offers(ip("192.168.0.2")));
        assertEquals("all 253 hosts", 253L, DhcpScope.ALL.offeredHosts(LAN));
        assertTrue("select all is checked", DhcpScope.ALL.offersAll(LAN));
    }

    @Test
    public void togglesSingleAddresses() {
        var scope = DhcpScope.ALL.toggle(ip("192.168.0.2"));
        assertTrue("unchecked", !scope.offers(ip("192.168.0.2")));
        assertEquals("252 left", 252L, scope.offeredHosts(LAN));
        assertTrue("select all clears", !scope.offersAll(LAN));
        assertEquals("toggling back restores", DhcpScope.ALL, scope.toggle(ip("192.168.0.2")));
        var single = DhcpScope.all(false).toggle(ip("192.168.0.9"));
        assertEquals("only one checked", 1L, single.offeredHosts(LAN));
        assertTrue("checked one", single.offers(ip("192.168.0.9")) && !single.offers(ip("192.168.0.8")));
    }

    @Test
    public void selectAllFollowsTheLastHost() {
        var lan = Ipv4Subnet.parse("10.0.0.0/29").orElseThrow();
        var scope = DhcpScope.all(false);
        for (long i = 0; i < lan.hostCount(); i++) scope = scope.toggle(lan.host(i));
        assertTrue("checking every host one by one checks select all", scope.offersAll(lan));
        assertTrue("unchecking one host clears select all", !scope.toggle(lan.host(0)).offersAll(lan));
    }

    @Test
    public void countsOnlyHostsOfTheSubnet() {
        var scope = DhcpScope.ALL.toggle(ip("10.0.0.2")).toggle(ip("192.168.0.1")).toggle(ip("192.168.0.255"));
        assertTrue("other LANs, gateway and broadcast do not count", scope.offersAll(LAN));
        assertEquals("within keeps subnet hosts only", Set.of(ip("192.168.0.3")),
                DhcpScope.ALL.toggle(ip("10.0.0.2")).toggle(ip("192.168.0.3")).within(LAN).exceptions());
    }

    @Test
    public void firstOfferedSkipsUncheckedAndHeld() {
        var held = Set.of(ip("192.168.0.3"));
        assertEquals(Optional.of(ip("192.168.0.4")), DhcpScope.ALL.toggle(ip("192.168.0.2")).firstOffered(LAN, held));
        var picked = DhcpScope.all(false).toggle(ip("192.168.0.200")).toggle(ip("192.168.0.3")).toggle(ip("192.168.0.20"));
        assertEquals("lowest checked free host", Optional.of(ip("192.168.0.20")), picked.firstOffered(LAN, held));
        assertEquals("nothing checked", Optional.empty(), DhcpScope.all(false).firstOffered(LAN, Set.of()));
    }

    @Test
    public void capsIndividualToggles() {
        var exceptions = new HashSet<Ipv4Address>();
        for (int i = 0; i < DhcpScope.MAX_EXCEPTIONS; i++) exceptions.add(new Ipv4Address(0x0a000000 + i));
        var full = new DhcpScope(true, exceptions);
        assertEquals("one more address is ignored", full, full.toggle(ip("192.168.0.2")));
        assertTrue("a listed address can still be toggled back", full.toggle(new Ipv4Address(0x0a000000)).offers(new Ipv4Address(0x0a000000)));
    }
}
