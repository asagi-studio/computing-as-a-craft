package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.service.Service;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class DiagnosticsReportTest {
    private static Optional<Ipv4Address> ip(String value) { return Ipv4Address.parse(value); }

    @Test
    public void deviceReportSurvivesTheNetwork() {
        var lan = new LanReport(3,
                List.of(new LanReport.Gateway(new BlockPos(2, 64, -5), Direction.WEST, Ipv4Subnet.parse("192.168.0.0/24").orElseThrow(),
                        ip("192.168.0.254").orElseThrow(), true)),
                List.of(new LanReport.Node("block.caac.high_spec_pc", new BlockPos(4, 64, -5), Direction.WEST, false, ip("192.168.0.10"),
                                List.of(Optional.of(Service.STORAGE), Optional.empty(), Optional.of(Service.DHCP))),
                        new LanReport.Node("block.caac.basic_router", new BlockPos(2, 64, -5), Direction.UP, true, Optional.empty(), List.of())),
                7, List.of(new LanReport.Problem("conflict", List.of("192.168.0.2", "2")), new LanReport.Problem("dhcp_exhausted", List.of())), true);
        var report = new DeviceReport("block.caac.basic_router", new BlockPos(-1, 70, 3), true,
                List.of(new DeviceReport.Face(Direction.DOWN, ip("192.168.0.2"), 0), new DeviceReport.Face(Direction.UP, Optional.empty(), -1)),
                List.of(lan), List.of(new DeviceReport.RouteCheck("10.1.0.0/16", "192.168.0.2", ""),
                        new DeviceReport.RouteCheck("0.0.0.0/0", "192.168.0.3", "next_hop_missing")));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        DeviceReport.write(buf, report);
        assertEquals(report, DeviceReport.read(buf));
        assertEquals("nothing left over", 0, buf.readableBytes());
    }

    @Test
    public void theBatteriesChargeTravelsWithTheLan() {
        // 1,024 listed nodes may leave the batteries out; their count and charge come apart from the list.
        var lan = new LanReport(1, List.of(), List.of(), 1_030, List.of(), false, 3, 78);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        LanReport.write(buf, lan);
        var read = LanReport.read(buf);
        assertEquals(lan, read);
        assertEquals(3, read.batteries());
        assertEquals(78, read.batteryPercent());
        assertEquals("none by default", 0, new LanReport(1, List.of(), List.of(), 0, List.of(), false).batteries());
        assertEquals(50, com.asagistudio.caac.power.PowerDiagnosis.averagePercent(new int[]{100, 0, 51}));
        assertEquals("from the energy, not the rounded percents", 10,
                com.asagistudio.caac.power.PowerDiagnosis.chargePercent(39_600 + 43_600, 800_000));
        assertEquals(0, com.asagistudio.caac.power.PowerDiagnosis.chargePercent(0, 0));
    }

    @Test
    public void aLargeLanKeepsItsRouterInTheList() {
        var nodes = new java.util.ArrayList<LanReport.Node>();
        for (int i = 0; i < 5; i++) {
            nodes.add(new LanReport.Node("block.caac.pc", new BlockPos(i, 0, 0), Direction.DOWN, false, ip("192.168.0." + (10 + i)), List.of()));
        }
        // The router's address sorts last.
        var router = new LanReport.Node("block.caac.basic_router", new BlockPos(9, 0, 0), Direction.DOWN, true, ip("192.168.0.254"), List.of(),
                Optional.of(new LanReport.NodePower(LanReport.NodePower.Source.ROUTER, true, 4, 4, 100, 0)), Optional.empty());
        nodes.add(router);
        var listed = Diagnostics.listed(nodes, 3);
        assertEquals(3, listed.size());
        assertEquals("the router stays, after the first addresses", List.of(nodes.get(0), nodes.get(1), router), listed);
        assertEquals("a list that fits is kept whole", nodes, Diagnostics.listed(nodes, 6));
    }
}
