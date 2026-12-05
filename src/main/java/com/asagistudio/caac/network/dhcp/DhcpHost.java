package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.network.naming.NameTable;

/**
 * A host that keeps a {@link DhcpScope} and a {@link NameTable} for each application port, whether or not a DHCP card
 * is installed there.
 */
public interface DhcpHost {
    DhcpScope dhcpScope(int port);

    void setDhcpScope(int port, DhcpScope scope);

    NameTable dhcpNames(int port);

    void setDhcpNames(int port, NameTable names);
}
