package com.asagistudio.caac.network.address;

import java.util.Optional;

/** Unsigned 32-bit IPv4 address in network byte order. Ordered numerically, so 10.0.0.2 comes before 192.168.0.1. */
public record Ipv4Address(int bits) implements Comparable<Ipv4Address> {
    @Override public int compareTo(Ipv4Address other) { return Integer.compareUnsigned(bits, other.bits); }

    public static Optional<Ipv4Address> parse(String text) {
        String[] octets = text.split("\\.", -1);
        if (octets.length != 4) return Optional.empty();
        int value = 0;
        for (String octet : octets) {
            if (!octet.matches("0|[1-9][0-9]{0,2}")) return Optional.empty();
            int number = Integer.parseInt(octet);
            if (number > 255) return Optional.empty();
            value = (value << 8) | number;
        }
        return Optional.of(new Ipv4Address(value));
    }

    @Override public String toString() {
        return (bits >>> 24) + "." + ((bits >>> 16) & 255) + "." + ((bits >>> 8) & 255) + "." + (bits & 255);
    }
}
