package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.Optional;

/** Editable router inputs. Empty/partial values are validated by the server on submission. */
public record RouterSubnetFields(String address, String prefix) {
    public static RouterSubnetFields fromSaved(String cidr) {
        int separator = cidr.indexOf('/');
        return separator < 0 ? new RouterSubnetFields(cidr, "24")
                : new RouterSubnetFields(cidr.substring(0, separator), cidr.substring(separator + 1));
    }
    public String cidr() { return address + "/" + prefix; }

    /** The subnet the typed address and prefix fall in, and the first and last addresses devices may use there. */
    public record Preview(Ipv4Subnet subnet, Ipv4Address firstHost, Ipv4Address lastHost) {
        /** The device range, with only the last octet shown when the subnet is /24 or narrower. */
        public String hosts() {
            if (subnet.prefix() < 24) return firstHost.equals(lastHost) ? firstHost.toString() : firstHost + "\uFF5E" + lastHost;
            String first = "." + (firstHost.bits() & 255);
            return firstHost.equals(lastHost) ? first : first + "\uFF5E." + (lastHost.bits() & 255);
        }
    }

    /** What the fields describe so far, or empty while they are incomplete or out of range. */
    public Optional<Preview> preview() {
        if (!prefix.matches("0|[1-9][0-9]?")) return Optional.empty();
        int length = Integer.parseInt(prefix);
        return Ipv4Address.parse(address).flatMap(ip -> Ipv4Subnet.containing(ip, length))
                .filter(subnet -> subnet.hostCount() > 0)
                .map(subnet -> new Preview(subnet, subnet.host(0), subnet.host(subnet.hostCount() - 1)));
    }
}
