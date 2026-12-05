package com.asagistudio.caac.network.address;

import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

public record Ipv4Subnet(Ipv4Address network, int prefix) {
    public Ipv4Subnet {
        if (prefix < 0 || prefix > 30 || (Integer.toUnsignedLong(network.bits()) % size(prefix)) != 0)
            throw new IllegalArgumentException("Invalid LAN prefix or network address");
    }
    private static long size(int prefix) { return 1L << (32 - prefix); }
    private long start() { return Integer.toUnsignedLong(network.bits()); }
    private long broadcast() { return start() + size(prefix) - 1; }
    public Ipv4Address gateway() { return new Ipv4Address(network.bits() + 1); }
    public boolean contains(Ipv4Address ip) {
        long n = Integer.toUnsignedLong(ip.bits());
        return n >= start() && n <= broadcast();
    }
    /** Any address but the network and broadcast addresses: a router interface may use the gateway or a host address. */
    public boolean allowsInterface(Ipv4Address ip) {
        long n = Integer.toUnsignedLong(ip.bits());
        return n > start() && n < broadcast();
    }
    /** The LAN of {@code prefix} bits that contains {@code ip}, for prefixes /0 through /30. */
    public static Optional<Ipv4Subnet> containing(Ipv4Address ip, int prefix) {
        if (prefix < 0 || prefix > 30) return Optional.empty();
        long network = Integer.toUnsignedLong(ip.bits()) / size(prefix) * size(prefix);
        return Optional.of(new Ipv4Subnet(new Ipv4Address((int)network), prefix));
    }
    public boolean allowsHost(Ipv4Address ip) {
        long n = Integer.toUnsignedLong(ip.bits());
        return n > start() + 1 && n < broadcast();
    }
    /** Host addresses other than the gateway: {@code .2} up to the one before broadcast. */
    public long hostCount() { return size(prefix) - 3; }
    /** The {@code index}-th host address after the gateway, for {@code 0 <= index < hostCount()}. */
    public Ipv4Address host(long index) {
        if (index < 0 || index >= hostCount()) throw new IndexOutOfBoundsException(index);
        return new Ipv4Address((int)(start() + 2 + index));
    }
    public Ipv4Address broadcastAddress() { return new Ipv4Address((int)broadcast()); }
    /**
     * The addresses devices may use, for people to read: {@code 192.168.0.2 - .254} when only the last octet
     * changes (a /24 or narrower), whole addresses otherwise, and the one address when there is just one.
     */
    public String hostRange() {
        var first = host(0);
        var last = host(hostCount() - 1);
        if (first.equals(last)) return first.toString();
        return prefix >= 24 ? first + " - ." + (last.bits() & 255) : first + " - " + last;
    }
    public Optional<Ipv4Address> firstAvailable(Set<Ipv4Address> used) {
        return firstAvailable(ip -> !used.contains(ip));
    }
    public Optional<Ipv4Address> firstAvailable(Predicate<Ipv4Address> free) {
        for (long n = start() + 2; n < broadcast(); n++) {
            var ip = new Ipv4Address((int)n);
            if (free.test(ip)) return Optional.of(ip);
        }
        return Optional.empty();
    }
    public static Optional<Ipv4Subnet> parse(String cidr) {
        var parts = cidr.split("/", -1);
        if (parts.length != 2 || !parts[1].matches("0|[1-9][0-9]?")) return Optional.empty();
        int prefix = Integer.parseInt(parts[1]);
        if (prefix > 30) return Optional.empty();
        return Ipv4Address.parse(parts[0]).filter(ip -> Integer.toUnsignedLong(ip.bits()) % size(prefix) == 0)
                .map(ip -> new Ipv4Subnet(ip, prefix));
    }
    @Override public String toString() { return network + "/" + prefix; }
}
