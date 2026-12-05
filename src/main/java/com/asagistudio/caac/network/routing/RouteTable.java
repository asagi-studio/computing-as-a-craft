package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** A Basic Router's static routes, kept in destination order. Never reads the world. */
public record RouteTable(List<StaticRoute> routes) {
    public static final int MAX_ROUTES = 32;
    private static final Comparator<StaticRoute> ORDER = Comparator
            .comparing((StaticRoute route) -> route.destination().network())
            .thenComparingInt(route -> route.destination().prefix());
    /** Declared after {@link #ORDER}: the constructor sorts with it. */
    public static final RouteTable EMPTY = new RouteTable(List.of());

    /** {@code table} is the new table on success; otherwise {@code error} names a {@code caac.*} message. */
    public record Change(RouteTable table, String error) {}

    public RouteTable { routes = routes.stream().sorted(ORDER).toList(); }

    /**
     * Adds a route, replacing any route for the same destination. The next hop must be another address on one of
     * {@code interfaces}' subnets, and a directly connected subnet needs no route.
     */
    public Change add(StaticRoute route, Collection<RouterInterface> interfaces) {
        if (interfaces.stream().anyMatch(face -> face.subnet().equals(route.destination()))) return refuse("route_connected");
        if (interfaces.stream().anyMatch(face -> face.address().equals(route.nextHop()))) return refuse("next_hop_self");
        var link = interfaces.stream().filter(face -> face.subnet().contains(route.nextHop())).findFirst();
        if (link.isEmpty()) return refuse("next_hop_not_connected");
        if (!link.get().subnet().allowsInterface(route.nextHop())) return refuse("invalid_host");
        var next = new ArrayList<StaticRoute>();
        for (var existing : routes) if (!existing.destination().equals(route.destination())) next.add(existing);
        if (next.size() >= MAX_ROUTES) return refuse("too_many_routes");
        next.add(route);
        return new Change(new RouteTable(next), null);
    }

    public Change remove(Ipv4Subnet destination) {
        var next = routes.stream().filter(route -> !route.destination().equals(destination)).toList();
        return next.size() == routes.size() ? refuse("route_missing") : new Change(new RouteTable(next), null);
    }

    /** The route whose destination contains {@code address} with the longest prefix. */
    public Optional<StaticRoute> lookup(Ipv4Address address) {
        return routes.stream().filter(route -> route.destination().contains(address))
                .max(Comparator.comparingInt(route -> route.destination().prefix()));
    }

    private static Change refuse(String error) { return new Change(null, error); }
}
