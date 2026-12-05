package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The names a DHCP server keeps for its LAN, like a hosts file: at most one label per address. A label stands for
 * {@code <label>.local}. Names belong to addresses, not devices, so a typed address can have one too. Only the
 * addresses inside the router subnet count; names left outside after the subnet changed are kept but not used.
 */
public record NameTable(Map<Ipv4Address, String> labels) {
    public static final NameTable EMPTY = new NameTable(Map.of());
    /** Upper bound on names per server, which keeps saves and packets bounded. */
    public static final int MAX_NAMES = 1024;

    public NameTable {
        labels = Map.copyOf(labels);
        if (labels.size() > MAX_NAMES) throw new IllegalArgumentException("Too many names");
    }

    public Optional<String> label(Ipv4Address ip) { return Optional.ofNullable(labels.get(ip)); }

    /** The address of {@code label} among the hosts of {@code subnet}. */
    public Optional<Ipv4Address> address(String label, Ipv4Subnet subnet) {
        for (var e : labels.entrySet()) if (e.getValue().equals(label) && subnet.allowsHost(e.getKey())) return Optional.of(e.getKey());
        return Optional.empty();
    }

    /** Only the names of {@code subnet}'s hosts. */
    public NameTable within(Ipv4Subnet subnet) {
        var inside = new HashMap<Ipv4Address, String>();
        labels.forEach((ip, label) -> { if (subnet.allowsHost(ip)) inside.put(ip, label); });
        return new NameTable(inside);
    }

    /**
     * Names {@code ip} (a host of {@code subnet}) {@code name}. A label that another host of the subnet has is refused
     * with that host's address; the same label on an address outside the subnet is unused and gives way.
     * On failure {@code error} names a {@code caac.*} message and {@code taken} the address that holds the name.
     */
    public Assigned assign(Ipv4Address ip, HostName name, Ipv4Subnet subnet) {
        if (!name.domain().equals(HostName.LOCAL)) return Assigned.refuse("name.dns_unavailable", null);
        var holder = address(name.label(), subnet);
        if (holder.isPresent() && !holder.get().equals(ip)) return Assigned.refuse("name.taken", holder.get());
        var next = new HashMap<>(labels);
        next.values().removeIf(name.label()::equals);
        next.put(ip, name.label());
        if (next.size() > MAX_NAMES) return Assigned.refuse("name.full", null);
        return new Assigned(new NameTable(next), null, null);
    }

    public NameTable clear(Ipv4Address ip) {
        if (!labels.containsKey(ip)) return this;
        var next = new HashMap<>(labels);
        next.remove(ip);
        return new NameTable(next);
    }

    public record Assigned(NameTable table, String error, Ipv4Address taken) {
        static Assigned refuse(String error, Ipv4Address taken) { return new Assigned(null, error, taken); }
        public boolean ok() { return error == null; }
    }
}
