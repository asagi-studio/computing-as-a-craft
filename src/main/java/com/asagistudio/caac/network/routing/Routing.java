package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.topology.CableKind;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.power.LanPower;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Finds the LAN that holds a destination address. A host reaches its own LAN directly and other LANs through its
 * LAN's router. A router delivers to its connected subnets; a Basic Router forwards the rest by its static routes to
 * the next Basic Router. The reply must find its way back the same way, or the destination counts as unreachable.
 * A stopped router forwards nothing, and the devices on its LAN neither send nor answer.
 */
public final class Routing {
    /** More routers than this on one path means a loop. */
    public static final int MAX_HOPS = 16;

    /**
     * On success, {@code lan} holds the destination and {@code hops} lists the router addresses passed on the way.
     * Otherwise {@code error} names a {@code caac.*} message with {@code details} as its arguments.
     */
    public record Route(CableNetwork lan, List<Ipv4Address> hops, String error, List<String> details) {
        public Route {
            hops = List.copyOf(hops);
            details = List.copyOf(details);
        }
        static Route refuse(List<Ipv4Address> hops, String error, Object... details) {
            return new Route(null, hops, error, Arrays.stream(details).map(String::valueOf).toList());
        }
    }
    private Routing() {}

    /** Routes a request from {@code sender} on {@code source} to {@code destination}, and checks the reply's way back. */
    public static Route lookup(CableNetwork source, Ipv4Address sender, Ipv4Address destination) {
        var forward = fromHost(source, sender, destination);
        if (forward.error() != null || forward.hops().isEmpty()) return forward;
        var replier = forward.lan().owners(destination);
        if (replier.size() != 1) return forward;
        var back = replier.getFirst().device() instanceof RouterBlockEntity router
                ? fromRouter(router, sender, destination, new ArrayList<>())
                : fromHost(forward.lan(), destination, sender);
        var senders = source.owners(sender);
        if (back.error() != null || back.lan().owners(sender).stream().noneMatch(senders::contains)) {
            var stuck = back.hops().isEmpty() ? destination : back.hops().getLast();
            return Route.refuse(forward.hops(), "no_return_route", destination, sender, stuck);
        }
        return forward;
    }

    /** The router a Basic Router hands {@code nextHop} to, or the {@code caac.*} error that stops it. */
    public record NextHop(RouterBlockEntity router, String error) {}

    /**
     * Basic Routers reach each other only over WAN (fiber optic cable). A Basic Router that answers on the LAN side
     * is refused: it was joined by LAN cable after it was configured, which configuring would have refused.
     */
    public static NextHop nextHop(RouterBlockEntity router, Ipv4Address nextHop) {
        for (Direction face : Direction.values()) {
            var iface = router.routerInterface(face);
            if (iface.isEmpty() || !iface.get().subnet().contains(nextHop) || !router.connected(face)) continue;
            var owners = CableNetwork.scan(router, face).owners(nextHop);
            if (owners.isEmpty()) return new NextHop(null, "next_hop_missing");
            if (owners.size() > 1) return new NextHop(null, "conflict");
            if (!(owners.getFirst().device() instanceof RouterBlockEntity next && next.forwardsToRouters())) {
                return new NextHop(null, "next_hop_not_router");
            }
            boolean overWan = !router.acceptsFiber() || router.cableKind(face) == CableKind.FIBER;
            return overWan ? new NextHop(next, null) : new NextHop(null, "next_hop_lan");
        }
        return new NextHop(null, "next_hop_unreachable");
    }

    private static Route fromHost(CableNetwork lan, Ipv4Address sender, Ipv4Address destination) {
        // Mistakes in the LAN's configuration first: they stay to be fixed whether or not the power is back.
        if (lan.owners(sender).size() != 1) return Route.refuse(List.of(), "conflict");
        var gateways = lan.gateways();
        if (gateways.size() > 1) return Route.refuse(List.of(), "multiple_routers");
        if (gateways.size() == 1) {
            var subnet = gateways.getFirst().subnet();
            if (!subnet.allowsHost(sender)) return Route.refuse(List.of(), "invalid_host");
            // The LAN's own network or broadcast address is no host to reach, power or not.
            if (subnet.contains(destination) && !subnet.allowsInterface(destination)) return Route.refuse(List.of(), "invalid_host");
        }
        // Then power: nothing on a LAN works while its router is stopped, or when it has none to give it power.
        var power = LanPower.of(lan);
        if (!power.running()) return new Route(null, List.of(), power.error(), power.details());
        if (gateways.isEmpty()) return new Route(lan, List.of(), null, List.of());
        var ingress = gateways.getFirst();
        if (ingress.subnet().contains(destination)) return new Route(lan, List.of(), null, List.of());
        if (lan.owners(ingress.address()).size() != 1) return Route.refuse(List.of(), "conflict");
        var hops = new ArrayList<Ipv4Address>();
        hops.add(ingress.address());
        return fromRouter(ingress.device(), destination, null, hops);
    }

    /** Continues from {@code router}. {@code origin} names the router when no hop has been recorded yet. */
    private static Route fromRouter(RouterBlockEntity router, Ipv4Address destination, Ipv4Address origin, List<Ipv4Address> hops) {
        var visited = new HashSet<RouterBlockEntity>();
        while (true) {
            var here = hops.isEmpty() ? (origin != null ? origin : destination) : hops.getLast();
            if (!visited.add(router) || hops.size() > MAX_HOPS) return Route.refuse(hops, "routing_loop", here, destination);
            if (!router.running()) return Route.refuse(hops, "router_stopped", here);
            for (Direction face : Direction.values()) {
                var iface = router.routerInterface(face);
                if (iface.isEmpty() || !iface.get().subnet().contains(destination) || !router.connected(face)) continue;
                if (!iface.get().subnet().allowsInterface(destination)) return Route.refuse(hops, "invalid_host");
                var egress = CableNetwork.scan(router, face);
                if (egress.owners(iface.get().address()).size() != 1) return Route.refuse(hops, "conflict");
                if (egress.gateways().size() > 1 && egress.hasHosts()) return Route.refuse(hops, "multiple_routers");
                return new Route(egress, hops, null, List.of());
            }
            if (!router.forwardsToRouters()) return Route.refuse(hops, "unreachable");
            var route = router.routes().lookup(destination);
            if (route.isEmpty()) return Route.refuse(hops, "no_route", here, destination);
            var next = nextHop(router, route.get().nextHop());
            if (next.error() != null) return Route.refuse(hops, next.error(), here, route.get().nextHop());
            hops.add(route.get().nextHop());
            router = next.router();
        }
    }
}
