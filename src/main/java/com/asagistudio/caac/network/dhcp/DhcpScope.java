package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Which addresses a DHCP server may lease. Every address follows {@code offerByDefault}
 * except those listed in {@code exceptions}, so "all on" and "all off" stay small for any subnet.
 */
public record DhcpScope(boolean offerByDefault, Set<Ipv4Address> exceptions) {
    /** A new DHCP Server Card leases every host of its subnet. */
    public static final DhcpScope ALL = new DhcpScope(true, Set.of());
    /** Upper bound on individually toggled addresses, which keeps saves and packets bounded. */
    public static final int MAX_EXCEPTIONS = 65_536;

    public DhcpScope {
        exceptions = Set.copyOf(exceptions);
        if (exceptions.size() > MAX_EXCEPTIONS) throw new IllegalArgumentException("Too many DHCP scope exceptions");
    }

    public static DhcpScope all(boolean offered) { return new DhcpScope(offered, Set.of()); }

    public boolean offers(Ipv4Address ip) { return offerByDefault != exceptions.contains(ip); }

    /** Flips one address. Once {@link #MAX_EXCEPTIONS} addresses are flipped, flipping another one does nothing. */
    public DhcpScope toggle(Ipv4Address ip) {
        var next = new HashSet<>(exceptions);
        if (!next.remove(ip)) {
            if (next.size() >= MAX_EXCEPTIONS) return this;
            next.add(ip);
        }
        return new DhcpScope(offerByDefault, next);
    }

    /** The same scope with only the exceptions that are hosts of {@code subnet}. */
    public DhcpScope within(Ipv4Subnet subnet) {
        var inside = new HashSet<Ipv4Address>();
        for (var ip : exceptions) if (subnet.allowsHost(ip)) inside.add(ip);
        return new DhcpScope(offerByDefault, inside);
    }

    /** How many host addresses of {@code subnet} this scope leases. */
    public long offeredHosts(Ipv4Subnet subnet) {
        long flipped = exceptions.stream().filter(subnet::allowsHost).count();
        return offerByDefault ? subnet.hostCount() - flipped : flipped;
    }

    public boolean offersAll(Ipv4Subnet subnet) { return offeredHosts(subnet) == subnet.hostCount(); }

    /** The lowest host of {@code subnet} that this scope leases and nobody holds. */
    public Optional<Ipv4Address> firstOffered(Ipv4Subnet subnet, Set<Ipv4Address> held) {
        if (offerByDefault) return subnet.firstAvailable(ip -> offers(ip) && !held.contains(ip));
        return exceptions.stream().filter(subnet::allowsHost).filter(ip -> !held.contains(ip)).min(Comparator.naturalOrder());
    }
}
