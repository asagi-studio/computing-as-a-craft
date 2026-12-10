package com.asagistudio.caac.block.battery;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.client.screen.RouterSubnetFields;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.BatteryMenu;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.diagnostics.Diagnostics;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.power.SimpleBatteryCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import com.asagistudio.caac.menu.StorageMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A player puts a Simple Battery on the cable between a generator and a router that powers a storage PC and a
 * terminal. While the coal burns the battery charges with what the router does not need; when the coal runs out the
 * battery takes over, and the terminal still opens the storage. The battery's screen and the network tester tell
 * what it does.
 */
public final class BatteryAcceptance {
    private BatteryAcceptance() {}

    private static void act(ServerPlayer player, Direction face, String action, String ip, int port) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, port).apply(player);
    }

    public static void run(GameTestHelper test) {
        var generatorPos = new BlockPos(0, 1, 2);
        var routerPos = new BlockPos(2, 1, 2);
        var cable = new BlockPos(3, 1, 2);
        var batteryPos = generatorPos.east().south();
        test.setBlock(generatorPos, ModBlocks.GENERATOR.get());
        test.setBlock(generatorPos.east(), ModBlocks.CABLE.get());
        test.setBlock(batteryPos, ModBlocks.BATTERY.get());
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(cable, ModBlocks.CABLE.get());
        test.setBlock(cable.east(), ModBlocks.PC.get());
        test.setBlock(cable.north(), ModBlocks.TERMINAL.get());
        var generator = test.getBlockEntity(generatorPos, GeneratorBlockEntity.class);
        var battery = test.getBlockEntity(batteryPos, BatteryBlockEntity.class);
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        var pc = test.getBlockEntity(cable.east(), PcBlockEntity.class);
        var terminal = test.getBlockEntity(cable.north(), TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(router.getBlockPos().getCenter());
        var storageIp = Ipv4Address.parse("192.168.1.10").orElseThrow();
        int use = PowerSettings.SIMPLE_ROUTER_USE + PowerSettings.PC_USE + PowerSettings.TERMINAL_USE;

        // The player sets up the LAN and puts coal in the generator.
        router.open(player, Direction.EAST);
        act(player, Direction.EAST, "set", new RouterSubnetFields("192.168.1.1", "24").cidr(), 0);
        pc.open(player, Direction.WEST);
        act(player, Direction.WEST, "set", storageIp.toString(), 0);
        var config = (DeviceMenu) player.containerMenu;
        player.getInventory().setItem(9, new ItemStack(ModItems.CARD.get()));
        config.quickMoveStack(player, config.cardSlots);
        terminal.open(player, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.20", 0);
        generator.open(player, Direction.EAST);
        player.getInventory().setItem(9, new ItemStack(Items.COAL, 2));
        ((DeviceMenu) player.containerMenu).quickMoveStack(player, 1);
        player.closeContainer();

        // The battery has no settings: right-clicking it shows its charge.
        battery.open(player, Direction.NORTH);
        test.assertTrue(player.containerMenu instanceof BatteryMenu, "The battery opens its own screen");
        test.assertTrue(((BatteryMenu) player.containerMenu).state() == SimpleBatteryCore.State.EMPTY, "A new battery is empty");
        player.closeContainer();

        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(router.running(), "The router runs on the coal"))
                .thenExecuteAfter(PowerSettings.WINDOW, () -> {
                    test.assertTrue(battery.core().stored() == 0, "While the router's battery has room, the generator gives it everything");
                    // Skip the minutes it takes the router's own battery to fill.
                    router.battery().load(router.battery().capacity(), true);
                })
                .thenWaitUntil(() -> test.assertTrue(battery.core().stored() > 0, "Once the router is full, the battery charges"))
                .thenExecuteAfter(PowerSettings.WINDOW, () -> {
                    battery.open(player, Direction.NORTH);
                    var screen = (BatteryMenu) player.containerMenu;
                    test.assertTrue(screen.state() == SimpleBatteryCore.State.CHARGING, "The screen says it is charging");
                    test.assertTrue(screen.in() == PowerSettings.GENERATOR_RATE - use && screen.generators() == 1,
                            "In: what the router does not need, from 1 generator: " + screen.in());
                    test.assertTrue(screen.out() == 0 && screen.routers() == 0, "Out: nothing while the coal burns");
                    generator.open(player, Direction.EAST);
                    var generatorScreen = (DeviceMenu) player.containerMenu;
                    test.assertTrue(generatorScreen.sources() == 1 && generatorScreen.batteries() == 1
                            && generatorScreen.charging() == PowerSettings.GENERATOR_RATE - use,
                            "The generator powers 1 router and charges 1 battery: " + generatorScreen.charging());
                    player.closeContainer();
                    // Skip ahead: the battery has charged for a while, and then the coal runs out.
                    battery.core().load(50_000);
                    generator.setItem(0, ItemStack.EMPTY);
                    generator.core().load(0, 0, 0);
                })
                .thenExecuteFor(PowerSettings.WINDOW * 3, () -> test.assertTrue(router.running(), "The battery keeps the router running"))
                .thenExecute(() -> {
                    test.assertTrue(generator.state() == GeneratorCore.State.NO_FUEL, "The generator is out of fuel");
                    test.assertTrue(router.battery().stored() >= router.battery().capacity() - use, "The router's own battery is not touched");
                    terminal.open(player, Direction.SOUTH);
                    test.assertTrue(terminal.ping(player, Direction.SOUTH, storageIp).error() == null, "Ping reaches the storage PC");
                    act(player, Direction.SOUTH, "connect", storageIp.toString(), 0);
                    test.assertTrue(player.containerMenu instanceof StorageMenu, "The terminal opens the storage on the battery's power");
                    var storage = (StorageMenu) player.containerMenu;
                    player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 3));
                    storage.quickMoveStack(player, 0);
                    test.assertTrue(pc.storage(0).getItem(0).is(Items.DIAMOND), "The diamonds are stored");
                    player.closeContainer();
                    battery.open(player, Direction.NORTH);
                    var screen = (BatteryMenu) player.containerMenu;
                    test.assertTrue(screen.state() == SimpleBatteryCore.State.DISCHARGING, "The screen says it is discharging");
                    test.assertTrue(screen.out() == use && screen.routers() == 1, "Out: the LAN's use, to 1 router: " + screen.out());
                    player.closeContainer();
                    // The network tester on the battery: one LAN for its one cable, and what it does.
                    var report = Diagnostics.device(battery);
                    test.assertTrue(report.faces().size() == 1 && report.faces().getFirst().address().isEmpty(), "One cabled face, no address");
                    test.assertTrue(report.power().filter(p -> p.battery() && p.use() == use && p.percent() == battery.core().percent()).isPresent(),
                            "The tester tells what it gives and holds");
                })
                .thenSucceed();
    }
}
