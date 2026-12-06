package com.asagistudio.caac.network.naming;

import java.util.Locale;
import java.util.Optional;

/**
 * A device name a player gives an address: one label under a top-level domain, such as {@code kiln1.local}. A label
 * is 1 to {@link #MAX_LABEL} of a-z, 0-9 and "-", with at least one letter (so it never reads as an address) and no
 * "-" at either end. Upper case is read as lower case. A DHCP server's names are always under {@link #LOCAL}; a DNS
 * server, later, will serve a domain of its own.
 */
public record HostName(String label, String domain) {
    /** The domain of the names a DHCP server keeps for its own LAN. */
    public static final String LOCAL = "local";
    public static final int MAX_LABEL = 15;

    /** Why a label cannot be a name. Shown as {@code caac.name.problem.<name>}. */
    public enum Problem {
        EMPTY, CHARACTERS, TOO_LONG, HYPHEN_EDGE, NO_LETTER;
        public String key() { return "name.problem." + name().toLowerCase(Locale.ROOT); }
    }

    public HostName {
        if (problem(label).isPresent()) throw new IllegalArgumentException("Bad name label: " + label);
        if (!domain.equals(fold(domain))) throw new IllegalArgumentException("Bad domain: " + domain);
    }

    /** {@code kiln1.local}. */
    public String fqdn() { return label + "." + domain; }
    @Override public String toString() { return fqdn(); }

    /** What the player typed, read as lower case. */
    public static String fold(String text) { return text.strip().toLowerCase(Locale.ROOT); }

    /** Why {@code label} (already folded) is no name, or empty when it is one. */
    public static Optional<Problem> problem(String label) {
        if (label.isEmpty()) return Optional.of(Problem.EMPTY);
        if (!label.matches("[a-z0-9-]*")) return Optional.of(Problem.CHARACTERS);
        if (label.length() > MAX_LABEL) return Optional.of(Problem.TOO_LONG);
        if (label.startsWith("-") || label.endsWith("-")) return Optional.of(Problem.HYPHEN_EDGE);
        if (!label.matches(".*[a-z].*")) return Optional.of(Problem.NO_LETTER);
        return Optional.empty();
    }

    /** A name under {@link #LOCAL} from a typed label (folded first), or why it is none. */
    public static Parsed local(String typed) {
        var label = fold(typed);
        return problem(label).map(Parsed::refuse).orElseGet(() -> new Parsed(new HostName(label, LOCAL), null));
    }

    /** A name, or the problem with what was typed. */
    public record Parsed(HostName name, Problem problem) {
        static Parsed refuse(Problem problem) { return new Parsed(null, problem); }
        public boolean ok() { return name != null; }
    }
}
