package com.asagistudio.caac.block.terminal;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.payload.DhcpScopeEdit;
import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.client.screen.RouterSubnetFields;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import com.asagistudio.caac.menu.StorageMenu;
import net.minecraft.world.item.*;

/**
 * A player gives a Simple Router its gateway, cables devices to it on two sides (one LAN, since the router has one
 * address), runs a DHCP server, narrows what it leases from a terminal, and stores items across the router.
 */
public final class RoutedStorageAcceptance {
    private static void act(ServerPlayer player, Direction face, String action, String ip, int port) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, port).apply(player);
    }
    /** Shift-clicks a card from the player's inventory into the open device's first free card slot. */
    private static void install(ServerPlayer player, Item card) {
        DeviceMenu config = (DeviceMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(card));
        config.quickMoveStack(player, config.cardSlots);
    }
    private static void edit(ServerPlayer player, DhcpMenu.Edit edit, String address) {
        var bits = Ipv4Address.parse(address).orElseThrow().bits();
        new DhcpScopeEdit(player.containerMenu.containerId, edit, bits).apply(player);
    }
    public static void run(GameTestHelper test) {
        var pos = new BlockPos(2, 1, 2);
        test.setBlock(pos, ModBlocks.ROUTER.get());
        test.setBlock(pos.east(), ModBlocks.CABLE.get());
        test.setBlock(pos.west(), ModBlocks.CABLE.get());
        test.setBlock(pos.east(2), ModBlocks.HIGH_SPEC_PC.get());
        test.setBlock(pos.west(2), ModBlocks.TERMINAL.get());
        test.setBlock(pos.west().north(), ModBlocks.PC.get());
        test.setBlock(pos.west().south(), ModBlocks.TERMINAL.get());
        var router = test.getBlockEntity(pos, RouterBlockEntity.class);
        com.asagistudio.caac.TestPower.charge(router);
        var pc = test.getBlockEntity(pos.east(2), PcBlockEntity.class);
        var terminal = test.getBlockEntity(pos.west(2), TerminalBlockEntity.class);
        var dhcp = test.getBlockEntity(pos.west().north(), PcBlockEntity.class);
        var second = test.getBlockEntity(pos.west().south(), TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(router.getBlockPos().getCenter());
        router.open(player, Direction.EAST);
        act(player, Direction.EAST, "set", new RouterSubnetFields("192.168.1.1", "24").cidr(), 0);
        test.assertTrue(router.address(Direction.WEST).equals(Ipv4Address.parse("192.168.1.1")),
                "The router's one gateway serves the cables on both sides");
        test.assertTrue(((DeviceMenu) player.containerMenu).configuration(Direction.NORTH).equals("192.168.1.1/24"),
                "The settings screen shows the gateway as typed, whatever face it was opened from");
        pc.open(player, Direction.WEST);
        act(player, Direction.WEST, "set", "192.168.1.10", 0);
        install(player, ModItems.CARD.get());

        terminal.open(player, Direction.EAST);
        act(player, Direction.EAST, "auto", "", 0);
        test.assertTrue(terminal.address(Direction.EAST).isEmpty(), "Auto IP needs a DHCP server on the terminal LAN");
        dhcp.open(player, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.20", 0);
        install(player, ModItems.DHCP_CARD.get());
        terminal.open(player, Direction.EAST);
        act(player, Direction.EAST, "auto", "", 0);
        test.assertTrue(terminal.address(Direction.EAST).equals(Ipv4Address.parse("192.168.1.2")),
                "The DHCP server leases the first free host");
        act(player, Direction.EAST, "connect", "192.168.1.20", 0);
        test.assertTrue(player.containerMenu instanceof DhcpMenu, "Connecting to the DHCP port opens its admin screen");
        edit(player, DhcpMenu.Edit.OFFER_NONE, "0.0.0.0");
        edit(player, DhcpMenu.Edit.TOGGLE, "192.168.1.5");
        test.assertTrue(player.containerMenu.clickMenuButton(player, 0) && player.containerMenu instanceof DeviceMenu,
                "Back leaves the admin screen");
        second.open(player, Direction.NORTH);
        act(player, Direction.NORTH, "auto", "", 0);
        test.assertTrue(second.address(Direction.NORTH).equals(Ipv4Address.parse("192.168.1.5")),
                "Another terminal receives the only address left checked");

        terminal.open(player, Direction.EAST);
        test.assertTrue(player.containerMenu instanceof DhcpMenu, "The terminal remembers the DHCP admin screen");
        player.containerMenu.clickMenuButton(player, 0);
        act(player, Direction.EAST, "connect", "192.168.1.10", 0);
        StorageMenu storage = (StorageMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 3));
        storage.quickMoveStack(player, 0);
        player.closeContainer();
        terminal.open(player, Direction.NORTH);
        storage = (StorageMenu) player.containerMenu;
        storage.broadcastChanges();
        test.assertTrue(storage.shown().size() == 1 && storage.shown().get(0).kind().is(Items.DIAMOND) && storage.shown().get(0).count() == 3,
                "Reopening the terminal returns to the same routed storage");
        test.assertTrue(storage.clickMenuButton(player, 0) && player.containerMenu instanceof DeviceMenu,
                "Back returns to terminal settings");
        test.succeed();
    }
}
