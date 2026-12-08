package com.asagistudio.caac.power;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.block.battery.BatteryBlock;
import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.topology.CableNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * How a Simple Battery works with the generators and routers on its cables. Each test lays out one row: generator,
 * cable, router, cable, PC (the router and PC use 6 FE/t), with the battery beside the first cable.
 */
public final class BatteryGameTest {
    private BatteryGameTest() {}

    private static final BlockPos GENERATOR = new BlockPos(0, 1, 2), CABLE = new BlockPos(1, 1, 2), ROUTER = new BlockPos(2, 1, 2),
            PC = new BlockPos(4, 1, 2), BATTERY = CABLE.south(), SECOND_BATTERY = CABLE.north();
    private static final int USE = PowerSettings.SIMPLE_ROUTER_USE + PowerSettings.PC_USE;

    private record Row(GeneratorBlockEntity generator, RouterBlockEntity router, BatteryBlockEntity battery) {}
    private static Row row(GameTestHelper test, int coal) {
        test.setBlock(GENERATOR, ModBlocks.GENERATOR.get());
        test.setBlock(CABLE, ModBlocks.CABLE.get());
        test.setBlock(ROUTER, ModBlocks.ROUTER.get());
        test.setBlock(ROUTER.east(), ModBlocks.CABLE.get());
        test.setBlock(PC, ModBlocks.PC.get());
        test.setBlock(BATTERY, ModBlocks.BATTERY.get());
        var generator = test.getBlockEntity(GENERATOR, GeneratorBlockEntity.class);
        if (coal > 0) generator.setItem(0, new ItemStack(Items.COAL, coal));
        return new Row(generator, test.getBlockEntity(ROUTER, RouterBlockEntity.class), test.getBlockEntity(BATTERY, BatteryBlockEntity.class));
    }
    private static boolean lit(GameTestHelper test, BlockPos pos) { return test.getBlockState(pos).getValue(NetworkDeviceBlock.LIT); }

    /** The generator covers the router first and charges the battery with the rest; the battery gives nothing. */
    public static void charges(GameTestHelper test) {
        var row = row(test, 1);
        row.router().battery().load(row.router().battery().capacity(), true);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    var core = row.battery().core();
                    test.assertTrue(row.router().running(), "The router runs");
                    test.assertTrue(row.generator().batteries().equals(java.util.List.of(row.battery())), "The generator reaches the battery");
                    test.assertTrue(core.inRate() == PowerSettings.GENERATOR_RATE - USE,
                            "The battery gets what the full router has no room for: " + core.inRate());
                    test.assertTrue(core.outRate() == 0 && row.router().batteries() == 0, "The generator covers the router, so the battery gives nothing");
                    test.assertTrue(row.generator().chargeRate() == PowerSettings.GENERATOR_RATE - USE, "The generator tells what it charges: " + row.generator().chargeRate());
                    test.assertTrue(core.state() == SimpleBatteryCore.State.CHARGING, "The battery is charging");
                    test.assertTrue(row.battery().chargingGenerators() == 1, "The battery knows one generator charges it");
                    test.assertTrue(test.getBlockState(BATTERY).getValue(BatteryBlock.CHARGE) == 1, "Its first lamp lights");
                    var lan = com.asagistudio.caac.network.diagnostics.Diagnostics.lan(CableNetwork.scan(row.router(), Direction.WEST));
                    test.assertTrue(lan.problems().stream().filter(p -> p.code().equals("unaddressed")).allMatch(p -> p.args().equals(java.util.List.of("1"))),
                            "Only the PC lacks an address; a battery has none to set: " + lan.problems());
                    test.assertTrue(lan.nodes().stream().anyMatch(node -> node.power().filter(p -> p.battery() && p.percent() == 0).isPresent()),
                            "The tester lists the battery with its charge");
                })
                .thenSucceed();
    }

    /** With the fuel gone, the battery gives exactly what the router is short of, and the LAN keeps running. */
    public static void ridesOut(GameTestHelper test) {
        var row = row(test, 0);
        row.router().battery().load(row.router().battery().capacity(), true);
        row.battery().core().load(100_000);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    var core = row.battery().core();
                    test.assertTrue(row.generator().state() == GeneratorCore.State.NO_FUEL, "The generator has no fuel");
                    test.assertTrue(core.outRate() == USE, "The battery gives only the router's shortfall: " + core.outRate());
                    test.assertTrue(row.router().battery().stored() >= row.router().battery().capacity() - USE,
                            "The router's own battery stays full: " + row.router().battery().stored());
                    test.assertTrue(row.router().running() && row.router().batteries() == 1, "The router runs on the battery");
                    test.assertTrue(row.router().supply() == USE, "The router counts what the battery gives as supply: " + row.router().supply());
                    test.assertTrue(core.state() == SimpleBatteryCore.State.DISCHARGING && row.battery().poweredRouters() == 1, "The battery is discharging to one router");
                    test.assertTrue(lit(test, PC), "The PC has power");
                })
                .thenSucceed();
    }

    /**
     * When the battery runs dry the router lives on its own battery, then stops. Fuel in the generator restarts it at
     * 1 percent, and the battery charges only once the router has room for nothing more.
     */
    public static void emptyThenRestart(GameTestHelper test) {
        var row = row(test, 0);
        var router = row.router();
        router.battery().load(100, true);
        row.battery().core().load(300);
        int restart = router.battery().restartLevel();
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(row.battery().core().stored() == 0, "The router draws the battery dry"))
                .thenExecute(() -> test.assertTrue(router.running(), "The router still runs on what the battery gave it"))
                .thenWaitUntil(() -> test.assertFalse(router.running(), "Then the router stops"))
                .thenExecuteAfter(PowerSettings.WINDOW + 1, () -> {
                    test.assertTrue(row.battery().core().state() == SimpleBatteryCore.State.EMPTY, "The battery is empty");
                    test.assertTrue("router_stopped".equals(LanPower.of(CableNetwork.scan(router, Direction.EAST)).error()), "The LAN has no power");
                    test.assertFalse(lit(test, PC), "The PC goes dark");
                    row.generator().setItem(0, new ItemStack(Items.COAL));
                })
                .thenWaitUntil(() -> test.assertTrue(router.running(), "With coal the router runs again"))
                .thenExecute(() -> {
                    test.assertTrue(router.battery().stored() >= restart && router.battery().stored() < restart + 2 * PowerSettings.GENERATOR_RATE,
                            "It restarted at 1 percent: " + router.battery().stored());
                    test.assertTrue(row.battery().core().stored() == 0, "The router has room, so the battery gets nothing yet");
                })
                .thenSucceed();
    }

    /** Two batteries share the router's shortfall equally. */
    public static void share(GameTestHelper test) {
        var row = row(test, 0);
        test.setBlock(SECOND_BATTERY, ModBlocks.BATTERY.get());
        var second = test.getBlockEntity(SECOND_BATTERY, BatteryBlockEntity.class);
        row.router().battery().load(1_000, true);
        row.battery().core().load(10_000);
        second.core().load(10_000);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    int first = row.battery().core().stored(), other = second.core().stored();
                    test.assertTrue(first < 10_000 && Math.abs(first - other) <= 1, "Both gave the same: " + first + ", " + other);
                    test.assertTrue(row.battery().core().outRate() == PowerSettings.BATTERY_RATE,
                            "A router filling its own battery takes each battery's full rate: " + row.battery().core().outRate());
                    test.assertTrue(row.router().batteries() == 2, "The router draws on both");
                })
                .thenSucceed();
    }

    /** A full battery never charges an empty one beside it: batteries only give to routers. */
    public static void noExchange(GameTestHelper test) {
        var row = row(test, 0);
        test.setBlock(SECOND_BATTERY, ModBlocks.BATTERY.get());
        var empty = test.getBlockEntity(SECOND_BATTERY, BatteryBlockEntity.class);
        row.router().battery().load(row.router().battery().capacity(), true);
        row.battery().core().load(PowerSettings.BATTERY_CAPACITY);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    test.assertTrue(empty.core().stored() == 0, "The empty battery stays empty");
                    test.assertTrue(row.battery().core().outRate() == USE, "The full one gives the router its use: " + row.battery().core().outRate());
                })
                .thenSucceed();
    }

    /** A battery cabled to the LAN on two faces is one battery: the router shares its need evenly with the other one. */
    public static void twoFacesCountOnce(GameTestHelper test) {
        var row = row(test, 0);
        test.setBlock(ROUTER.south(), ModBlocks.CABLE.get());
        test.setBlock(SECOND_BATTERY, ModBlocks.BATTERY.get());
        var other = test.getBlockEntity(SECOND_BATTERY, BatteryBlockEntity.class);
        row.router().battery().load(row.router().battery().capacity(), true);
        row.battery().core().load(PowerSettings.BATTERY_CAPACITY);
        other.core().load(PowerSettings.BATTERY_CAPACITY);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    test.assertTrue(row.battery().connected(Direction.NORTH) && row.battery().connected(Direction.EAST),
                            "The battery touches the LAN on two faces");
                    int a = row.battery().core().outRate(), b = other.core().outRate();
                    test.assertTrue(a == USE / 2 && b == USE / 2, "Each gives half the router's use: " + a + " and " + b);
                    var lan = com.asagistudio.caac.network.diagnostics.Diagnostics.lan(CableNetwork.scan(row.router(), Direction.WEST));
                    long rows = lan.nodes().stream().filter(node -> node.power().filter(p -> p.battery()).isPresent()).count();
                    test.assertTrue(rows == 2, "The tester lists two batteries, not three: " + rows);
                    test.assertTrue(lan.batteries() == 2 && lan.batteryPercent() == 99,
                            "The LAN's battery charge counts both, once each: " + lan.batteries() + ", " + lan.batteryPercent() + "%");
                    // The router's title counts the battery once too: one fewer than its ports on the LAN.
                    var scan = CableNetwork.scan(row.router(), Direction.WEST);
                    long ports = scan.ports().stream().filter(p -> !(p.device() instanceof com.asagistudio.caac.block.router.RouterBlockEntity)).count();
                    int devices = com.asagistudio.caac.network.topology.LanSummary.of(row.router(), Direction.WEST).devices();
                    test.assertTrue(devices == ports - 1, "The router counts " + devices + " devices on " + ports + " ports");
                    // On the battery's own page, its two faces are two rows, told apart by their sides.
                    var page = com.asagistudio.caac.network.diagnostics.Diagnostics.device(row.battery());
                    test.assertTrue(page.bySide() && page.faces().stream().map(f -> f.face()).distinct().count() == 2,
                            "The battery's page lists its faces by side: " + page.faces());
                })
                .thenSucceed();
    }

    /**
     * A router in another chunk than the battery it draws on marks its own chunk to be saved at once, so a save of
     * both chunks never keeps the battery's loss without the router's gain.
     */
    public static void drawIsSavedAtOnce(GameTestHelper test) {
        // High above the other tests, so the long cable touches nothing of theirs.
        var batteryPos = new BlockPos(0, 10, 1);
        var routerPos = new BlockPos(18, 10, 1);
        test.setBlock(batteryPos, ModBlocks.BATTERY.get());
        for (int x = 1; x < routerPos.getX(); x++) test.setBlock(new BlockPos(x, 10, 1), ModBlocks.CABLE.get());
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        var battery = test.getBlockEntity(batteryPos, BatteryBlockEntity.class);
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        battery.core().load(PowerSettings.BATTERY_CAPACITY);
        router.battery().load(router.battery().capacity(), true);
        var chunk = test.getLevel().getChunkAt(test.absolutePos(routerPos));
        test.assertTrue(chunk != test.getLevel().getChunkAt(test.absolutePos(batteryPos)), "The router and the battery are in different chunks");
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW + 3, () -> test.assertTrue(battery.core().outRate() > 0, "The router draws on the battery"))
                .thenExecute(chunk::tryMarkSaved)
                .thenExecuteAfter(2, () -> test.assertTrue(chunk.isUnsaved(), "What the router took is to be saved"))
                .thenSucceed();
    }
    /** Cut off with the wiring wrench, a battery gives nothing more at once, not after the router's next count. */
    public static void cutCableStopsAtOnce(GameTestHelper test) {
        // High above the other tests: battery, two cables, router.
        var batteryPos = new BlockPos(0, 12, 5);
        var first = new BlockPos(1, 12, 5);
        var second = new BlockPos(2, 12, 5);
        var routerPos = new BlockPos(3, 12, 5);
        test.setBlock(batteryPos, ModBlocks.BATTERY.get());
        test.setBlock(first, ModBlocks.CABLE.get());
        test.setBlock(second, ModBlocks.CABLE.get());
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        var battery = test.getBlockEntity(batteryPos, BatteryBlockEntity.class);
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        battery.core().load(100_000);
        router.battery().load(router.battery().capacity(), true);
        long[] before = new long[1];
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW + 3, () -> test.assertTrue(battery.core().outRate() > 0, "The router draws on the battery"))
                .thenExecute(() -> {
                    var a = test.getBlockEntity(first, com.asagistudio.caac.block.cable.lan.CableConnections.class);
                    var b = test.getBlockEntity(second, com.asagistudio.caac.block.cable.lan.CableConnections.class);
                    test.assertFalse(a.toggleWith(b, Direction.EAST), "The wrench cuts the cables apart");
                    before[0] = battery.core().stored();
                })
                .thenExecuteAfter(5, () -> test.assertTrue(battery.core().stored() == before[0],
                        "The cut-off battery gives nothing more: " + before[0] + " then " + battery.core().stored()))
                .thenSucceed();
    }

    /** Power moves only with devices still in place and in loaded chunks. */
    public static void onlyLiveDevicesMovePower(GameTestHelper test) {
        test.setBlock(BATTERY, ModBlocks.BATTERY.get());
        var battery = test.getBlockEntity(BATTERY, BatteryBlockEntity.class);
        test.assertTrue(battery.live(), "A battery in place is live");
        // One kept by a router's count, but whose chunk is not loaded (as while it waits to unload).
        var far = new BlockPos(29_000_000, 64, 29_000_000);
        var away = new BatteryBlockEntity(far, battery.getBlockState());
        away.setLevel(test.getLevel());
        test.assertFalse(test.getLevel().hasChunkAt(far) || away.live(), "A battery in an unloaded chunk is not live");
        test.setBlock(BATTERY, net.minecraft.world.level.block.Blocks.AIR);
        test.assertFalse(battery.live(), "A battery taken away is not live");
        test.succeed();
    }
}
