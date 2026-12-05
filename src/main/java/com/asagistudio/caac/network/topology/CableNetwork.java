package com.asagistudio.caac.network.topology;

import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.cable.lan.CableConnections;
import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * A snapshot of the ports on one connected component of loaded cables of one kind: a LAN of LAN cable, or a
 * router-to-router link of fiber. A device passes the network through: every cable on the faces of one of its NICs
 * belongs to the same network, and the device is one port named by its {@link NetworkDeviceEntity#nic NIC face}.
 */
public final class CableNetwork {
    public record Port(NetworkDeviceEntity device, Direction face) {}
    /** A configured router face on this LAN: the router answers on {@code address} and serves {@code subnet}. */
    public record Gateway(RouterBlockEntity device, Direction face, Ipv4Subnet subnet, Ipv4Address address) {}
    private final List<Gateway> gateways = new ArrayList<>();
    public List<Gateway> gateways() { return Collections.unmodifiableList(gateways); }

    private final List<Port> ports = new ArrayList<>();
    /** Every device face attached to this LAN, with or without an address. */
    public List<Port> ports() { return Collections.unmodifiableList(ports); }

    private final Map<Ipv4Address, List<Port>> byAddress = new HashMap<>();

    private int cables;
    /** Number of cable blocks in this LAN. */
    public int cables() { return cables; }

    private boolean fiber;
    /** Whether this network is fiber optic cable, which only Basic Routers plug into: a router-to-router link. */
    public boolean fiber() { return fiber; }

    public static CableNetwork scan(NetworkDeviceEntity from, Direction face) {
        face = from.nic(face);
        if (!from.connected(face)) return new CableNetwork();
        return scan(from.getLevel(), from.getBlockPos().relative(face));
    }

    /**
     * Scans the network that contains the cable at {@code first}, through cables of the same kind. A device carries
     * the network on from one face to the others of the same NIC, as if it were part of the cable.
     */
    public static CableNetwork scan(Level level, BlockPos first) {
        CableNetwork network = new CableNetwork();
        if (!level.hasChunkAt(first) || !(level.getBlockState(first).getBlock() instanceof LanCableBlock)) return network;
        Block cableBlock = level.getBlockState(first).getBlock();
        network.fiber = cableBlock == ModBlocks.FIBER_CABLE.get();
        var pending = new ArrayDeque<BlockPos>();
        var visited = new HashSet<BlockPos>();
        var bridged = new HashSet<Port>();
        visited.add(first);
        pending.add(first);
        while (!pending.isEmpty()) {
            BlockPos cable = pending.remove();
            for (Direction direction : Direction.values()) {
                BlockPos next = cable.relative(direction);
                if (!level.hasChunkAt(next)) continue;
                if (level.getBlockState(next).is(cableBlock)) {
                    if (!visited.contains(next) && CableConnections.linked(level, cable, direction, next) && visited.add(next)) pending.add(next);
                } else if (level.getBlockEntity(next) instanceof NetworkDeviceEntity device && device.connected(direction.getOpposite())) {
                    Direction side = device.nic(direction.getOpposite());
                    var port = new Port(device, side);
                    if (!bridged.add(port)) continue;
                    for (Direction out : Direction.values()) {
                        BlockPos beyond = next.relative(out);
                        if (device.connected(out) && device.nic(out) == side && visited.add(beyond)) pending.add(beyond);
                    }
                    network.ports.add(port);
                    if (device instanceof RouterBlockEntity router)
                        router.routerInterface(side).ifPresent(face ->
                                network.gateways.add(new Gateway(router, side, face.subnet(), face.address())));
                    device.address(side).ifPresent(ip ->
                        network.byAddress.computeIfAbsent(ip, ignored -> new ArrayList<>()).add(port));
                }
            }
        }
        network.cables = visited.size();
        return network;
    }

    public List<Port> owners(Ipv4Address ip) { return byAddress.getOrDefault(ip, List.of()); }
    /** Whether a device other than a router is attached, addressed or not. */
    public boolean hasHosts() { return ports.stream().anyMatch(port -> !(port.device() instanceof RouterBlockEntity)); }
    /** Every address held on this LAN. */
    public Set<Ipv4Address> addresses() { return Set.copyOf(byAddress.keySet()); }
    /** Addresses held on this LAN by any port other than {@code self}. */
    public Set<Ipv4Address> addressesExcept(Port self) {
        var held = new HashSet<Ipv4Address>();
        byAddress.forEach((ip, owners) -> {
            if (owners.stream().anyMatch(owner -> !owner.equals(self))) held.add(ip);
        });
        return held;
    }
}
