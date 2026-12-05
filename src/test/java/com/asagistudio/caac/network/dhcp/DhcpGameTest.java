package com.asagistudio.caac.network.dhcp;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.nic.AddressAssignment;
import com.asagistudio.caac.network.payload.DhcpScopeEdit;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceLocator;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** DHCP leases on routed LANs, the scope a terminal edits, and the cases where a NIC must be addressed by hand. */
public final class DhcpGameTest {
    private static final Optional<Ipv4Address> AUTO = Optional.empty();
    private static Optional<Ipv4Address> ip(String value) { return Ipv4Address.parse(value); }
    private static ItemStack dhcpCard() { return new ItemStack(ModItems.DHCP_CARD.get()); }
    private static Ipv4Address address(String value) { return ip(value).orElseThrow(); }
    private static void edit(ServerPlayer player, DhcpMenu.Edit edit, String address) {
        new DhcpScopeEdit(player.containerMenu.containerId, edit, address(address).bits()).apply(player);
    }
    private static void refused(GameTestHelper test, AddressAssignment.Result result, String error, String message) {
        test.assertTrue(error.equals(result.error()), message + " (got " + result.error() + ")");
    }
    private static void leased(GameTestHelper test, AddressAssignment.Result result, String address, String message) {
        test.assertTrue(result.error() == null && result.address().equals(ip(address).orElseThrow()), message + " (got " + result + ")");
    }

    public static void run(GameTestHelper test) {
        // Routed LAN A: a router, terminal, DHCP server, client and a second server candidate on one cable.
        // Routed LAN B: another router on a /30. LAN C: a cable with no router.
        var routerPos = new BlockPos(2, 1, 2);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(routerPos.west(), ModBlocks.CABLE.get());
        test.setBlock(routerPos.west(2), ModBlocks.TERMINAL.get());
        test.setBlock(routerPos.west().south(), ModBlocks.PC.get());
        test.setBlock(routerPos.west().north(), ModBlocks.PC.get());
        test.setBlock(routerPos.west().above(), ModBlocks.PC.get());
        var smallPos = new BlockPos(2, 4, 2);
        test.setBlock(smallPos, ModBlocks.ROUTER.get());
        test.setBlock(smallPos.east(), ModBlocks.CABLE.get());
        test.setBlock(smallPos.east(2), ModBlocks.PC.get());
        test.setBlock(smallPos.east().south(), ModBlocks.PC.get());
        var lonePos = new BlockPos(0, 1, 5);
        test.setBlock(lonePos, ModBlocks.PC.get());
        test.setBlock(lonePos.east(), ModBlocks.CABLE.get());
        test.setBlock(lonePos.east(2), ModBlocks.CABLE.get());
        test.setBlock(lonePos.east(3), ModBlocks.PC.get());

        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        var terminal = test.getBlockEntity(routerPos.west(2), TerminalBlockEntity.class);
        var server = test.getBlockEntity(routerPos.west().south(), PcBlockEntity.class);
        var client = test.getBlockEntity(routerPos.west().north(), PcBlockEntity.class);
        var rogue = test.getBlockEntity(routerPos.west().above(), PcBlockEntity.class);
        var small = test.getBlockEntity(smallPos, RouterBlockEntity.class);
        com.asagistudio.caac.TestPower.charge(router, small);
        var edge = test.getBlockEntity(smallPos.east(2), PcBlockEntity.class);
        var late = test.getBlockEntity(smallPos.east().south(), PcBlockEntity.class);
        var loneServer = test.getBlockEntity(lonePos, PcBlockEntity.class);
        var loneClient = test.getBlockEntity(lonePos.east(3), PcBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(router.getBlockPos().getCenter());

        loneServer.card().setItem(0, dhcpCard());
        loneServer.assign(player, Direction.EAST, ip("10.0.0.5"));
        refused(test, loneClient.assign(player, Direction.WEST, AUTO), "dhcp_no_router", "DHCP needs a router subnet");
        test.assertTrue(loneClient.address(Direction.WEST).isEmpty(), "Refused lease leaves the NIC unaddressed");
        leased(test, loneClient.assign(player, Direction.WEST, ip("10.0.0.6")), "10.0.0.6", "Manual address without a router");

        router.configure(player, Direction.WEST, "192.168.0.1/24");
        refused(test, terminal.assign(player, Direction.EAST, AUTO), "no_dhcp", "A router alone does not lease");
        server.card().setItem(0, dhcpCard());
        refused(test, terminal.assign(player, Direction.EAST, AUTO), "dhcp_no_ip", "DHCP server needs its own address");
        leased(test, server.assign(player, Direction.NORTH, ip("192.168.0.10")), "192.168.0.10", "Server address by hand");
        var first = terminal.assign(player, Direction.EAST, AUTO);
        leased(test, first, "192.168.0.2", "First lease follows the gateway");
        test.assertTrue(first.dhcpServer().equals(ip("192.168.0.10").orElseThrow())
                && terminal.address(Direction.EAST).equals(ip("192.168.0.2")), "Lease names its server and is stored");
        leased(test, client.assign(player, Direction.SOUTH, AUTO), "192.168.0.3", "Next free host");
        leased(test, terminal.assign(player, Direction.EAST, AUTO), "192.168.0.2", "Renewal keeps the address");
        refused(test, client.assign(player, Direction.SOUTH, ip("192.168.0.2")), "conflict", "Manual entry cannot take a lease");
        leased(test, client.assign(player, Direction.SOUTH, ip("192.168.0.100")), "192.168.0.100", "Manual entry on a DHCP LAN");

        rogue.card().setItem(0, dhcpCard());
        rogue.assign(player, Direction.DOWN, ip("192.168.0.20"));
        refused(test, client.assign(player, Direction.SOUTH, AUTO), "multiple_dhcp", "Two DHCP servers on one LAN");
        test.assertTrue(client.address(Direction.SOUTH).equals(ip("192.168.0.100")), "Refused request keeps the address");
        rogue.card().removeItem(0, 1);
        leased(test, client.assign(player, Direction.SOUTH, AUTO), "192.168.0.100", "One server again; valid address renews");

        router.configure(player, Direction.WEST, "192.168.7.0/24");
        refused(test, client.assign(player, Direction.SOUTH, AUTO), "dhcp_outside", "Server outside the new subnet");
        router.configure(player, Direction.WEST, "192.168.0.0/24");
        server.card().removeItem(0, 1);
        refused(test, client.assign(player, Direction.SOUTH, AUTO), "no_dhcp", "Removing the card stops DHCP");
        server.card().setItem(0, dhcpCard());

        small.configure(player, Direction.EAST, "192.168.1.253/30");
        edge.card().setItem(0, dhcpCard());
        leased(test, edge.assign(player, Direction.WEST, ip("192.168.1.254")), "192.168.1.254", "Server takes the only /30 host");
        refused(test, late.assign(player, Direction.NORTH, AUTO), "exhausted", "Nothing left to lease on /30");

        // The terminal opens the DHCP application on the server's port and narrows what it leases.
        var serverIp = ip("192.168.0.10").orElseThrow();
        var subnet = Ipv4Subnet.parse("192.168.0.0/24").orElseThrow();
        var located = ServiceLocator.locate(terminal, Direction.EAST, serverIp, 0);
        test.assertTrue(located.service() == Service.DHCP && located.host() == server, "Terminal reaches the DHCP port");
        terminal.connect(player, Direction.EAST, serverIp, 0);
        test.assertTrue(player.containerMenu instanceof DhcpMenu, "A DHCP port opens its admin menu");
        var admin = (DhcpMenu) player.containerMenu;
        var view = admin.view();
        test.assertTrue(view.server().equals(serverIp) && view.subnet().equals(Optional.of(subnet))
                && view.inUse().containsAll(Set.of(serverIp, address("192.168.0.2"), address("192.168.0.20"), address("192.168.0.100")))
                && !view.inUse().contains(address("192.168.0.1")) && admin.scope().offersAll(subnet), "Admin view of a fresh scope");
        edit(player, DhcpMenu.Edit.TOGGLE, "192.168.0.2");
        edit(player, DhcpMenu.Edit.TOGGLE, "192.168.0.3");
        edit(player, DhcpMenu.Edit.TOGGLE, "10.0.0.9");
        var saved = server.dhcpScope(0);
        test.assertTrue(!saved.offers(address("192.168.0.2")) && !saved.offers(address("192.168.0.3"))
                && saved.offers(address("10.0.0.9")) && admin.scope().equals(saved), "Row edits are saved on the PC; other subnets are ignored");
        test.assertTrue(terminal.address(Direction.EAST).equals(ip("192.168.0.2")) && admin.stillValid(player),
                "Unchecking a leased address keeps it in use");
        leased(test, terminal.assign(player, Direction.EAST, AUTO), "192.168.0.4", "Renewal moves off unchecked addresses");

        edit(player, DhcpMenu.Edit.OFFER_NONE, "0.0.0.0");
        edit(player, DhcpMenu.Edit.TOGGLE, "192.168.0.50");
        test.assertTrue(admin.scope().offeredHosts(subnet) == 1 && server.dhcpScope(0).offeredHosts(subnet) == 1,
                "Select All off, then one host");
        leased(test, client.assign(player, Direction.SOUTH, AUTO), "192.168.0.50", "Only the checked host is leased");
        refused(test, rogue.assign(player, Direction.DOWN, AUTO), "exhausted", "The only checked host is taken");

        var registries = test.getLevel().registryAccess();
        var restored = (PcBlockEntity) BlockEntity.loadStatic(server.getBlockPos(), server.getBlockState(),
                server.saveWithFullMetadata(registries), registries);
        test.assertTrue(restored != null && restored.service(0).orElse(null) == Service.DHCP
                && restored.dhcpScope(0).equals(server.dhcpScope(0)), "DHCP card and its scope persist");
        server.card().removeItem(0, 1);
        test.assertTrue(server.dhcpScope(0).offeredHosts(subnet) == 1, "Removing the card keeps its scope");
        server.card().setItem(0, dhcpCard());

        edit(player, DhcpMenu.Edit.OFFER_ALL, "0.0.0.0");
        test.assertTrue(server.dhcpScope(0).equals(DhcpScope.ALL) && admin.scope().offersAll(subnet), "Select All checks every host");
        test.assertTrue(admin.clickMenuButton(player, 0) && player.containerMenu instanceof DeviceMenu, "Back returns to terminal settings");
        terminal.open(player, Direction.NORTH);
        test.assertTrue(player.containerMenu instanceof DhcpMenu, "The terminal reopens the DHCP admin menu");
        var reopened = (DhcpMenu) player.containerMenu;
        server.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        test.assertFalse(reopened.stillValid(player), "Swapping the card closes the admin menu");
        test.succeed();
    }
}
