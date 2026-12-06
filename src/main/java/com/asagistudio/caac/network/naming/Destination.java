package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.List;

/**
 * Where a field that names another device points: an IPv4 address, or a name that is looked up each time it is used
 * (so the device keeps being found after its address changes). Fields keep the text, never the address a name had.
 */
public sealed interface Destination {
    /** What the field shows and the save keeps: {@code 192.168.20.7} or {@code kiln1.local}. */
    String text();

    record Address(Ipv4Address ip) implements Destination {
        @Override public String text() { return ip.toString(); }
    }
    record Name(HostName name) implements Destination {
        @Override public String text() { return name.fqdn(); }
    }

    /**
     * Reads what the player typed. Digits and dots only are an IPv4 address. Anything else is a name: a bare
     * {@code kiln1} is read as {@code kiln1.local}. A name in another domain is refused until DNS exists.
     * On failure {@code error} names a {@code caac.*} message with {@code details} as its arguments.
     */
    static Parsed parse(String typed) {
        var text = HostName.fold(typed);
        if (text.matches("[0-9.]*")) {
            return Ipv4Address.parse(text).map(ip -> Parsed.of(new Address(ip))).orElseGet(() -> Parsed.refuse("invalid"));
        }
        int dot = text.indexOf('.');
        var label = dot < 0 ? text : text.substring(0, dot);
        var domain = dot < 0 ? HostName.LOCAL : text.substring(dot + 1);
        if (!domain.equals(HostName.LOCAL)) {
            // "a.b.local" or "kiln1." has a dot the label may not hold; "kiln1.example" asks for a domain DNS would serve.
            if (domain.isEmpty() || domain.endsWith("." + HostName.LOCAL) || !domain.matches("[a-z0-9.-]+"))
                return Parsed.refuse(HostName.Problem.CHARACTERS.key());
            return new Parsed(null, "name.dns_unavailable", List.of(text));
        }
        var name = HostName.local(label);
        return name.ok() ? Parsed.of(new Name(name.name())) : Parsed.refuse(name.problem().key());
    }

    /** A destination, or the {@code caac.*} message that says why the text is none. */
    record Parsed(Destination destination, String error, List<String> details) {
        static Parsed of(Destination destination) { return new Parsed(destination, null, List.of()); }
        static Parsed refuse(String error) { return new Parsed(null, error, List.of()); }
        public boolean ok() { return destination != null; }
    }
}
