package com.asagistudio.caac.network.routing;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.diagnostics.Diagnostics;
import com.asagistudio.caac.network.diagnostics.Ping;
import com.asagistudio.caac.network.service.ServiceLocator;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * PC 192.168.1.10 - R1 - 10.0.0.0/30 - R2 - terminal 192.168.2.5, with Basic Routers R1 and R2.
 * Static routes are needed both ways, and broken routes report where they stop.
 */
public final class RoutingGameTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }
    private static List<String> strings(String... values) { return List.of(values); }

    public static void run(GameTestHelper test) {
        var pcPos = new BlockPos(0, 1, 1);
        var r1Pos = new BlockPos(2, 1, 1);
        var r2Pos = new BlockPos(3, 1, 3);
        var terminalPos = new BlockPos(1, 1, 3);
        test.setBlock(pcPos, ModBlocks.PC.get());
        test.setBlock(pcPos.east(), ModBlocks.CABLE.get());
        test.setBlock(r1Pos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(r1Pos.east(), ModBlocks.CABLE.get());
        test.setBlock(r1Pos.east().south(), ModBlocks.CABLE.get());
        test.setBlock(r2Pos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(r2Pos.west(), ModBlocks.CABLE.get());
        test.setBlock(terminalPos, ModBlocks.TERMINAL.get());
        var pc = test.getBlockEntity(pcPos, PcBlockEntity.class);
        var r1 = test.getBlockEntity(r1Pos, BasicRouterBlockEntity.class);
        var r2 = test.getBlockEntity(r2Pos, BasicRouterBlockEntity.class);
        var terminal = test.getBlockEntity(terminalPos, TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(test.absolutePos(new BlockPos(2, 1, 2)).getCenter());

        r1.configure(player, Direction.WEST, "192.168.1.1/24");
        r1.configure(player, Direction.EAST, "10.0.0.1/30");
        r2.configure(player, Direction.NORTH, "10.0.0.2/30");
        r2.configure(player, Direction.WEST, "192.168.2.1/24");
        test.assertTrue(r1.address(Direction.EAST).equals(Optional.of(ip("10.0.0.1")))
                && r2.address(Direction.NORTH).equals(Optional.of(ip("10.0.0.2"))), "Both routers share the /30 link");
        pc.assign(player, Direction.EAST, Optional.of(ip("192.168.1.10")));
        pc.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        terminal.assign(player, Direction.EAST, Optional.of(ip("192.168.2.5")));
        var storage = ip("192.168.1.10");

        var missing = ServiceLocator.locate(terminal, Direction.EAST, storage, 0);
        test.assertTrue("no_route".equals(missing.error()) && missing.details().equals(strings("192.168.2.1", "192.168.1.10")),
                "R2 has no route yet: " + missing);
        test.assertTrue(r2.addRoute(player, "192.168.1.0/24", "10.0.0.1"), "R2 learns the way out");
        var oneWay = ServiceLocator.locate(terminal, Direction.EAST, storage, 0);
        test.assertTrue("no_return_route".equals(oneWay.error())
                && oneWay.details().equals(strings("192.168.1.10", "192.168.2.5", "192.168.1.1")), "R1 has no way back: " + oneWay);
        test.assertTrue(r1.addRoute(player, "192.168.2.0/24", "10.0.0.2"), "R1 learns the way back");
        terminal.connect(player, Direction.EAST, storage, 0);
        test.assertTrue(player.containerMenu instanceof ChestMenu, "Storage opens across two routers");
        var opened = player.containerMenu;
        var reply = Ping.probe(terminal, Direction.EAST, storage);
        test.assertTrue(reply.host() == pc && reply.hops().equals(List.of(ip("192.168.2.1"), ip("10.0.0.1"))), "Ping lists both routers");
        test.assertTrue(Ping.probe(terminal, Direction.EAST, ip("10.0.0.1")).host() == r1, "The far end of the link answers");

        test.assertTrue(r1.removeRoute(player, "192.168.2.0/24") && !opened.stillValid(player), "Losing the way back closes storage");
        r1.addRoute(player, "192.168.2.0/24", "10.0.0.2");
        test.assertTrue(opened.stillValid(player), "The restored route reopens the path");

        test.assertFalse(r2.addRoute(player, "192.168.2.0/24", "10.0.0.1"), "No route to a connected subnet");
        test.assertFalse(r2.addRoute(player, "172.30.0.0/16", "172.30.0.1"), "The next hop must be on a connected subnet");
        r1.addRoute(player, "0.0.0.0/0", "10.0.0.2");
        r2.addRoute(player, "0.0.0.0/0", "10.0.0.1");
        test.assertTrue("routing_loop".equals(Ping.probe(terminal, Direction.EAST, ip("172.16.0.1")).error()), "Default routes loop");
        r2.addRoute(player, "172.20.0.0/16", "192.168.2.5");
        var notRouter = Ping.probe(terminal, Direction.EAST, ip("172.20.0.1"));
        test.assertTrue("next_hop_not_router".equals(notRouter.error())
                && notRouter.details().equals(strings("192.168.2.1", "192.168.2.5")), "A terminal is no next hop: " + notRouter.error());
        r2.addRoute(player, "172.21.0.0/16", "192.168.2.99");
        test.assertTrue("next_hop_missing".equals(Ping.probe(terminal, Direction.EAST, ip("172.21.0.1")).error()), "Nobody at the next hop");

        // Router-only link: Simple Routers and devices are refused.
        var linkCable = r1Pos.east();
        var intruderPos = linkCable.east();
        test.setBlock(intruderPos, ModBlocks.ROUTER.get());
        var simple = test.getBlockEntity(intruderPos, RouterBlockEntity.class);
        simple.configure(player, Direction.WEST, "10.0.0.0/30");
        test.assertTrue(simple.subnet(Direction.WEST).isEmpty(), "A Simple Router cannot join the link");
        test.setBlock(intruderPos, ModBlocks.PC.get());
        var host = test.getBlockEntity(intruderPos, PcBlockEntity.class);
        test.assertTrue("multiple_routers".equals(host.assign(player, Direction.WEST, Optional.of(ip("10.0.0.3"))).error()),
                "A device cannot join the link");
        test.setBlock(intruderPos, Blocks.AIR);
        var link = Diagnostics.lan(CableNetwork.scan(test.getLevel(), test.absolutePos(linkCable)));
        test.assertTrue(link.problems().isEmpty() && link.gateways().size() == 2
                && link.gateways().stream().allMatch(gateway -> gateway.forwards()), "The link diagnoses clean");
        var checks = Diagnostics.device(r2).routes();
        test.assertTrue(checks.stream().anyMatch(check -> check.destination().equals("192.168.1.0/24") && check.problem().isEmpty())
                && checks.stream().anyMatch(check -> check.problem().equals("next_hop_not_router"))
                && checks.stream().anyMatch(check -> check.problem().equals("next_hop_missing")), "Route checks in the device report");

        var registries = test.getLevel().registryAccess();
        var restored = (BasicRouterBlockEntity) BlockEntity.loadStatic(r2.getBlockPos(), r2.getBlockState(),
                r2.saveWithFullMetadata(registries), registries);
        test.assertTrue(restored != null && restored.routes().equals(r2.routes()) && restored.interfaces().equals(r2.interfaces()),
                "Interfaces and routes persist");
        test.succeed();
    }
}
