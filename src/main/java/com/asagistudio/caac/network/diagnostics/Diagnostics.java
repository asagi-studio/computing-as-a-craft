package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.naming.LanNames;
import com.asagistudio.caac.network.routing.RouterInterface;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.topology.CableKind;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerDiagnosis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Builds network tester reports from scanned LANs. */
public final class Diagnostics {
    /** Addressed NICs first in address order, then unaddressed NICs by position. */
    private static final Comparator<LanReport.Node> NODE_ORDER = Comparator
            .comparing((LanReport.Node node) -> node.address().isEmpty())
            .thenComparing(node -> node.address().orElse(null), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(LanReport.Node::pos)
            .thenComparing(LanReport.Node::face);
    private Diagnostics() {}

    public static LanReport lan(CableNetwork network) {
        var gateways = network.gateways().stream().map(gateway -> new LanReport.Gateway(gateway.device().getBlockPos(),
                gateway.device().nicKey(gateway.face()), gateway.subnet(), gateway.address(), gateway.device().forwardsToRouters())).toList();
        var nics = new ArrayList<LanDiagnosis.Nic>();
        var nodes = new ArrayList<LanReport.Node>();
        var routers = new ArrayList<PowerDiagnosis.RouterReading>();
        var generators = new ArrayList<PowerDiagnosis.GeneratorReading>();
        int consumers = 0;
        var names = LanNames.table(network);
        // A battery cabled to this LAN on two faces is one battery: one row, counted once.
        var batteriesSeen = new java.util.HashSet<BatteryBlockEntity>();
        int batteries = 0;
        long batteryStored = 0, batteryCapacity = 0;
        for (var port : network.ports()) {
            var device = port.device();
            if (device instanceof BatteryBlockEntity battery && !batteriesSeen.add(battery)) continue;
            if (device instanceof BatteryBlockEntity battery) {
                batteries++;
                batteryStored += battery.core().stored();
                batteryCapacity += battery.core().capacity();
            }
            var address = network.addressOf(port);
            List<Optional<Service>> services = List.of();
            List<DhcpScope> scopes = List.of();
            if (device instanceof ServiceHost host) {
                services = IntStream.range(0, host.servicePorts()).mapToObj(host::service).toList();
                if (device instanceof DhcpHost dhcp) {
                    scopes = IntStream.range(0, host.servicePorts())
                            .filter(p -> host.service(p).orElse(null) == Service.DHCP).mapToObj(dhcp::dhcpScope).toList();
                }
            }
            if (device.powerUse() > 0) consumers++;
            if (device instanceof RouterBlockEntity router && !network.fiber()) {
                routers.add(new PowerDiagnosis.RouterReading(router.label(), router.running(), router.supply(),
                        router.totalUse(), router.battery().stored(), router.battery().capacity()));
            }
            if (device instanceof GeneratorBlockEntity generator) {
                var shared = generator.sharedSubnet().filter(subnet -> network.subnet().equals(Optional.of(subnet)));
                generators.add(new PowerDiagnosis.GeneratorReading(address.map(Ipv4Address::toString).orElseGet(() -> position(device.getBlockPos())),
                        generator.state() == GeneratorCore.State.NO_FUEL, shared.map(Object::toString)));
            }
            // A battery is no host: it has no address to check and does not make two routers a LAN with hosts.
            if (device.networkHost()) nics.add(new LanDiagnosis.Nic(device, device instanceof RouterBlockEntity, address, scopes,
                    device instanceof GeneratorBlockEntity));
            nodes.add(new LanReport.Node(device.getBlockState().getBlock().getDescriptionId(), device.getBlockPos(),
                    device.nicKey(port.face()), !device.singleAddress(), address, services, power(device),
                    names.problem() != null ? Optional.empty()
                            : address.flatMap(names.names()::label).map(label -> label + "." + HostName.LOCAL)));
        }
        nodes.sort(NODE_ORDER);
        // Power first: while a LAN has none, nothing else on it matters yet.
        var problems = new ArrayList<LanReport.Problem>();
        if (!network.fiber()) problems.addAll(PowerDiagnosis.problems(consumers, routers, generators));
        problems.addAll(LanDiagnosis.problems(nics,
                gateways.stream().map(gateway -> new LanDiagnosis.Router(gateway.subnet(), gateway.forwards())).toList(), network.fiber()));
        var kept = problems.size() > LanReport.MAX_PROBLEMS ? problems.subList(0, LanReport.MAX_PROBLEMS) : problems;
        var listed = listed(nodes, LanReport.MAX_NODES);
        // The batteries' charge over the whole LAN: the list it sends may stop before them.
        return new LanReport(network.cables(), gateways, listed, nodes.size() - listed.size(), kept, network.fiber(),
                batteries, PowerDiagnosis.chargePercent(batteryStored, batteryCapacity));
    }

    /**
     * The first {@code most} of {@code nodes} (sorted), but always with the routers: the LAN's power line on the
     * tester is its router's, and a router whose address sorts late must not fall off the list of a large LAN.
     */
    static List<LanReport.Node> listed(List<LanReport.Node> nodes, int most) {
        if (nodes.size() <= most) return nodes;
        var routers = nodes.stream().filter(node -> node.power().filter(LanReport.NodePower::router).isPresent()).limit(most).toList();
        var listed = new ArrayList<>(routers);
        for (var node : nodes) {
            if (listed.size() >= most) break;
            if (!routers.contains(node)) listed.add(node);
        }
        listed.sort(NODE_ORDER);
        return listed;
    }

    /** What the tester tells about a router's, generator's or battery's power; other devices have nothing of their own to tell. */
    public static Optional<LanReport.NodePower> power(NetworkDeviceEntity device) {
        if (device instanceof RouterBlockEntity router) {
            return Optional.of(new LanReport.NodePower(LanReport.NodePower.Source.ROUTER, router.running(), router.supply(), router.totalUse(),
                    router.battery().percent(), 0));
        }
        if (device instanceof GeneratorBlockEntity generator) {
            var core = generator.core();
            return Optional.of(new LanReport.NodePower(LanReport.NodePower.Source.GENERATOR, core.generating(), core.output(), 0,
                    (int)(core.buffer() * 100L / com.asagistudio.caac.power.PowerSettings.GENERATOR_BUFFER), generator.state().ordinal()));
        }
        if (device instanceof BatteryBlockEntity battery) {
            var core = battery.core();
            var state = core.state();
            return Optional.of(new LanReport.NodePower(LanReport.NodePower.Source.BATTERY,
                    state != com.asagistudio.caac.power.SimpleBatteryCore.State.EMPTY, core.inRate(), core.outRate(),
                    core.percent(), state.ordinal()));
        }
        return Optional.empty();
    }

    private static String position(BlockPos pos) { return pos.getX() + ", " + pos.getY() + ", " + pos.getZ(); }

    public static DeviceReport device(NetworkDeviceEntity device) {
        var faces = new ArrayList<DeviceReport.Face>();
        var lans = new ArrayList<LanReport>();
        // One row per NIC: a single-address device has one; a Basic Router one for LAN cable and one for fiber,
        // each named by its key face. A generator has a LAN per cabled face, its address on the one that takes it.
        if (device instanceof BatteryBlockEntity battery) {
            // A battery has no address: one row per cabled face, each its own LAN.
            for (Direction face : Direction.values()) {
                if (!battery.connected(face)) continue;
                lans.add(lan(CableNetwork.scan(battery, face)));
                faces.add(new DeviceReport.Face(face, Optional.empty(), lans.size() - 1));
            }
            if (faces.isEmpty()) faces.add(new DeviceReport.Face(Direction.NORTH, Optional.empty(), -1));
        } else if (device instanceof GeneratorBlockEntity generator) {
            var home = generator.home();
            for (Direction face : Direction.values()) {
                if (!generator.connected(face)) continue;
                var network = CableNetwork.scan(generator, face);
                lans.add(lan(network));
                faces.add(new DeviceReport.Face(face, home.filter(h -> h == face).flatMap(generator::address), lans.size() - 1));
            }
            if (faces.isEmpty()) faces.add(new DeviceReport.Face(Direction.NORTH, generator.address(Direction.NORTH), -1));
        } else if (device.singleAddress()) {
            addNic(device, device.nic(Direction.DOWN), device.nic(Direction.DOWN), faces, lans);
        } else {
            for (var kind : CableKind.values()) addNic(device, kind.key(), device.cabledFace(kind).orElse(null), faces, lans);
        }
        var routes = new ArrayList<DeviceReport.RouteCheck>();
        if (device instanceof RouterBlockEntity router) {
            for (var route : router.routes().routes()) {
                var next = Routing.nextHop(router, route.nextHop());
                routes.add(new DeviceReport.RouteCheck(route.destination().toString(), route.nextHop().toString(),
                        next.error() == null ? "" : next.error()));
            }
        }
        return new DeviceReport(device.getBlockState().getBlock().getDescriptionId(), device.getBlockPos(),
                !device.singleAddress(), faces, lans, routes, power(device));
    }
    /** Adds the NIC named {@code key}, scanning its network through {@code cabled} when that face has a cable. */
    private static void addNic(NetworkDeviceEntity device, Direction key, Direction cabled, List<DeviceReport.Face> faces,
                               List<LanReport> lans) {
        int lan = -1;
        if (cabled != null && device.connected(cabled)) {
            lans.add(lan(CableNetwork.scan(device, cabled)));
            lan = lans.size() - 1;
        }
        Optional<Ipv4Address> address = device instanceof RouterBlockEntity router
                ? Optional.ofNullable(router.interfaces().get(router.singleAddress() ? Direction.DOWN : key)).map(RouterInterface::address)
                : device.address(key);
        faces.add(new DeviceReport.Face(key, address, lan));
    }
}
