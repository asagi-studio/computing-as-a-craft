package com.asagistudio.caac.block.router;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DiagnosticsMenu;
import com.asagistudio.caac.menu.RoutesMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.payload.RouteEdit;
import com.asagistudio.caac.network.topology.CableKind;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import com.asagistudio.caac.menu.StorageMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A player links two Basic Routers with fiber, gives each LAN and the link its addresses, and adds static routes from the route table
 * screens until a terminal behind one router opens storage behind the other.
 */
public final class BasicRoutingAcceptance {
    private static void act(ServerPlayer player, Direction face, String action, String ip) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, 0).apply(player);
    }
    private static void route(ServerPlayer player, boolean add, String destination, String nextHop) {
        new RouteEdit(player.containerMenu.containerId, add, destination, nextHop).apply(player);
    }
    private static RoutesMenu routes(ServerPlayer player) { return (RoutesMenu) player.containerMenu; }

    public static void run(GameTestHelper test) {
        var pcPos = new BlockPos(0, 1, 1);
        var r1Pos = new BlockPos(2, 1, 1);
        var r2Pos = new BlockPos(3, 1, 3);
        var terminalPos = new BlockPos(1, 1, 3);
        test.setBlock(pcPos, ModBlocks.PC.get());
        test.setBlock(pcPos.east(), ModBlocks.CABLE.get());
        test.setBlock(r1Pos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(r1Pos.east(), ModBlocks.FIBER_CABLE.get());
        test.setBlock(r1Pos.east().south(), ModBlocks.FIBER_CABLE.get());
        test.setBlock(r2Pos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(r2Pos.west(), ModBlocks.CABLE.get());
        test.setBlock(terminalPos, ModBlocks.TERMINAL.get());
        var pc = test.getBlockEntity(pcPos, PcBlockEntity.class);
        var r1 = test.getBlockEntity(r1Pos, BasicRouterBlockEntity.class);
        var r2 = test.getBlockEntity(r2Pos, BasicRouterBlockEntity.class);
        com.asagistudio.caac.TestPower.charge(r1, r2);
        var terminal = test.getBlockEntity(terminalPos, TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(test.absolutePos(new BlockPos(2, 1, 2)).getCenter());

        r1.open(player, Direction.WEST);
        test.assertTrue(((DeviceMenu) player.containerMenu).basicRouter, "The Basic Router settings screen opens");
        // The screen names each NIC by its cable kind, whatever faces the cables touch.
        act(player, CableKind.LAN.key(), "set", "192.168.1.1/24");
        act(player, CableKind.FIBER.key(), "set", "10.0.0.1/30");
        test.assertTrue(r1.address(Direction.WEST).equals(Ipv4Address.parse("192.168.1.1"))
                && r1.address(Direction.EAST).equals(Ipv4Address.parse("10.0.0.1")), "The LAN and fiber NICs take their addresses");
        r2.open(player, Direction.NORTH);
        act(player, CableKind.FIBER.key(), "set", "10.0.0.2/30");
        act(player, CableKind.LAN.key(), "set", "192.168.2.1/24");
        pc.open(player, Direction.EAST);
        act(player, Direction.EAST, "set", "192.168.1.10");
        DeviceMenu config = (DeviceMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(ModItems.CARD.get()));
        config.quickMoveStack(player, config.cardSlots);
        terminal.open(player, Direction.EAST);
        act(player, Direction.EAST, "set", "192.168.2.5");
        act(player, Direction.EAST, "connect", "192.168.1.10");
        test.assertTrue(player.containerMenu instanceof DeviceMenu, "Without routes the terminal stays in its settings");

        r2.open(player, Direction.WEST);
        act(player, Direction.WEST, "routes", "");
        test.assertTrue(player.containerMenu instanceof RoutesMenu, "Routes opens the route table");
        test.assertTrue(routes(player).view().connected().size() == 2 && routes(player).view().routes().isEmpty(),
                "The table lists both connected subnets and no routes");
        var before = player.containerMenu.containerId;
        route(player, true, "192.168.1.0/24", "172.16.0.1");
        test.assertTrue(player.containerMenu.containerId == before && routes(player).view().routes().isEmpty(),
                "An unreachable next hop is refused and nothing changes");
        route(player, true, "192.168.1.0/24", "10.0.0.1");
        test.assertTrue(routes(player).view().routes().size() == 1 && routes(player).view().routes().getFirst().problem().isEmpty(),
                "The new route shows a reachable next hop");
        var destination = Ipv4Address.parse("192.168.1.10").orElseThrow();
        test.assertTrue("no_return_route".equals(terminal.ping(player, Direction.EAST, destination).error()),
                "Ping explains that the reply has no way back");

        test.assertTrue(player.containerMenu.clickMenuButton(player, 0) && player.containerMenu instanceof DeviceMenu,
                "Back returns to the router settings");
        r1.open(player, Direction.EAST);
        act(player, Direction.EAST, "routes", "");
        route(player, true, "192.168.2.0/24", "10.0.0.2");
        test.assertTrue(routes(player).view().routes().size() == 1, "R1 now routes back");
        var reply = terminal.ping(player, Direction.EAST, destination);
        test.assertTrue(reply.error() == null && reply.hops().size() == 2, "Ping crosses both routers");
        terminal.open(player, Direction.EAST);
        act(player, Direction.EAST, "connect", "192.168.1.10");
        test.assertTrue(player.containerMenu instanceof StorageMenu, "The terminal opens storage behind the other router");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TESTER.get()));
        var link = test.absolutePos(r1Pos.east());
        ModItems.TESTER.get().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(link.getCenter(), Direction.UP, link, false)));
        var report = ((DiagnosticsMenu) player.containerMenu).lan().orElseThrow();
        test.assertTrue(report.problems().isEmpty() && report.gateways().size() == 2, "The tester shows a healthy router link");
        test.assertTrue(report.fiber() && report.nodes().stream().map(node -> node.address().orElseThrow().toString()).toList()
                .equals(List.of("10.0.0.1", "10.0.0.2")), "Both routers' fiber NICs are listed");
        test.succeed();
    }
}
