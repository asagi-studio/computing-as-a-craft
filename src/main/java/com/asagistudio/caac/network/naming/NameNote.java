package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.Optional;

/**
 * What a field's saved name stands for right now, as a screen shows it under the field: the address it is, or why
 * it is none. A field holding an address (or nothing) has no note. Sent to the client in three short values.
 */
public record NameNote(int code, Ipv4Address address) {
    public static final NameNote NONE = new NameNote(0, null);
    private static final int RESOLVED = 1;

    public static NameNote resolved(Ipv4Address address) { return new NameNote(RESOLVED, address); }
    public static NameNote failed(NameLookup.Problem problem) { return new NameNote(problem.code() + RESOLVED, null); }
    /** The note for a destination and what looking it up gave: a name has one, an address none. */
    public static NameNote of(Destination destination, Ipv4Address address, NameLookup.Problem problem) {
        if (!(destination instanceof Destination.Name)) return NONE;
        if (problem != null) return failed(problem);
        return address == null ? NONE : resolved(address);
    }

    public boolean present() { return code != 0; }
    public boolean resolvedNow() { return code == RESOLVED; }
    public Optional<NameLookup.Problem> problem() { return NameLookup.Problem.byCode(code - RESOLVED); }

    /** The values a menu sends: the code, then the address in two halves. */
    public int value(int index) {
        int bits = address == null ? 0 : address.bits();
        return switch (index) {
            case 0 -> code;
            case 1 -> bits >>> 16;
            default -> bits & 65535;
        };
    }
    public static NameNote read(int code, int high, int low) {
        if (code == RESOLVED) return resolved(new Ipv4Address((high << 16) | (low & 65535)));
        return NameLookup.Problem.byCode(code - RESOLVED).map(NameNote::failed).orElse(NONE);
    }
    public static final int VALUES = 3;
}
