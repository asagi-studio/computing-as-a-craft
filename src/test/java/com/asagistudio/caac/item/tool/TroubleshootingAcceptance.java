package com.asagistudio.caac.item.tool;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DiagnosticsMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.payload.ConfigAction;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A player joins a second PC that already uses the storage PC's address. The terminal stops connecting;
 * ping and the network tester point at the duplicate, and readdressing the newcomer restores access.
 */
public final class TroubleshootingAcceptance {
    private static void act(ServerPlayer player, Direction face, String action, String ip) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, 0).apply(player);
    }
    private static void install(ServerPlayer player) {
        DeviceMenu config = (DeviceMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(ModItems.CARD.get()));
        config.quickMoveStack(player, config.cardSlots);
    }
    private static DiagnosticsMenu inspect(GameTestHelper test, ServerPlayer player, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TESTER.get()));
        var absolute = test.absolutePos(pos);
        ModItems.TESTER.get().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(absolute.getCenter(), Direction.UP, absolute, false)));
        return (DiagnosticsMenu) player.containerMenu;
    }

    public static void run(GameTestHelper test) {
        var storagePos = new BlockPos(0, 1, 1);
        var terminalPos = new BlockPos(3, 1, 1);
        var newcomerPos = new BlockPos(2, 1, 4);
        test.setBlock(storagePos, ModBlocks.PC.get());
        test.setBlock(storagePos.east(), ModBlocks.CABLE.get());
        test.setBlock(storagePos.east(2), ModBlocks.CABLE.get());
        test.setBlock(terminalPos, ModBlocks.TERMINAL.get());
        test.setBlock(newcomerPos, ModBlocks.PC.get());
        test.setBlock(newcomerPos.west(), ModBlocks.CABLE.get());
        // The storage LAN's router gives it power; it has no subnet, so the PCs keep their typed addresses.
        test.setBlock(storagePos.east().north(), ModBlocks.ROUTER.get());
        com.asagistudio.caac.TestPower.charge(test.getBlockEntity(storagePos.east().north(), com.asagistudio.caac.block.router.RouterBlockEntity.class));
        var storage = test.getBlockEntity(storagePos, PcBlockEntity.class);
        var terminal = test.getBlockEntity(terminalPos, TerminalBlockEntity.class);
        var newcomer = test.getBlockEntity(newcomerPos, PcBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(test.absolutePos(new BlockPos(2, 1, 2)).getCenter());

        storage.open(player, Direction.EAST);
        act(player, Direction.EAST, "set", "10.0.0.1");
        install(player);
        terminal.open(player, Direction.WEST);
        act(player, Direction.WEST, "set", "10.0.0.2");
        newcomer.open(player, Direction.WEST);
        act(player, Direction.WEST, "set", "10.0.0.1");
        test.setBlock(newcomerPos.west().north(), ModBlocks.CABLE.get());
        test.setBlock(newcomerPos.west().north(2), ModBlocks.CABLE.get());

        terminal.open(player, Direction.WEST);
        act(player, Direction.WEST, "connect", "10.0.0.1");
        test.assertTrue(player.containerMenu instanceof DeviceMenu, "The terminal no longer reaches storage");
        var destination = Ipv4Address.parse("10.0.0.1").orElseThrow();
        test.assertTrue("conflict".equals(terminal.ping(player, Direction.WEST, destination).error()), "Ping names the duplicate");

        var lan = inspect(test, player, storagePos.east()).lan().orElseThrow();
        test.assertTrue(lan.problems().size() == 1 && lan.problems().getFirst().code().equals("conflict")
                && lan.problems().getFirst().args().equals(List.of("10.0.0.1", "2")), "The LAN report shows which address is duplicated");
        test.assertTrue(lan.nodes().stream().filter(node -> node.address().equals(Optional.of(destination)))
                .anyMatch(node -> node.pos().equals(test.absolutePos(newcomerPos))), "The report locates the newcomer");
        var device = inspect(test, player, newcomerPos).device().orElseThrow();
        test.assertTrue(device.faces().stream().anyMatch(face -> face.face() == Direction.WEST
                && face.address().equals(Optional.of(destination))), "The device report confirms the newcomer's face");

        newcomer.open(player, Direction.WEST);
        act(player, Direction.WEST, "set", "10.0.0.3");
        test.assertTrue(inspect(test, player, storagePos.east()).lan().orElseThrow().problems().isEmpty(), "The LAN is healthy again");
        var reply = terminal.ping(player, Direction.WEST, destination);
        test.assertTrue(reply.error() == null && reply.host() == storage, "Ping reaches the storage PC");
        terminal.open(player, Direction.WEST);
        act(player, Direction.WEST, "connect", "10.0.0.1");
        test.assertTrue(player.containerMenu instanceof ChestMenu, "The terminal opens storage again");
        test.succeed();
    }
}
