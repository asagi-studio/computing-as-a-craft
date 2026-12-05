package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class DhcpPoolTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }
    private static final Optional<Ipv4Subnet> LAN = Ipv4Subnet.parse("192.168.0.0/24");
    private static final Ipv4Address GATEWAY = ip("192.168.0.1");
    private static final DhcpPool.Server SERVER = new DhcpPool.Server(ip("192.168.0.10"), DhcpScope.ALL);
    private static DhcpPool.Server server(String address) { return new DhcpPool.Server(ip(address), DhcpScope.ALL); }

    private static DhcpPool.Offer offer(List<DhcpPool.Server> servers, Optional<Ipv4Address> current, Set<Ipv4Address> held) {
        return DhcpPool.offer(servers, false, LAN, current, held);
    }

    @Test
    public void refusesWithoutOneUsableServer() {
        assertEquals("no DHCP", "no_dhcp", DhcpPool.offer(List.of(), false, LAN, Optional.empty(), Set.of()).error());
        assertEquals("server without address", "dhcp_no_ip", DhcpPool.offer(List.of(), true, LAN, Optional.empty(), Set.of()).error());
        assertEquals("two servers", "multiple_dhcp", offer(List.of(SERVER, server("192.168.0.11")), Optional.empty(), Set.of()).error());
        assertEquals("routerless LAN", "dhcp_no_router",
                DhcpPool.offer(List.of(server("10.0.0.5")), false, Optional.empty(), Optional.empty(), Set.of()).error());
        assertEquals("server outside subnet", "dhcp_outside", offer(List.of(server("192.168.1.10")), Optional.empty(), Set.of()).error());
        assertEquals("server on the gateway", "dhcp_outside", offer(List.of(server("192.168.0.1")), Optional.empty(), Set.of()).error());
    }

    @Test
    public void leasesFirstFreeHostAfterGateway() {
        var lease = offer(List.of(SERVER), Optional.empty(), Set.of(GATEWAY, SERVER.address(), ip("192.168.0.2")));
        assertNull(lease.error());
        assertEquals(ip("192.168.0.3"), lease.address());
        assertEquals(SERVER.address(), lease.server());
    }

    @Test
    public void renewsCurrentAddressWhileValid() {
        var held = Set.of(GATEWAY, SERVER.address());
        assertEquals("keeps a free host", ip("192.168.0.50"), offer(List.of(SERVER), Optional.of(ip("192.168.0.50")), held).address());
        assertEquals("replaces a duplicate", ip("192.168.0.3"),
                offer(List.of(SERVER), Optional.of(ip("192.168.0.2")), Set.of(GATEWAY, SERVER.address(), ip("192.168.0.2"))).address());
        assertEquals("replaces an address outside the subnet", ip("192.168.0.2"),
                offer(List.of(SERVER), Optional.of(ip("10.0.0.2")), held).address());
        assertEquals("replaces the broadcast address", ip("192.168.0.2"),
                offer(List.of(SERVER), Optional.of(ip("192.168.0.255")), held).address());
    }

    @Test
    public void leasesOnlyCheckedAddresses() {
        var held = Set.of(GATEWAY, ip("192.168.0.10"));
        var skipTwo = new DhcpPool.Server(ip("192.168.0.10"), DhcpScope.ALL.toggle(ip("192.168.0.2")));
        assertEquals("skips an unchecked host", ip("192.168.0.3"), offer(List.of(skipTwo), Optional.empty(), held).address());
        assertEquals("an unchecked lease moves on renewal", ip("192.168.0.3"),
                offer(List.of(skipTwo), Optional.of(ip("192.168.0.2")), held).address());
        var onlyFifty = new DhcpPool.Server(ip("192.168.0.10"), DhcpScope.all(false).toggle(ip("192.168.0.50")));
        assertEquals("only the checked host", ip("192.168.0.50"), offer(List.of(onlyFifty), Optional.empty(), held).address());
        assertEquals("checked host taken", "exhausted",
                offer(List.of(onlyFifty), Optional.empty(), Set.of(GATEWAY, ip("192.168.0.50"))).error());
        var none = new DhcpPool.Server(ip("192.168.0.10"), DhcpScope.all(false));
        assertEquals("nothing checked", "exhausted", offer(List.of(none), Optional.empty(), held).error());
    }

    @Test
    public void exhaustsSmallSubnet() {
        var link = Ipv4Subnet.parse("192.168.1.252/30");
        var only = server("192.168.1.254");
        var full = DhcpPool.offer(List.of(only), false, link, Optional.empty(), Set.of(ip("192.168.1.253"), only.address()));
        assertEquals("exhausted", full.error());
        assertEquals("the server itself renews", only.address(),
                DhcpPool.offer(List.of(only), false, link, Optional.of(only.address()), Set.of(ip("192.168.1.253"))).address());
    }
}
