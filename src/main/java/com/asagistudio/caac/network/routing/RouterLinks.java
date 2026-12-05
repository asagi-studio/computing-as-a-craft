package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.topology.CableNetwork;
import net.minecraft.core.Direction;

/**
 * Where router faces may share a LAN. A LAN with devices has one router face, its gateway. Routers meet only on
 * router-only LANs, all of whose faces belong to Basic Routers on the same subnet.
 */
public final class RouterLinks {
    private RouterLinks() {}

    /** The {@code caac.*} message refusing {@code iface} on {@code router}'s {@code face}, or null when it may be set. */
    public static String check(CableNetwork lan, RouterBlockEntity router, Direction face, RouterInterface iface) {
        var others = lan.gateways().stream().filter(gateway -> gateway.device() != router || gateway.face() != face).toList();
        if (!others.isEmpty()) {
            if (!router.forwardsToRouters() || others.stream().anyMatch(gateway -> !gateway.device().forwardsToRouters()))
                return "simple_router_link";
            if (others.stream().anyMatch(gateway -> !gateway.subnet().equals(iface.subnet()))) return "subnet_mismatch";
            if (lan.hasHosts()) return "multiple_routers";
        }
        if (lan.owners(iface.address()).stream().anyMatch(port -> port.device() != router || port.face() != face)) return "conflict";
        return null;
    }
}
