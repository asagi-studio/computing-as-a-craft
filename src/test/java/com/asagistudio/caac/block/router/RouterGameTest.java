package com.asagistudio.caac.block.router;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.cable.lan.LanCableBlock;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.address.*;
import com.asagistudio.caac.network.diagnostics.Diagnostics;
import com.asagistudio.caac.network.diagnostics.LanReport;
import com.asagistudio.caac.network.diagnostics.Ping;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.topology.LanSummary;
import java.util.Optional;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * A Simple Router is the gateway of one LAN: every cable on it joins that LAN, and it has one address whatever face
 * is asked. Hosts likewise have one address. The wiring wrench keeps two routers' LANs apart.
 */
public final class RouterGameTest {
    private static Ipv4Address ip(String value) { return Ipv4Address.parse(value).orElseThrow(); }

    public static void run(GameTestHelper test) {
        var origin = new BlockPos(2, 1, 2);
        test.setBlock(origin, ModBlocks.ROUTER.get());
        test.setBlock(origin.east(), ModBlocks.CABLE.get());
        test.setBlock(origin.west(), ModBlocks.CABLE.get());
        test.setBlock(origin.east(2), ModBlocks.PC.get());
        test.setBlock(origin.west(2), ModBlocks.TERMINAL.get());
        var router = test.getBlockEntity(origin, RouterBlockEntity.class);
        com.asagistudio.caac.TestPower.charge(router);
        var pc = test.getBlockEntity(origin.east(2), PcBlockEntity.class);
        var terminal = test.getBlockEntity(origin.west(2), TerminalBlockEntity.class);
        var player = com.asagistudio.caac.GameTestPlayers.player(test);
        player.setPos(terminal.getBlockPos().getCenter());
        var west = Direction.WEST;
        var east = Direction.EAST;
        var lan = Ipv4Subnet.parse("192.168.0.0/24");

        router.configure(player, west, "192.168.0.7/24");
        test.assertTrue(router.subnet(west).isEmpty(), "A Simple Router answers only on its gateway");
        router.configure(player, west, "192.168.0.1/24");
        test.assertTrue(router.subnet(west).equals(lan), "The gateway with its prefix");
        for (Direction face : Direction.values()) {
            test.assertTrue(router.address(face).equals(Ipv4Address.parse("192.168.0.1")), "One address on the " + face + " face");
        }
        router.configure(player, east, "192.168.0.0/24");
        test.assertTrue(router.subnet(west).equals(lan) && router.interfaces().size() == 1,
                "The network address, as older worlds typed it, sets the same single gateway");
        for (String reserved : new String[]{"192.168.0.0", "192.168.0.1", "192.168.0.255", "192.168.1.20"}) {
            terminal.assign(player, east, Ipv4Address.parse(reserved));
            test.assertTrue(terminal.address(east).isEmpty(), "Reject invalid host " + reserved);
        }
        terminal.assign(player, east, Ipv4Address.parse("192.168.0.2"));
        pc.assign(player, west, Ipv4Address.parse("192.168.0.10"));
        test.assertTrue(terminal.address(Direction.NORTH).equals(Ipv4Address.parse("192.168.0.2")),
                "A host has one address whatever face is asked");
        pc.assign(player, Direction.UP, Ipv4Address.parse("192.168.0.2"));
        test.assertTrue(pc.address(west).equals(Ipv4Address.parse("192.168.0.10")), "The other side of the router is the same LAN");

        var ping = Ping.probe(terminal, Direction.SOUTH, ip("192.168.0.10"));
        test.assertTrue(ping.error() == null && ping.host() == pc && ping.hops().isEmpty(),
                "Cables on both sides of a Simple Router are one LAN (got " + ping.error() + ")");
        var nodes = Diagnostics.lan(CableNetwork.scan(terminal, east)).nodes();
        test.assertTrue(nodes.size() == 3 && nodes.stream().noneMatch(LanReport.Node::perFace),
                "Router, PC and terminal are one node each, though the router has two cables");
        pc.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        terminal.connect(player, east, ip("192.168.0.10"), 0);
        test.assertTrue(player.containerMenu instanceof ChestMenu && player.containerMenu.stillValid(player), "Application access");

        var routerLan = LanSummary.of(router, Direction.UP);
        test.assertTrue(routerLan.cabled() && routerLan.subnet().equals(lan) && routerLan.devices() == 2,
                "The router's screen counts the PC and terminal on its LAN");
        test.assertTrue(LanSummary.of(terminal, Direction.NORTH).subnet().equals(lan), "A host names its router's subnet");
        var routerMenu = new DeviceMenu(1, player.getInventory(), router);
        test.assertTrue(routerMenu.slots.isEmpty() && routerMenu.lanDevices() == 2, "A Simple Router's screen has no inventory");
        var terminalMenu = new DeviceMenu(2, player.getInventory(), terminal);
        test.assertTrue(terminalMenu.lanSubnet().equals(lan) && terminalMenu.targetService().equals(Optional.of(Service.STORAGE)),
                "The terminal's screen shows the LAN and the application at its saved destination");

        router.configure(player, west, "192.168.0.0/31");
        test.assertTrue(router.subnet(west).equals(lan), "Invalid edits retain the previous subnet");
        var registries = test.getLevel().registryAccess();
        var restored = (RouterBlockEntity) BlockEntity.loadStatic(router.getBlockPos(), router.getBlockState(),
                router.saveWithFullMetadata(registries), registries);
        test.assertTrue(restored != null && restored.subnet(Direction.UP).equals(lan), "Router persistence");
        var legacyRouter = router.saveWithFullMetadata(registries);
        var subnets = new CompoundTag();
        subnets.putString("west", "192.168.5.0/24");
        subnets.putString("east", "192.168.6.252/30");
        legacyRouter.put("subnets", subnets);
        var migratedRouter = (RouterBlockEntity) BlockEntity.loadStatic(router.getBlockPos(), router.getBlockState(), legacyRouter, registries);
        test.assertTrue(migratedRouter != null && migratedRouter.subnet(east).equals(Ipv4Subnet.parse("192.168.5.0/24"))
                && migratedRouter.address(east).equals(Ipv4Address.parse("192.168.5.1")),
                "An older router keeps its first face's subnet, in face order");
        var legacyPc = pc.saveWithFullMetadata(registries);
        legacyPc.remove("ip");
        legacyPc.putString("south", "192.168.0.30");
        legacyPc.putString("east", "192.168.0.31");
        var migratedPc = (PcBlockEntity) BlockEntity.loadStatic(pc.getBlockPos(), pc.getBlockState(), legacyPc, registries);
        test.assertTrue(migratedPc != null && migratedPc.address(west).equals(Ipv4Address.parse("192.168.0.30")),
                "An older host keeps its first face's address, in face order");

        // A second router's LAN to the south-east. A bridge cable joins it to this LAN, and the wrench cuts it apart.
        var otherPos = origin.east(2).south(2);
        test.setBlock(otherPos, ModBlocks.ROUTER.get());
        test.setBlock(otherPos.west(), ModBlocks.CABLE.get());
        var other = test.getBlockEntity(otherPos, RouterBlockEntity.class);
        other.configure(player, west, "10.0.0.1/24");
        test.assertTrue(other.subnet(west).isPresent() && player.containerMenu.stillValid(player), "Two separate LANs");
        BlockPos north = origin.east();
        BlockPos bridge = north.south();
        BlockPos south = bridge.south();
        test.setBlock(bridge, ModBlocks.CABLE.get());
        test.assertFalse(player.containerMenu.stillValid(player), "A bridge puts two routers on one LAN");
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(ModItems.WRENCH.get()));
        var middle = test.absolutePos(bridge);
        var shape = test.getBlockState(bridge).getShape(test.getLevel(), middle, net.minecraft.world.phys.shapes.CollisionContext.of(player));
        test.assertTrue(shape == net.minecraft.world.phys.shapes.Shapes.block(), "Wrench targets the full cable block");
        java.util.function.DoubleConsumer click = z -> {
            var point = middle.getCenter().add(0, 0.5, z);
            var hit = new net.minecraft.world.phys.BlockHitResult(point, Direction.UP, middle, false);
            ModItems.WRENCH.get().useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
        };
        var n = Direction.NORTH;
        var s = Direction.SOUTH;
        click.accept(-0.4);
        test.assertTrue(player.containerMenu.stillValid(player), "Cutting the bridge separates the LANs");
        test.assertTrue(LanCableBlock.end(test.getBlockState(north), s) == LanCableBlock.End.CUT
                && LanCableBlock.end(test.getBlockState(bridge), n) == LanCableBlock.End.CUT, "Cut caps on both facing ends");
        test.assertTrue(LanCableBlock.end(test.getBlockState(bridge), s) != LanCableBlock.End.CUT, "Other branch untouched");
        click.accept(0.4);
        test.assertTrue(LanCableBlock.end(test.getBlockState(bridge), s) == LanCableBlock.End.CUT, "The other half cuts the other branch");
        click.accept(0.4);
        click.accept(-0.4);
        test.assertFalse(player.containerMenu.stillValid(player), "Clicking the same half again reconnects");
        test.assertTrue(LanCableBlock.end(test.getBlockState(north), s) == LanCableBlock.End.LINKED
                && LanCableBlock.end(test.getBlockState(bridge), n) == LanCableBlock.End.LINKED
                && LanCableBlock.end(test.getBlockState(south), n) == LanCableBlock.End.LINKED, "Both full arms restored");
        test.setBlock(bridge, Blocks.AIR);
        test.assertTrue(player.containerMenu.stillValid(player), "Removing the bridge restores the LAN");
        test.setBlock(origin.east(), Blocks.AIR);
        test.assertFalse(player.containerMenu.stillValid(player), "Removing the PC's cable closes the application");
        test.succeed();
    }
}
