package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.List;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class NameLookupTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }
    private static final Ipv4Subnet SUBNET = Ipv4Subnet.parse("192.168.20.0/24").orElseThrow();
    private static final Optional<Ipv4Subnet> LAN = Optional.of(SUBNET);
    private static final HostName KILN1 = HostName.local("kiln1").name();
    private static final NameTable NAMES = NameTable.EMPTY.assign(ip("192.168.20.7"), KILN1, SUBNET).table();
    private static NameLookup.Server server(String address) { return new NameLookup.Server(ip(address), NAMES); }

    @Test
    public void findsTheAddressInTheOneServersTable() {
        var answer = NameLookup.resolve(List.of(server("192.168.20.2")), false, LAN, KILN1);
        assertEquals(ip("192.168.20.7"), answer.address());
        assertNull(answer.problem());
    }

    @Test
    public void anUnknownNameIsNotFound() {
        var answer = NameLookup.resolve(List.of(server("192.168.20.2")), false, LAN, HostName.local("kiln9").name());
        assertEquals(NameLookup.Problem.NOT_FOUND, answer.problem());
        assertEquals("name.not_found", answer.problem().key());
    }

    @Test
    public void givesTheReasonsAutoIpGives() {
        assertEquals(NameLookup.Problem.NO_DHCP, NameLookup.resolve(List.of(), false, LAN, KILN1).problem());
        assertEquals(NameLookup.Problem.DHCP_NO_IP, NameLookup.resolve(List.of(), true, LAN, KILN1).problem());
        assertEquals(NameLookup.Problem.MULTIPLE_DHCP,
                NameLookup.resolve(List.of(server("192.168.20.2"), server("192.168.20.3")), false, LAN, KILN1).problem());
        assertEquals(NameLookup.Problem.NO_ROUTER, NameLookup.resolve(List.of(server("192.168.20.2")), false, Optional.empty(), KILN1).problem());
        assertEquals(NameLookup.Problem.DHCP_OUTSIDE, NameLookup.resolve(List.of(server("10.0.0.2")), false, LAN, KILN1).problem());
    }

    @Test
    public void aNameOutsideTheRouterSubnetIsNotUsed() {
        var other = Ipv4Subnet.parse("192.168.30.0/24").orElseThrow();
        var answer = NameLookup.resolve(List.of(server("192.168.30.2")), false, Optional.of(other), KILN1);
        assertEquals(NameLookup.Problem.NOT_FOUND, answer.problem());
    }

    @Test
    public void problemsTravelAsCodes() {
        for (var problem : NameLookup.Problem.values()) assertEquals(Optional.of(problem), NameLookup.Problem.byCode(problem.code()));
        assertEquals(Optional.empty(), NameLookup.Problem.byCode(0));
    }
}
