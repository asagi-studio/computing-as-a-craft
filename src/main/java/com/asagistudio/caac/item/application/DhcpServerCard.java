package com.asagistudio.caac.item.application;

import com.asagistudio.caac.network.service.Service;
import net.minecraft.world.item.Item;

/** Leases addresses from the router subnet to NICs on the LANs where its PC has an address. */
public final class DhcpServerCard extends Item implements ApplicationCard {
    public DhcpServerCard(Properties properties) { super(properties); }
    @Override public Service service() { return Service.DHCP; }
}
