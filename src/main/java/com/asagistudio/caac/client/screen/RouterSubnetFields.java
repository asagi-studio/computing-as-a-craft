package com.asagistudio.caac.client.screen;

/** Editable router inputs. Empty/partial values are validated by the server on submission. */
public record RouterSubnetFields(String address, String prefix) {
    public static RouterSubnetFields fromSaved(String cidr) {
        int separator = cidr.indexOf('/');
        return separator < 0 ? new RouterSubnetFields(cidr, "24")
                : new RouterSubnetFields(cidr.substring(0, separator), cidr.substring(separator + 1));
    }
    public String cidr() { return address + "/" + prefix; }
}
