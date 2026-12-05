package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.*;
import com.asagistudio.caac.network.address.*;
import com.asagistudio.caac.network.nic.AddressAssignment;
import com.asagistudio.caac.network.routing.RouteTable;
import com.asagistudio.caac.network.routing.RouterInterface;
import com.asagistudio.caac.network.routing.RouterLinks;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

/**
 * A Simple Router: one NIC, whatever face its cables touch, that serves one subnet and answers on its gateway
 * ({@code .1}) address. It is the gateway of its one LAN and forwards nowhere else. {@link BasicRouterBlockEntity}
 * makes each face a separate NIC, with any interface address and static routes.
 */
public class RouterBlockEntity extends NetworkDeviceEntity {
    private final EnumMap<Direction, RouterInterface> interfaces = new EnumMap<>(Direction.class);
    public RouterBlockEntity(BlockPos pos, BlockState state) { this(ModBlocks.ROUTER_ENTITY.get(), pos, state); }
    protected RouterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** Where a face's interface is kept: every face of a single-address router shares one. */
    private Direction slot(Direction face) { return singleAddress() ? Direction.DOWN : face; }
    public Optional<RouterInterface> routerInterface(Direction face) { return Optional.ofNullable(interfaces.get(slot(face))); }
    public Map<Direction, RouterInterface> interfaces() { return Collections.unmodifiableMap(interfaces); }
    public Optional<Ipv4Subnet> subnet(Direction face) { return routerInterface(face).map(RouterInterface::subnet); }
    @Override public Optional<Ipv4Address> address(Direction face) { return routerInterface(face).map(RouterInterface::address); }
    /** Whether this router forwards to other routers by its static routes. */
    public boolean forwardsToRouters() { return false; }
    public RouteTable routes() { return RouteTable.EMPTY; }

    /** What the player types. A Simple Router takes its gateway as "address/prefix", which must be the first host. */
    protected Optional<RouterInterface> parseInterface(String text) { return RouterInterface.parseGateway(text); }
    protected String invalidInterfaceMessage() { return "invalid_gateway"; }

    /** A router face takes its address from its interface; hosts cannot be assigned here. */
    @Override public AddressAssignment.Result assign(ServerPlayer player, Direction face, Optional<Ipv4Address> requested) {
        message(player, invalidInterfaceMessage());
        return AddressAssignment.Result.refuse(invalidInterfaceMessage());
    }
    public void clear(Direction face) { interfaces.remove(slot(face)); setChanged(); }

    public void configure(ServerPlayer player, Direction face, String text) {
        face = nic(face);
        if (!connected(face)) { message(player, "disconnected"); return; }
        var parsed = parseInterface(text);
        if (parsed.isEmpty()) { message(player, invalidInterfaceMessage()); return; }
        var iface = parsed.get();
        var subnet = iface.subnet();
        for (var entry : interfaces.entrySet()) {
            var other = entry.getValue().subnet();
            if (entry.getKey() != slot(face) && (subnet.contains(other.network()) || other.contains(subnet.network()))) {
                message(player, "overlap"); return;
            }
        }
        var error = RouterLinks.check(CableNetwork.scan(this, face), this, face, iface);
        if (error != null) { message(player, error); return; }
        interfaces.put(slot(face), iface);
        setChanged();
    }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        var subnets = out.child("subnets");
        var addresses = out.child("addresses");
        interfaces.forEach((face, iface) -> {
            subnets.putString(face.getSerializedName(), iface.subnet().toString());
            if (!iface.address().equals(iface.subnet().gateway())) addresses.putString(face.getSerializedName(), iface.address().toString());
        });
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        interfaces.clear();
        var subnets = in.childOrEmpty("subnets");
        var addresses = in.childOrEmpty("addresses");
        for (Direction face : Direction.values()) {
            // Older Simple Routers kept a subnet per face. The first one, in face order, becomes the router's.
            if (interfaces.containsKey(slot(face))) continue;
            Ipv4Subnet.parse(subnets.getStringOr(face.getSerializedName(), "")).ifPresent(subnet -> {
                var address = Ipv4Address.parse(addresses.getStringOr(face.getSerializedName(), ""))
                        .filter(subnet::allowsInterface).orElse(subnet.gateway());
                interfaces.put(slot(face), new RouterInterface(address, subnet));
            });
        }
    }
}
