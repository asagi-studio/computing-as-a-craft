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
 * A Simple Router: each face is a NIC that serves one subnet and answers on its gateway ({@code .1}) address.
 * It connects only its own LANs. {@link BasicRouterBlockEntity} adds typed addresses and static routes.
 */
public class RouterBlockEntity extends NetworkDeviceEntity {
    private final EnumMap<Direction, RouterInterface> interfaces = new EnumMap<>(Direction.class);
    public RouterBlockEntity(BlockPos pos, BlockState state) { this(ModBlocks.ROUTER_ENTITY.get(), pos, state); }
    protected RouterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    public Optional<RouterInterface> routerInterface(Direction face) { return Optional.ofNullable(interfaces.get(face)); }
    public Map<Direction, RouterInterface> interfaces() { return Collections.unmodifiableMap(interfaces); }
    public Optional<Ipv4Subnet> subnet(Direction face) { return routerInterface(face).map(RouterInterface::subnet); }
    @Override public Optional<Ipv4Address> address(Direction face) { return routerInterface(face).map(RouterInterface::address); }
    /** Whether this router forwards to other routers by its static routes. */
    public boolean forwardsToRouters() { return false; }
    public RouteTable routes() { return RouteTable.EMPTY; }

    /** What the player types for a face. A Simple Router takes "network/prefix" and answers on the gateway address. */
    protected Optional<RouterInterface> parseInterface(String text) { return Ipv4Subnet.parse(text).map(RouterInterface::gatewayOf); }
    protected String invalidInterfaceMessage() { return "invalid_cidr"; }

    /** A router face takes its address from its interface; hosts cannot be assigned here. */
    @Override public AddressAssignment.Result assign(ServerPlayer player, Direction face, Optional<Ipv4Address> requested) {
        message(player, invalidInterfaceMessage());
        return AddressAssignment.Result.refuse(invalidInterfaceMessage());
    }
    public void clear(Direction face) { interfaces.remove(face); setChanged(); }

    public void configure(ServerPlayer player, Direction face, String text) {
        if (!connected(face)) { message(player, "disconnected"); return; }
        var parsed = parseInterface(text);
        if (parsed.isEmpty()) { message(player, invalidInterfaceMessage()); return; }
        var iface = parsed.get();
        var subnet = iface.subnet();
        for (var entry : interfaces.entrySet()) {
            var other = entry.getValue().subnet();
            if (entry.getKey() != face && (subnet.contains(other.network()) || other.contains(subnet.network()))) {
                message(player, "overlap"); return;
            }
        }
        var error = RouterLinks.check(CableNetwork.scan(this, face), this, face, iface);
        if (error != null) { message(player, error); return; }
        interfaces.put(face, iface);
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
            Ipv4Subnet.parse(subnets.getStringOr(face.getSerializedName(), "")).ifPresent(subnet -> {
                var address = Ipv4Address.parse(addresses.getStringOr(face.getSerializedName(), ""))
                        .filter(subnet::allowsInterface).orElse(subnet.gateway());
                interfaces.put(face, new RouterInterface(address, subnet));
            });
        }
    }
}
