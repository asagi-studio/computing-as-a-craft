package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.routing.RouterInterface;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.topology.CableKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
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
        for (var port : network.ports()) {
            var device = port.device();
            var address = device.address(port.face());
            List<Optional<Service>> services = List.of();
            List<DhcpScope> scopes = List.of();
            if (device instanceof ServiceHost host) {
                services = IntStream.range(0, host.servicePorts()).mapToObj(host::service).toList();
                if (device instanceof DhcpHost dhcp) {
                    scopes = IntStream.range(0, host.servicePorts())
                            .filter(p -> host.service(p).orElse(null) == Service.DHCP).mapToObj(dhcp::dhcpScope).toList();
                }
            }
            nics.add(new LanDiagnosis.Nic(device, device instanceof RouterBlockEntity, address, scopes));
            nodes.add(new LanReport.Node(device.getBlockState().getBlock().getDescriptionId(), device.getBlockPos(),
                    device.nicKey(port.face()), !device.singleAddress(), address, services));
        }
        nodes.sort(NODE_ORDER);
        var problems = LanDiagnosis.problems(nics,
                gateways.stream().map(gateway -> new LanDiagnosis.Router(gateway.subnet(), gateway.forwards())).toList(), network.fiber());
        int shown = Math.min(nodes.size(), LanReport.MAX_NODES);
        return new LanReport(network.cables(), gateways, nodes.subList(0, shown), nodes.size() - shown, problems, network.fiber());
    }

    public static DeviceReport device(NetworkDeviceEntity device) {
        var faces = new ArrayList<DeviceReport.Face>();
        var lans = new ArrayList<LanReport>();
        // One row per NIC: a single-address device has one; a Basic Router one for LAN cable and one for fiber,
        // each named by its key face.
        if (device.singleAddress()) {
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
                !device.singleAddress(), faces, lans, routes);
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
