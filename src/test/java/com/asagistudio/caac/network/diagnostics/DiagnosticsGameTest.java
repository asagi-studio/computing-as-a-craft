package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DiagnosticsMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.service.Service;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/** The network tester's LAN and device reports, refreshing them, and ping from a terminal. */
public final class DiagnosticsGameTest {
    private static Optional<Ipv4Address> ip(String value) { return Ipv4Address.parse(value); }
    private static Ipv4Address address(String value) { return ip(value).orElseThrow(); }
    private static BlockHitResult hit(GameTestHelper test, BlockPos pos) {
        var absolute = test.absolutePos(pos);
        return new BlockHitResult(absolute.getCenter(), Direction.UP, absolute, false);
    }
    private static DiagnosticsMenu inspect(GameTestHelper test, ServerPlayer player, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TESTER.get()));
        ModItems.TESTER.get().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(test, pos)));
        test.assertTrue(player.containerMenu instanceof DiagnosticsMenu, "Tester opens a report at " + pos);
        return (DiagnosticsMenu) player.containerMenu;
    }
    private static List<String> codes(LanReport lan) { return lan.problems().stream().map(LanReport.Problem::code).toList(); }

    public static void run(GameTestHelper test) {
        // Two Basic Routers joined by fiber. West LAN, behind the first: terminal, DHCP PC, and a PC on a separate
        // cable that is joined later. East LAN, behind the second: a High-Spec PC.
        var routerPos = new BlockPos(2, 1, 2);
        test.setBlock(routerPos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(routerPos.west(), ModBlocks.CABLE.get());
        test.setBlock(routerPos.east(), ModBlocks.FIBER_CABLE.get());
        var farPos = routerPos.east(2);
        test.setBlock(farPos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(farPos.south(), ModBlocks.CABLE.get());
        var highPos = farPos.south(2);
        test.setBlock(routerPos.west(2), ModBlocks.TERMINAL.get());
        test.setBlock(routerPos.west().north(), ModBlocks.PC.get());
        test.setBlock(highPos, ModBlocks.HIGH_SPEC_PC.get());
        var latePos = new BlockPos(0, 1, 4);
        test.setBlock(latePos, ModBlocks.PC.get());
        test.setBlock(latePos.east(), ModBlocks.CABLE.get());
        var router = test.getBlockEntity(routerPos, BasicRouterBlockEntity.class);
        var terminal = test.getBlockEntity(routerPos.west(2), TerminalBlockEntity.class);
        var dhcp = test.getBlockEntity(routerPos.west().north(), PcBlockEntity.class);
        var high = test.getBlockEntity(highPos, PcBlockEntity.class);
        var far = test.getBlockEntity(farPos, BasicRouterBlockEntity.class);
        com.asagistudio.caac.TestPower.charge(router, far);
        var late = test.getBlockEntity(latePos, PcBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(router.getBlockPos().getCenter());

        router.configure(player, Direction.WEST, "192.168.0.1/24");
        router.configure(player, Direction.EAST, "10.0.0.1/30");
        far.configure(player, Direction.WEST, "10.0.0.2/30");
        far.configure(player, Direction.SOUTH, "192.168.1.1/24");
        router.addRoute(player, "192.168.1.0/24", "10.0.0.2");
        far.addRoute(player, "192.168.0.0/24", "10.0.0.1");
        dhcp.card().setItem(0, new ItemStack(ModItems.DHCP_CARD.get()));
        dhcp.assign(player, Direction.SOUTH, ip("192.168.0.10"));
        terminal.assign(player, Direction.EAST, Optional.empty());
        high.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        late.assign(player, Direction.EAST, ip("192.168.0.2"));
        test.setBlock(routerPos.west().south(), ModBlocks.CABLE.get());

        // The cable report finds the duplicate that the late PC brought in.
        var report = inspect(test, player, routerPos.west());
        test.assertTrue(report.device().isEmpty() && report.lan().isPresent(), "A cable shows one LAN");
        var lan = report.lan().get();
        test.assertTrue(lan.cables() == 3 && lan.gateways().size() == 1
                && lan.gateways().getFirst().subnet().equals(Ipv4Subnet.parse("192.168.0.0/24").orElseThrow()), "Cables and router subnet");
        test.assertTrue(lan.nodes().size() == 4 && lan.nodes().getFirst().address().equals(ip("192.168.0.1")),
                "Router, terminal, DHCP PC and the late PC, in address order");
        test.assertTrue(codes(lan).equals(List.of("conflict")) && lan.problems().getFirst().args().equals(List.of("192.168.0.2", "2")),
                "The duplicate is the only problem");
        var dhcpNode = lan.nodes().stream().filter(node -> node.address().equals(ip("192.168.0.10"))).findFirst().orElseThrow();
        test.assertTrue(dhcpNode.ports().equals(List.of(Optional.of(Service.DHCP))) && dhcpNode.block().equals("block.caac.pc"),
                "Each node lists what its ports run");
        test.assertTrue("conflict".equals(Ping.probe(terminal, Direction.EAST, address("192.168.0.10")).error()),
                "Ping fails while the terminal's own address is duplicated");

        late.assign(player, Direction.EAST, ip("192.168.0.20"));
        test.assertTrue(report.clickMenuButton(player, 0) && player.containerMenu instanceof DiagnosticsMenu, "Refresh reopens the report");
        var refreshed = (DiagnosticsMenu) player.containerMenu;
        test.assertTrue(refreshed != report && refreshed.lan().orElseThrow().problems().isEmpty(), "Fixed LAN has no problems");

        // A PC's device report lists its one NIC, which still lacks an address; a Basic Router lists its two NICs.
        test.assertTrue(test.getBlockState(highPos).useItemOn(new ItemStack(ModItems.TESTER.get()), test.getLevel(), player,
                InteractionHand.MAIN_HAND, hit(test, highPos)) == InteractionResult.PASS, "The tester does not open the device");
        test.assertTrue(test.getBlockState(highPos).useItemOn(new ItemStack(Items.DIAMOND), test.getLevel(), player,
                InteractionHand.MAIN_HAND, hit(test, highPos)) != InteractionResult.PASS, "Other items still open the device");
        var device = inspect(test, player, highPos).device().orElseThrow();
        test.assertTrue(device.block().equals("block.caac.high_spec_pc") && !device.perFace() && device.faces().size() == 1,
                "A PC has one NIC");
        var west = device.faces().getFirst();
        test.assertTrue(west.address().isEmpty() && west.lan() >= 0 && device.lans().size() == 1, "Its NIC is cabled");
        var routerReport = inspect(test, player, routerPos).device().orElseThrow();
        test.assertTrue(routerReport.perFace() && routerReport.faces().size() == 2
                && routerReport.faces().stream().filter(face -> face.lan() >= 0).count() == 2
                && routerReport.faces().get(1).address().equals(ip("10.0.0.1")), "A Basic Router lists its LAN and fiber NICs");
        var link = routerReport.lans().get(routerReport.faces().get(1).lan());
        test.assertTrue(link.fiber() && link.problems().isEmpty() && link.gateways().size() == 2, "The fiber NIC shows a healthy link");
        inspect(test, player, highPos);
        var eastLan = device.lans().get(west.lan());
        test.assertTrue(codes(eastLan).equals(List.of("unaddressed")) && eastLan.gateways().getFirst().subnet()
                .equals(Ipv4Subnet.parse("192.168.1.0/24").orElseThrow()), "The face's LAN reports the missing address");
        high.assign(player, Direction.WEST, ip("192.168.1.10"));
        player.containerMenu.clickMenuButton(player, 0);
        var fixed = ((DiagnosticsMenu) player.containerMenu).device().orElseThrow();
        test.assertTrue(fixed.lans().getFirst().problems().isEmpty()
                && fixed.faces().stream().anyMatch(face -> face.address().equals(ip("192.168.1.10"))), "Refreshed device report");

        // Ping reports the host, and the router interface it left through.
        var local = Ping.probe(terminal, Direction.EAST, address("192.168.0.10"));
        test.assertTrue(local.error() == null && local.host() == dhcp && local.hops().isEmpty(), "Same-LAN reply");
        var routed = terminal.ping(player, Direction.EAST, address("192.168.1.10"));
        test.assertTrue(routed.error() == null && routed.host() == high
                && routed.hops().equals(List.of(address("192.168.0.1"), address("10.0.0.2"))), "Routed reply names the gateway and next hop");
        test.assertTrue(Ping.probe(terminal, Direction.EAST, address("192.168.1.1")).host() == far, "A router interface answers");
        test.assertTrue("unreachable".equals(Ping.probe(terminal, Direction.EAST, address("192.168.0.99")).error()), "Nobody at .99");
        terminal.open(player, Direction.EAST);
        new ConfigAction(player.containerMenu.containerId, Direction.EAST, "ping", "192.168.1.10", 0).apply(player);
        test.assertTrue(player.containerMenu instanceof DeviceMenu, "Ping from the settings screen keeps the screen open");

        var cableReport = inspect(test, player, routerPos.west());
        test.setBlock(routerPos.west(), Blocks.AIR);
        test.assertFalse(cableReport.stillValid(player), "Breaking the inspected cable closes its report");
        test.succeed();
    }
}
