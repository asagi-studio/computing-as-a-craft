package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.menu.RoutesMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.routing.RouteTable;
import com.asagistudio.caac.network.routing.RouterInterface;
import com.asagistudio.caac.network.routing.StaticRoute;
import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A Basic Router: each face takes a typed "address/prefix", and static routes forward traffic to other Basic Routers
 * across router-only LANs.
 */
public final class BasicRouterBlockEntity extends RouterBlockEntity {
    private RouteTable routes = RouteTable.EMPTY;
    public BasicRouterBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.BASIC_ROUTER_ENTITY.get(), pos, state); }

    @Override public boolean singleAddress() { return false; }
    @Override public boolean forwardsToRouters() { return true; }
    @Override public RouteTable routes() { return routes; }
    @Override protected Optional<RouterInterface> parseInterface(String text) { return RouterInterface.parse(text); }
    @Override protected String invalidInterfaceMessage() { return "invalid_interface"; }

    /** Adds or replaces the route for a destination, telling the player the result. */
    public boolean addRoute(ServerPlayer player, String destination, String nextHop) {
        var subnet = Ipv4Subnet.parse(destination);
        var hop = Ipv4Address.parse(nextHop);
        if (subnet.isEmpty() || hop.isEmpty()) { message(player, "route_invalid"); return false; }
        var change = routes.add(new StaticRoute(subnet.get(), hop.get()), interfaces().values());
        if (change.error() != null) { message(player, change.error(), RouteTable.MAX_ROUTES); return false; }
        routes = change.table();
        setChanged();
        message(player, "route_added", subnet.get(), hop.get());
        return true;
    }

    public boolean removeRoute(ServerPlayer player, String destination) {
        var subnet = Ipv4Subnet.parse(destination);
        if (subnet.isEmpty()) { message(player, "route_invalid"); return false; }
        var change = routes.remove(subnet.get());
        if (change.error() != null) { message(player, change.error()); return false; }
        routes = change.table();
        setChanged();
        message(player, "route_removed", subnet.get());
        return true;
    }

    /** Opens the route table; Back returns to this router's settings on {@code face}. */
    public void openRoutes(ServerPlayer player, Direction face) {
        RoutesMenu.open(player, this, face, viewer -> openSettings(viewer, face));
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        var list = out.childrenList("routes");
        for (var route : routes.routes()) {
            var entry = list.addChild();
            entry.putString("destination", route.destination().toString());
            entry.putString("next_hop", route.nextHop().toString());
        }
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        var loaded = new ArrayList<StaticRoute>();
        for (var entry : in.childrenListOrEmpty("routes")) {
            var destination = Ipv4Subnet.parse(entry.getStringOr("destination", ""));
            var nextHop = Ipv4Address.parse(entry.getStringOr("next_hop", ""));
            if (destination.isPresent() && nextHop.isPresent() && loaded.size() < RouteTable.MAX_ROUTES)
                loaded.add(new StaticRoute(destination.get(), nextHop.get()));
        }
        routes = new RouteTable(loaded);
    }
}
