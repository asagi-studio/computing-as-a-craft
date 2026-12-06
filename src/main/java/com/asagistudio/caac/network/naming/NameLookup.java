package com.asagistudio.caac.network.naming;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Looks a {@code .local} name up in the table of the one DHCP server on a LAN. Whether the LAN can answer is decided
 * as for Auto IP: no DHCP server, one without an address, two or more, no router subnet, or a server outside it all
 * stop the lookup with the same reasons. The caller reports what it found on the LAN; this class never reads the world.
 */
public final class NameLookup {
    /** One DHCP application port on the LAN, answering from {@code address} with its names. */
    public record Server(Ipv4Address address, NameTable names) {}

    /** Why a name gave no address. Shown as {@code caac.name.<name>} with the name as its argument. */
    public enum Problem {
        NOT_FOUND, NO_DHCP, DHCP_NO_IP, MULTIPLE_DHCP, NO_ROUTER, DHCP_OUTSIDE;
        public String key() { return "name." + name().toLowerCase(Locale.ROOT); }
        public static Optional<Problem> byCode(int code) {
            return code >= 1 && code <= values().length ? Optional.of(values()[code - 1]) : Optional.empty();
        }
        /** 1 and up; 0 means no problem. */
        public int code() { return ordinal() + 1; }
    }
    /** The address of a name, or why there is none. */
    public record Answer(Ipv4Address address, Problem problem) {
        static Answer refuse(Problem problem) { return new Answer(null, problem); }
        public boolean ok() { return address != null; }
    }
    private NameLookup() {}

    /** The table that answers names on the LAN, or why the LAN cannot answer. */
    public record Table(NameTable names, Ipv4Subnet subnet, Problem problem) {}

    /**
     * @param servers           every DHCP application port on this LAN whose host has an address here
     * @param unaddressedServer whether a DHCP server device is attached to this LAN without an address
     * @param subnet            the subnet of this LAN's router interface, if one is configured
     */
    public static Table table(List<Server> servers, boolean unaddressedServer, Optional<Ipv4Subnet> subnet) {
        if (servers.isEmpty()) return new Table(null, null, unaddressedServer ? Problem.DHCP_NO_IP : Problem.NO_DHCP);
        if (servers.size() > 1) return new Table(null, null, Problem.MULTIPLE_DHCP);
        if (subnet.isEmpty()) return new Table(null, null, Problem.NO_ROUTER);
        var server = servers.getFirst();
        if (!subnet.get().allowsHost(server.address())) return new Table(null, null, Problem.DHCP_OUTSIDE);
        return new Table(server.names().within(subnet.get()), subnet.get(), null);
    }

    public static Answer resolve(List<Server> servers, boolean unaddressedServer, Optional<Ipv4Subnet> subnet, HostName name) {
        var table = table(servers, unaddressedServer, subnet);
        if (table.problem() != null) return Answer.refuse(table.problem());
        return table.names().address(name.label(), table.subnet()).map(ip -> new Answer(ip, null))
                .orElseGet(() -> Answer.refuse(Problem.NOT_FOUND));
    }
}
