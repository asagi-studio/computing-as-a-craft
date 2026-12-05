package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.dhcp.DhcpPool;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import java.util.*;

/**
 * Finds configuration problems on one LAN from what was observed there. Never reads the world.
 * DHCP findings use {@link DhcpPool}, so they match what Auto IP would answer.
 */
public final class LanDiagnosis {
    /**
     * One NIC on the LAN. {@code device} identifies the device across its NICs, {@code router} marks a router
     * interface, and {@code dhcpScopes} holds one scope per DHCP application port of the device. {@code optionalAddress}
     * marks a device that works without an address (a generator), so a missing one is no problem.
     */
    public record Nic(Object device, boolean router, Optional<Ipv4Address> address, List<DhcpScope> dhcpScopes,
                      boolean optionalAddress) {
        public Nic(Object device, boolean router, Optional<Ipv4Address> address, List<DhcpScope> dhcpScopes) {
            this(device, router, address, dhcpScopes, false);
        }
    }
    private LanDiagnosis() {}

    /** A configured router face on the LAN; {@code forwards} marks a Basic Router. */
    public record Router(Ipv4Subnet subnet, boolean forwards) {}

    /** {@code fiber} marks a router-to-router link of fiber optic cable, the only place where routers may meet. */
    public static List<LanReport.Problem> problems(List<Nic> nics, List<Router> routers, boolean fiber) {
        var problems = new ArrayList<LanReport.Problem>();
        var subnets = routers.stream().map(Router::subnet).distinct().toList();
        long hosts = nics.stream().filter(nic -> !nic.router()).count();
        if (routers.size() > 1 && !fiber) {
            problems.add(hosts > 0 ? problem("multiple_routers", routers.size()) : problem("lan_router_link", routers.size()));
        } else if (routers.size() > 1) {
            if (routers.stream().anyMatch(router -> !router.forwards())) problems.add(problem("simple_router_link"));
            else if (subnets.size() > 1) problems.add(problem("subnet_mismatch", subnets.get(0), subnets.get(1)));
            if (hosts > 0) problems.add(problem("multiple_routers", routers.size()));
        }
        var holders = new TreeMap<Ipv4Address, Integer>();
        for (var nic : nics) nic.address().ifPresent(ip -> holders.merge(ip, 1, Integer::sum));
        holders.forEach((ip, count) -> { if (count > 1) problems.add(problem("conflict", ip, count)); });
        Optional<Ipv4Subnet> subnet = subnets.size() == 1 ? Optional.of(subnets.getFirst()) : Optional.empty();
        subnet.ifPresent(lan -> nics.stream().filter(nic -> !nic.router()).map(Nic::address).flatMap(Optional::stream)
                .filter(ip -> !lan.allowsHost(ip)).distinct().sorted()
                .forEach(ip -> problems.add(problem("outside_subnet", ip, lan))));
        long unaddressed = nics.stream().filter(nic -> !nic.router() && !nic.optionalAddress() && nic.address().isEmpty()).count();
        if (unaddressed > 0) problems.add(problem("unaddressed", unaddressed));
        if (routers.size() <= 1) dhcpProblem(nics, subnet, holders.keySet()).ifPresent(problems::add);
        return problems.size() > LanReport.MAX_PROBLEMS ? problems.subList(0, LanReport.MAX_PROBLEMS) : problems;
    }

    private static Optional<LanReport.Problem> dhcpProblem(List<Nic> nics, Optional<Ipv4Subnet> subnet, Set<Ipv4Address> held) {
        var addresses = new LinkedHashMap<Object, Optional<Ipv4Address>>();
        var scopes = new HashMap<Object, List<DhcpScope>>();
        for (var nic : nics) {
            if (nic.dhcpScopes().isEmpty()) continue;
            addresses.merge(nic.device(), nic.address(), (a, b) -> a.isEmpty() || (b.isPresent() && b.get().compareTo(a.get()) < 0) ? b : a);
            scopes.putIfAbsent(nic.device(), nic.dhcpScopes());
        }
        if (addresses.isEmpty()) return Optional.empty();
        var servers = new ArrayList<DhcpPool.Server>();
        addresses.forEach((device, address) ->
                address.ifPresent(ip -> scopes.get(device).forEach(scope -> servers.add(new DhcpPool.Server(ip, scope)))));
        boolean unaddressed = addresses.values().stream().anyMatch(Optional::isEmpty);
        var offer = DhcpPool.offer(servers, unaddressed, subnet, Optional.empty(), held);
        if (offer.error() == null) return Optional.empty();
        return Optional.of(switch (offer.error()) {
            case "exhausted" -> problem("dhcp_exhausted");
            case "dhcp_outside" -> problem("dhcp_outside", servers.getFirst().address(), subnet.orElseThrow());
            case "multiple_dhcp" -> problem("multiple_dhcp", servers.size());
            default -> problem(offer.error());
        });
    }

    private static LanReport.Problem problem(String code, Object... args) {
        return new LanReport.Problem(code, Arrays.stream(args).map(String::valueOf).toList());
    }
}
