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
    public static CableNetwork scan(Level level, BlockPos first) { return scan(level, first, true); }

    /**
     * The routers on the network at {@code first} and their subnets, without asking devices for their addresses:
     * what a device needs to decide on which of its LANs its address belongs.
     */
    public static CableNetwork routersAt(Level level, BlockPos first) { return scan(level, first, false); }

    private static CableNetwork scan(Level level, BlockPos first, boolean addresses) {
        CableNetwork network = new CableNetwork();
        if (!level.hasChunkAt(first) || !(level.getBlockState(first).getBlock() instanceof LanCableBlock)) return network;
        network.fiber = level.getBlockState(first).getBlock() == ModBlocks.FIBER_CABLE.get();
        network.cables = walk(level, first, port -> {
            network.ports.add(port);
            if (port.device() instanceof RouterBlockEntity router)
                router.routerInterface(port.face()).ifPresent(face ->
                        network.gateways.add(new Gateway(router, port.face(), face.subnet(), face.address())));
            return false;
        });
        if (!addresses) return network;
        // Addresses last: a device may hold its address only on the LAN whose router subnet takes it (a generator).
        for (var port : network.ports) {
            port.device().addressOn(port.face(), network).ifPresent(ip -> {
                network.portAddress.put(port, ip);
                network.byAddress.computeIfAbsent(ip, ignored -> new ArrayList<>()).add(port);
            });
        }
        return network;
    }

    /**
     * Whether a running router is on the LAN that {@code from} plugs into: whether its LAN has power right now. Only
     * follows the cables to the first running router; it asks no device for its address.
     */
    public static boolean poweredAt(NetworkDeviceEntity from) {
        for (Direction face : Direction.values()) {
            if (!from.connected(face)) continue;
            BlockPos first = from.getBlockPos().relative(face);
            if (!(from.getLevel().getBlockState(first).getBlock() instanceof LanCableBlock)) continue;
            // A simple device joins all its cables into one LAN, so the first cable tells.
            return walk(from.getLevel(), first, port -> port.device() instanceof RouterBlockEntity router && router.running()) < 0;
        }
        return false;
    }

    /**
     * Follows the cables of one kind from {@code first}, through devices as if they were cable, and shows each device
     * port once to {@code onPort}. Answers the number of cables, or -1 when {@code onPort} said to stop.
     */
    private static int walk(Level level, BlockPos first, java.util.function.Predicate<Port> onPort) {
        Block cableBlock = level.getBlockState(first).getBlock();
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
                    if (onPort.test(port)) return -1;
                }
            }
        }
        return visited.size();
    }

    private final Map<Port, Ipv4Address> portAddress = new HashMap<>();
    /** The address {@code port} holds on this LAN. */
    public Optional<Ipv4Address> addressOf(Port port) { return Optional.ofNullable(portAddress.get(port)); }
    /** The subnet of this LAN's one configured router NIC, or empty when it has none or several. */
    public Optional<Ipv4Subnet> subnet() {
        return gateways.size() == 1 ? Optional.of(gateways.getFirst().subnet()) : Optional.empty();
    }

    public List<Port> owners(Ipv4Address ip) { return byAddress.getOrDefault(ip, List.of()); }
    /** Whether a device other than a router is attached, addressed or not (a Simple Battery does not count). */
    public boolean hasHosts() { return ports.stream().anyMatch(port -> !(port.device() instanceof RouterBlockEntity) && port.device().networkHost()); }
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
