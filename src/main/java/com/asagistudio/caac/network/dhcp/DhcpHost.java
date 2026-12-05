package com.asagistudio.caac.network.dhcp;

/** A host that keeps a {@link DhcpScope} for each application port, whether or not a DHCP card is installed there. */
public interface DhcpHost {
    DhcpScope dhcpScope(int port);

    void setDhcpScope(int port, DhcpScope scope);
}
