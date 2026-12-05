package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.diagnostics.LanDiagnosis.Nic;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import java.util.List;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class LanDiagnosisTest {
    private static final Ipv4Subnet LAN = Ipv4Subnet.parse("192.168.0.0/24").orElseThrow();
    private static final LanDiagnosis.Router SIMPLE = new LanDiagnosis.Router(LAN, false);
    private static Optional<Ipv4Address> ip(String value) { return Ipv4Address.parse(value); }
    private static Nic host(String address) { return new Nic(new Object(), false, ip(address), List.of()); }
    private static Nic unaddressed() { return new Nic(new Object(), false, Optional.empty(), List.of()); }
    private static Nic router() { return new Nic(new Object(), true, ip("192.168.0.1"), List.of()); }
    private static Nic dhcp(String address, DhcpScope... scopes) {
        return new Nic(new Object(), false, address == null ? Optional.empty() : ip(address), List.of(scopes));
    }
    private static List<String> codes(List<LanReport.Problem> problems) {
        return problems.stream().map(LanReport.Problem::code).toList();
    }

    @Test
    public void healthyLanHasNoProblems() {
        assertEquals(List.of(), LanDiagnosis.problems(List.of(router(), host("192.168.0.2"), dhcp("192.168.0.10", DhcpScope.ALL)), List.of(SIMPLE), false));
        assertEquals("a LAN without DHCP is fine", List.of(), LanDiagnosis.problems(List.of(host("10.0.0.1"), host("10.0.0.2")), List.<LanDiagnosis.Router>of(), false));
    }

    @Test
    public void findsDuplicatesStrayAddressesAndUnaddressedFaces() {
        var problems = LanDiagnosis.problems(List.of(router(), host("192.168.0.2"), host("192.168.0.2"), host("10.0.0.5"),
                host("192.168.0.255"), unaddressed()), List.of(SIMPLE), false);
        assertEquals(List.of("conflict", "outside_subnet", "outside_subnet", "unaddressed"), codes(problems));
        assertEquals(List.of("192.168.0.2", "2"), problems.get(0).args());
        assertEquals("stray addresses in numeric order", List.of("10.0.0.5", "192.168.0.0/24"), problems.get(1).args());
        assertEquals(List.of("192.168.0.255", "192.168.0.0/24"), problems.get(2).args());
        assertEquals(List.of("1"), problems.get(3).args());
    }

    @Test
    public void routerInterfacesAreNotStrayHosts() {
        assertEquals(List.of(), LanDiagnosis.problems(List.of(router()), List.of(SIMPLE), false));
    }

    @Test
    public void basicRoutersMeetOnlyOnFiber() {
        var link = Ipv4Subnet.parse("10.0.0.0/29").orElseThrow();
        var basic = new LanDiagnosis.Router(link, true);
        var faces = List.of(new Nic(new Object(), true, ip("10.0.0.1"), List.of()), new Nic(new Object(), true, ip("10.0.0.2"), List.of()));
        assertEquals("a fiber link", List.of(), LanDiagnosis.problems(faces, List.of(basic, basic), true));
        var onLan = LanDiagnosis.problems(faces, List.of(basic, basic), false);
        assertEquals("routers on a LAN cable", List.of("lan_router_link"), codes(onLan));
        assertEquals(List.of("2"), onLan.getFirst().args());
        var withHost = new java.util.ArrayList<>(faces);
        withHost.add(host("10.0.0.3"));
        var hosts = LanDiagnosis.problems(withHost, List.of(basic, basic), false);
        assertEquals("devices need a single gateway", List.of("multiple_routers"), codes(hosts));
        assertEquals(List.of("2"), hosts.getFirst().args());
        assertEquals("a Simple Router cannot join", List.of("simple_router_link"),
                codes(LanDiagnosis.problems(faces, List.of(basic, new LanDiagnosis.Router(link, false)), true)));
        var other = new LanDiagnosis.Router(Ipv4Subnet.parse("10.0.0.8/29").orElseThrow(), true);
        var mismatch = LanDiagnosis.problems(faces, List.of(basic, other), true);
        assertEquals(List.of("subnet_mismatch"), codes(mismatch));
        assertEquals(List.of("10.0.0.0/29", "10.0.0.8/29"), mismatch.getFirst().args());
        var two = LanDiagnosis.problems(List.of(router(), host("10.9.9.9")),
                List.of(SIMPLE, new LanDiagnosis.Router(Ipv4Subnet.parse("10.0.0.0/8").orElseThrow(), false)), false);
        assertEquals("two routers on a LAN with devices", List.of("multiple_routers"), codes(two));
    }

    @Test
    public void reportsDhcpLikeAutoIpWould() {
        assertEquals(List.of("dhcp_no_router"), codes(LanDiagnosis.problems(List.of(dhcp("10.0.0.5", DhcpScope.ALL)), List.<LanDiagnosis.Router>of(), false)));
        assertEquals(List.of("unaddressed", "dhcp_no_ip"), codes(LanDiagnosis.problems(List.of(router(), dhcp(null, DhcpScope.ALL)), List.of(SIMPLE), false)));
        var two = LanDiagnosis.problems(List.of(router(), dhcp("192.168.0.10", DhcpScope.ALL), dhcp("192.168.0.11", DhcpScope.ALL)), List.of(SIMPLE), false);
        assertEquals(List.of("multiple_dhcp"), codes(two));
        assertEquals(List.of("2"), two.getFirst().args());
        assertEquals("two DHCP cards in one PC", List.of("multiple_dhcp"),
                codes(LanDiagnosis.problems(List.of(router(), dhcp("192.168.0.10", DhcpScope.ALL, DhcpScope.ALL)), List.of(SIMPLE), false)));
        var outside = LanDiagnosis.problems(List.of(router(), dhcp("192.168.1.10", DhcpScope.ALL)), List.of(SIMPLE), false);
        assertEquals(List.of("outside_subnet", "dhcp_outside"), codes(outside));
        assertEquals(List.of("192.168.1.10", "192.168.0.0/24"), outside.get(1).args());
        assertEquals(List.of("dhcp_exhausted"),
                codes(LanDiagnosis.problems(List.of(router(), dhcp("192.168.0.10", DhcpScope.all(false))), List.of(SIMPLE), false)));
    }

    @Test
    public void oneServerReachedThroughTwoFacesIsOneServer() {
        var server = new Object();
        var nics = List.of(router(), new Nic(server, false, ip("192.168.0.10"), List.of(DhcpScope.ALL)),
                new Nic(server, false, ip("192.168.0.11"), List.of(DhcpScope.ALL)));
        assertEquals(List.of(), LanDiagnosis.problems(nics, List.of(SIMPLE), false));
    }
}
