package com.asagistudio.caac.power;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceBlock;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.diagnostics.Diagnostics;
import com.asagistudio.caac.network.topology.CableNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * How power moves through the world: a Simple Generator feeds the routers on its LAN cables, a router runs its LAN
 * from its battery, stops when the battery is empty and runs again at 10 percent. Each test lays out its own row:
 * generator, cable, router, cable, devices.
 */
public final class PowerGameTest {
    private PowerGameTest() {}

    private static boolean lit(GameTestHelper test, BlockPos pos) {
        return test.getBlockState(pos).getValue(NetworkDeviceBlock.LIT);
    }
    private static GeneratorBlockEntity generator(GameTestHelper test, BlockPos pos, int coal) {
        test.setBlock(pos, ModBlocks.GENERATOR.get());
        var generator = test.getBlockEntity(pos, GeneratorBlockEntity.class);
        if (coal > 0) generator.setItem(0, new ItemStack(Items.COAL, coal));
        return generator;
    }
    private static boolean lowPower(RouterBlockEntity router, Direction face) {
        return Diagnostics.lan(CableNetwork.scan(router, face)).problems().stream()
                .anyMatch(problem -> problem.code().equals("router_low_power"));
    }

    /** One coal-fed generator covers a router and a PC: the router runs, the PC has power, and the battery fills. */
    public static void enough(GameTestHelper test) {
        var generator = generator(test, new BlockPos(0, 1, 2), 1);
        test.setBlock(new BlockPos(1, 1, 2), ModBlocks.CABLE.get());
        var routerPos = new BlockPos(2, 1, 2);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(new BlockPos(3, 1, 2), ModBlocks.CABLE.get());
        var pcPos = new BlockPos(4, 1, 2);
        test.setBlock(pcPos, ModBlocks.PC.get());
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        router.battery().load(1_000, true);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    test.assertTrue(router.running(), "The router runs on the generator's power");
                    test.assertTrue(router.totalUse() == PowerSettings.SIMPLE_ROUTER_USE + PowerSettings.PC_USE,
                            "The router counts its own use and the PC's: " + router.totalUse());
                    test.assertTrue(router.supply() == PowerSettings.GENERATOR_RATE, "The generator offers its full rate: " + router.supply());
                    test.assertTrue(router.generators() == 1, "The router knows one generator feeds it");
                    test.assertTrue(router.battery().stored() > 1_000, "More comes in than goes out, so the battery fills");
                    test.assertTrue(generator.state() == GeneratorCore.State.GENERATING, "The generator burns");
                    test.assertTrue(generator.routers().equals(java.util.List.of(router)), "The generator reaches the router");
                    test.assertTrue(lit(test, routerPos) && lit(test, pcPos) && lit(test, new BlockPos(0, 1, 2)),
                            "Router, PC and generator show they run");
                    test.assertFalse(lowPower(router, Direction.EAST), "No power problem while supply covers use");
                })
                .thenSucceed();
    }

    /** Three high-spec PCs use more than one generator makes: the battery runs down, then the LAN stops. */
    public static void shortage(GameTestHelper test) {
        generator(test, new BlockPos(0, 1, 2), 1);
        test.setBlock(new BlockPos(1, 1, 2), ModBlocks.CABLE.get());
        var routerPos = new BlockPos(2, 1, 2);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        var cable = new BlockPos(3, 1, 2);
        test.setBlock(cable, ModBlocks.CABLE.get());
        test.setBlock(cable.east(), ModBlocks.HIGH_SPEC_PC.get());
        test.setBlock(cable.north(), ModBlocks.HIGH_SPEC_PC.get());
        test.setBlock(cable.south(), ModBlocks.HIGH_SPEC_PC.get());
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        int use = PowerSettings.SIMPLE_ROUTER_USE + 3 * PowerSettings.HIGH_SPEC_PC_USE;
        router.battery().load(300, true);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW + 5, () -> {
                    test.assertTrue(router.totalUse() == use, "The router counts three high-spec PCs: " + router.totalUse());
                    test.assertTrue(router.supply() < use, "One generator does not cover them");
                    test.assertTrue(router.running(), "The battery still covers the gap");
                    test.assertTrue(lowPower(router, Direction.EAST), "The tester warns that the router is short of power");
                    test.assertTrue(lit(test, cable.east()), "The PCs still have power");
                })
                .thenWaitUntil(() -> test.assertFalse(router.running(), "The router stops when its battery runs out"))
                .thenExecute(() -> {
                    var lan = LanPower.of(CableNetwork.scan(router, Direction.EAST));
                    test.assertTrue("router_stopped".equals(lan.error()), "The LAN has no power while its router is stopped");
                    test.assertFalse(lit(test, routerPos), "A stopped router goes dark");
                })
                .thenWaitUntil(() -> test.assertFalse(lit(test, cable.east()) || lit(test, cable.north()) || lit(test, cable.south()),
                        "The PCs go dark with their router"))
                .thenSucceed();
    }

    /** A battery covers a while without supply; when the fuel comes back the router has never stopped. */
    public static void rideOut(GameTestHelper test) {
        var generator = generator(test, new BlockPos(0, 1, 2), 0);
        test.setBlock(new BlockPos(1, 1, 2), ModBlocks.CABLE.get());
        var routerPos = new BlockPos(2, 1, 2);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(new BlockPos(3, 1, 2), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(4, 1, 2), ModBlocks.PC.get());
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        router.battery().load(1_000, true);
        int[] lowest = {Integer.MAX_VALUE};
        test.startSequence()
                .thenExecuteFor(PowerSettings.WINDOW * 3, () -> {
                    test.assertTrue(router.running(), "The battery keeps the router running without supply");
                    lowest[0] = Math.min(lowest[0], router.battery().stored());
                })
                .thenExecute(() -> {
                    test.assertTrue(lowest[0] < 1_000, "The router drew on its battery");
                    test.assertTrue(generator.state() == GeneratorCore.State.NO_FUEL, "The generator has nothing to burn");
                    generator.setItem(0, new ItemStack(Items.CHARCOAL));
                })
                .thenExecuteFor(PowerSettings.WINDOW * 2, () -> test.assertTrue(router.running(), "The router never stopped"))
                .thenExecute(() -> {
                    test.assertTrue(router.battery().stored() > lowest[0], "With charcoal burning the battery fills again");
                    test.assertTrue(generator.state() == GeneratorCore.State.GENERATING, "Charcoal burns like coal");
                })
                .thenSucceed();
    }

    /** A stopped router waits for 10 percent of its battery and then runs at once, with no starting state. */
    public static void restart(GameTestHelper test) {
        var generator = generator(test, new BlockPos(0, 1, 2), 0);
        test.setBlock(new BlockPos(1, 1, 2), ModBlocks.CABLE.get());
        var routerPos = new BlockPos(2, 1, 2);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(new BlockPos(3, 1, 2), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(4, 1, 2), ModBlocks.TERMINAL.get());
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        int level = router.battery().restartLevel();
        router.battery().load(level - 100, false);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW, () -> {
                    test.assertTrue(level == PowerSettings.SIMPLE_ROUTER_BATTERY / 10, "The restart level is 10 percent: " + level);
                    test.assertFalse(router.running(), "Below 10 percent the router stays stopped");
                    test.assertTrue(router.battery().stored() == level - 100, "A stopped router and its LAN use nothing");
                    generator.setItem(0, new ItemStack(Items.COAL));
                })
                .thenWaitUntil(() -> test.assertTrue(router.running(), "The router runs again at 10 percent"))
                .thenExecute(() -> test.assertTrue(router.battery().stored() >= level
                        && router.battery().stored() < level + 2 * PowerSettings.GENERATOR_RATE,
                        "It restarted as soon as it reached 10 percent: " + router.battery().stored()))
                .thenWaitUntil(() -> test.assertTrue(lit(test, new BlockPos(4, 1, 2)), "The terminal has power again"))
                .thenSucceed();
    }

    /** A generator between two LANs powers both routers, sharing equally, without joining the LANs. */
    public static void twoLans(GameTestHelper test) {
        var generatorPos = new BlockPos(2, 1, 2);
        var generator = generator(test, generatorPos, 1);
        test.setBlock(generatorPos.west(), ModBlocks.CABLE.get());
        test.setBlock(generatorPos.west(2), ModBlocks.ROUTER.get());
        test.setBlock(generatorPos.east(), ModBlocks.CABLE.get());
        test.setBlock(generatorPos.east(2), ModBlocks.ROUTER.get());
        var west = test.getBlockEntity(generatorPos.west(2), RouterBlockEntity.class);
        var east = test.getBlockEntity(generatorPos.east(2), RouterBlockEntity.class);
        west.battery().load(1_000, true);
        east.battery().load(1_000, true);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    test.assertTrue(generator.routers().size() == 2, "The generator reaches both routers");
                    test.assertTrue(west.supply() == PowerSettings.GENERATOR_RATE / 2 && east.supply() == PowerSettings.GENERATOR_RATE / 2,
                            "Each router is offered half: " + west.supply() + ", " + east.supply());
                    test.assertTrue(west.running() && east.running(), "Both routers run");
                    var lan = CableNetwork.scan(west, Direction.EAST);
                    test.assertFalse(lan.ports().stream().anyMatch(port -> port.device() == east),
                            "The generator passes power, not data: the routers are on separate LANs");
                })
                .thenSucceed();
    }

    /** Fiber carries data between Basic Routers but no power, and a WAN side uses none. */
    public static void fiber(GameTestHelper test) {
        // Generator, LAN cable and router A along x; fiber, router B, LAN cable and a PC along z.
        generator(test, new BlockPos(0, 1, 0), 1);
        test.setBlock(new BlockPos(1, 1, 0), ModBlocks.CABLE.get());
        var aPos = new BlockPos(2, 1, 0);
        test.setBlock(aPos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(aPos.south(), ModBlocks.FIBER_CABLE.get());
        var bPos = aPos.south(2);
        test.setBlock(bPos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(bPos.south(), ModBlocks.CABLE.get());
        var pcPos = bPos.south(2);
        test.setBlock(pcPos, ModBlocks.PC.get());
        var a = test.getBlockEntity(aPos, BasicRouterBlockEntity.class);
        var b = test.getBlockEntity(bPos, BasicRouterBlockEntity.class);
        a.battery().load(1_000, true);
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    test.assertTrue(CableNetwork.scan(a, Direction.SOUTH).ports().stream().anyMatch(port -> port.device() == b),
                            "The fiber links the two Basic Routers");
                    test.assertTrue(a.running() && a.supply() == PowerSettings.GENERATOR_RATE, "The LAN cable side gets the generator's power");
                    test.assertTrue(a.totalUse() == PowerSettings.BASIC_ROUTER_USE,
                            "The WAN side and the far router's LAN use nothing of this router's power: " + a.totalUse());
                    test.assertTrue(b.supply() == 0 && b.generators() == 0 && b.battery().stored() == 0,
                            "Nothing reaches the far router through the fiber");
                    test.assertFalse(b.running() || lit(test, bPos) || lit(test, pcPos), "The far router and its PC have no power");
                })
                .thenSucceed();
    }
}
