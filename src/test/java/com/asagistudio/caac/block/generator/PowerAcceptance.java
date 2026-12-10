package com.asagistudio.caac.block.generator;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.client.screen.RouterSubnetFields;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import com.asagistudio.caac.menu.StorageMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A player builds a powered LAN: a router, a storage PC and a terminal, which do nothing until the player puts coal
 * in a Simple Generator cabled to the router. Once the router's battery reaches 1 percent the terminal opens the
 * storage. When the fuel runs out and the battery empties, the router stops: ping names it, and the storage is out
 * of reach.
 */
public final class PowerAcceptance {
    private PowerAcceptance() {}

    private static void act(ServerPlayer player, Direction face, String action, String ip, int port) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, port).apply(player);
    }
    private static boolean lit(GameTestHelper test, BlockPos pos) {
        return test.getBlockState(pos).getValue(NetworkDeviceBlock.LIT);
    }

    public static void run(GameTestHelper test) {
        var generatorPos = new BlockPos(0, 1, 2);
        var routerPos = new BlockPos(2, 1, 2);
        var cable = new BlockPos(3, 1, 2);
        var pcPos = cable.east();
        var terminalPos = cable.north();
        test.setBlock(generatorPos, ModBlocks.GENERATOR.get());
        test.setBlock(generatorPos.east(), ModBlocks.CABLE.get());
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(cable, ModBlocks.CABLE.get());
        test.setBlock(pcPos, ModBlocks.PC.get());
        test.setBlock(terminalPos, ModBlocks.TERMINAL.get());
        var generator = test.getBlockEntity(generatorPos, GeneratorBlockEntity.class);
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        var pc = test.getBlockEntity(pcPos, PcBlockEntity.class);
        var terminal = test.getBlockEntity(terminalPos, TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(router.getBlockPos().getCenter());
        var storageIp = Ipv4Address.parse("192.168.1.10").orElseThrow();

        // Without power the player can still set everything up, but nothing answers.
        router.open(player, Direction.EAST);
        act(player, Direction.EAST, "set", new RouterSubnetFields("192.168.1.1", "24").cidr(), 0);
        pc.open(player, Direction.WEST);
        act(player, Direction.WEST, "set", storageIp.toString(), 0);
        var config = (DeviceMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(ModItems.CARD.get()));
        config.quickMoveStack(player, config.cardSlots);
        terminal.open(player, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.20", 0);
        test.assertFalse(router.running(), "A new router has an empty battery");
        var unpowered = terminal.ping(player, Direction.SOUTH, storageIp);
        test.assertTrue("router_stopped".equals(unpowered.error()) && unpowered.details().contains("192.168.1.1"),
                "Ping names the stopped router: " + unpowered.error() + " " + unpowered.details());
        act(player, Direction.SOUTH, "connect", storageIp.toString(), 0);
        test.assertFalse(player.containerMenu instanceof StorageMenu, "The storage is out of reach without power");

        // The player opens the generator and shift-clicks coal into its fuel slot.
        generator.open(player, Direction.EAST);
        var generatorMenu = (DeviceMenu) player.containerMenu;
        test.assertTrue(generatorMenu.generator, "The generator opens its own screen");
        player.getInventory().setItem(9, new ItemStack(Items.DIRT));
        generatorMenu.quickMoveStack(player, 1);
        test.assertTrue(generator.getItem(0).isEmpty(), "Only coal and charcoal go in");
        player.getInventory().setItem(9, new ItemStack(Items.COAL, 2));
        generatorMenu.quickMoveStack(player, 1);
        test.assertTrue(generator.getItem(0).is(Items.COAL), "Coal goes into the fuel slot");
        player.closeContainer();

        test.startSequence()
                // From its first tick: a block entity ticks only once its chunk's entities are loaded, which on a busy
                // server can take a few ticks after the test begins, so no fixed tick count is waited for.
                .thenWaitUntil(() -> test.assertTrue(generator.state() == GeneratorCore.State.GENERATING, "The generator burns the coal"))
                .thenExecute(() -> {
                    test.assertTrue(generator.getItem(0).getCount() == 1, "It burns one coal at a time");
                    test.assertFalse(router.running(), "The router waits for 1 percent before it runs");
                })
                .thenWaitUntil(() -> test.assertTrue(router.running(), "The router runs at 1 percent"))
                .thenWaitUntil(() -> test.assertTrue(lit(test, routerPos) && lit(test, pcPos) && lit(test, terminalPos)
                        && lit(test, generatorPos), "Router, PC, terminal and generator show they run"))
                .thenExecute(() -> {
                    terminal.open(player, Direction.SOUTH);
                    act(player, Direction.SOUTH, "connect", storageIp.toString(), 0);
                    test.assertTrue(player.containerMenu instanceof StorageMenu, "With power the terminal opens the storage");
                    var storage = (StorageMenu) player.containerMenu;
                    player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 3));
                    storage.quickMoveStack(player, 0);
                    test.assertTrue(pc.storage(0).getItem(0).is(Items.DIAMOND), "The diamonds are stored in the PC");
                    player.closeContainer();
                    // The fuel runs out: what is left burns away, and the battery is nearly spent.
                    generator.setItem(0, ItemStack.EMPTY);
                    generator.core().load(0, 0, 0);
                    router.battery().load(50, true);
                })
                .thenWaitUntil(() -> test.assertFalse(router.running(), "The router stops when the battery is empty"))
                .thenExecute(() -> {
                    test.assertTrue(generator.state() == GeneratorCore.State.NO_FUEL, "The generator has run out of fuel");
                    var reply = terminal.ping(player, Direction.SOUTH, storageIp);
                    test.assertTrue("router_stopped".equals(reply.error()) && reply.details().contains("192.168.1.1"),
                            "Ping names the router that stopped for lack of power");
                    terminal.open(player, Direction.SOUTH);
                    test.assertFalse(player.containerMenu instanceof StorageMenu, "The terminal can no longer open the storage");
                    test.assertTrue(pc.storage(0).getItem(0).getCount() == 3, "The stored diamonds wait in the PC");
                })
                .thenWaitUntil(() -> test.assertFalse(lit(test, routerPos) || lit(test, pcPos) || lit(test, terminalPos)
                        || lit(test, generatorPos), "Everything goes dark"))
                .thenExecute(() -> test.assertTrue(router.battery().restartLevel() == PowerSettings.SIMPLE_ROUTER_BATTERY / 100,
                        "It will run again at 1 percent"))
                .thenSucceed();
    }
}
