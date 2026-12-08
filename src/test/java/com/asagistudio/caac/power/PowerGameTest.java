package com.asagistudio.caac.power;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.payload.ConfigAction;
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
 * from its battery, stops when the battery is empty and runs again at 1 percent. Each test lays out its own row:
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

    /** A stopped router waits for 1 percent of its battery and then runs at once, with no starting state. */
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
                    test.assertTrue(level == PowerSettings.SIMPLE_ROUTER_BATTERY / 100, "The restart level is 1 percent: " + level);
                    test.assertFalse(router.running(), "Below 1 percent the router stays stopped");
                    test.assertTrue(router.battery().stored() == level - 100, "A stopped router and its LAN use nothing");
                    generator.setItem(0, new ItemStack(Items.COAL));
                })
                .thenWaitUntil(() -> test.assertTrue(router.running(), "The router runs again at 1 percent"))
                .thenExecute(() -> test.assertTrue(router.battery().stored() >= level
                        && router.battery().stored() < level + 2 * PowerSettings.GENERATOR_RATE,
                        "It restarted as soon as it reached 1 percent: " + router.battery().stored()))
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

    /**
     * One generator between a full router, which only has room for its own 2 FE/t, and a router whose LAN uses
     * 14 FE/t: the second receives what the first cannot take (18 FE/t), so its battery fills and it is not short.
     */
    public static void unevenLoad(GameTestHelper test) {
        var generatorPos = new BlockPos(2, 1, 2);
        generator(test, generatorPos, 1);
        test.setBlock(generatorPos.west(), ModBlocks.CABLE.get());
        test.setBlock(generatorPos.west(2), ModBlocks.ROUTER.get());
        var busyPos = generatorPos.east(2);
        test.setBlock(generatorPos.east(), ModBlocks.CABLE.get());
        test.setBlock(busyPos, ModBlocks.ROUTER.get());
        test.setBlock(generatorPos.east().north(), ModBlocks.PC.get());
        test.setBlock(generatorPos.east().south(), ModBlocks.PC.get());
        test.setBlock(busyPos.south(), ModBlocks.CABLE.get());
        test.setBlock(busyPos.south(2), ModBlocks.PC.get());
        var full = test.getBlockEntity(generatorPos.west(2), RouterBlockEntity.class);
        var busy = test.getBlockEntity(busyPos, RouterBlockEntity.class);
        full.battery().load(full.battery().capacity(), true);
        busy.battery().load(5_000, true);
        int use = PowerSettings.SIMPLE_ROUTER_USE + 3 * PowerSettings.PC_USE;
        test.startSequence()
                .thenExecuteAfter(PowerSettings.WINDOW * 2, () -> {
                    test.assertTrue(busy.totalUse() == use, "The busy router uses 14 FE/t: " + busy.totalUse());
                    test.assertTrue(full.supply() <= PowerSettings.SIMPLE_ROUTER_USE + 1,
                            "The full router takes only what it uses: " + full.supply());
                    test.assertTrue(busy.supply() > use, "The busy router receives the rest: " + busy.supply());
                    test.assertTrue(busy.battery().stored() > 5_000, "Its battery fills");
                    test.assertFalse(lowPower(busy, Direction.EAST), "The tester does not call it short of power");
                })
                .thenSucceed();
    }

    /**
     * Two terminals given the same address apart, then cabled onto one LAN whose router is stopped: ping tells of
     * the duplicate first, since it must be fixed whether or not the power comes back.
     */
    public static void conflictFirst(GameTestHelper test) {
        var routerPos = new BlockPos(0, 1, 0);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(new BlockPos(1, 1, 0), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(2, 1, 0), ModBlocks.TERMINAL.get());
        test.setBlock(new BlockPos(1, 1, 2), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(2, 1, 2), ModBlocks.TERMINAL.get());
        var first = test.getBlockEntity(new BlockPos(2, 1, 0), TerminalBlockEntity.class);
        var second = test.getBlockEntity(new BlockPos(2, 1, 2), TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(test.absolutePos(new BlockPos(1, 1, 1)).getCenter());
        var ip = Ipv4Address.parse("192.168.1.20").orElseThrow();
        var destination = Ipv4Address.parse("192.168.1.10").orElseThrow();
        for (var terminal : java.util.List.of(first, second)) {
            terminal.open(player, Direction.WEST);
            new ConfigAction(player.containerMenu.containerId, Direction.WEST, "set", ip.toString(), 0).apply(player);
            test.assertTrue(terminal.address(Direction.WEST).equals(java.util.Optional.of(ip)), "Each terminal takes the address on its own");
        }
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        test.assertFalse(router.running(), "The router has no power");
        test.assertTrue("router_stopped".equals(first.ping(player, Direction.WEST, destination).error()),
                "Alone on the LAN, the terminal is told the router is stopped");
        test.setBlock(new BlockPos(1, 1, 1), ModBlocks.CABLE.get());
        test.assertTrue("conflict".equals(first.ping(player, Direction.WEST, destination).error()),
                "With the duplicate on the LAN, ping tells of the duplicate before the power");
        test.succeed();
    }

    /**
     * A PC powered by two routers on its LAN stays lit while either runs, and goes dark as soon as the last one
     * stops, without waiting out the grace given to a router that falls silent.
     */
    public static void lastRouterStops(GameTestHelper test) {
        var firstPos = new BlockPos(0, 1, 2);
        var secondPos = new BlockPos(3, 1, 2);
        var pcPos = new BlockPos(2, 1, 1);
        test.setBlock(firstPos, ModBlocks.ROUTER.get());
        test.setBlock(new BlockPos(1, 1, 2), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(2, 1, 2), ModBlocks.CABLE.get());
        test.setBlock(secondPos, ModBlocks.ROUTER.get());
        test.setBlock(pcPos, ModBlocks.PC.get());
        var first = test.getBlockEntity(firstPos, RouterBlockEntity.class);
        var second = test.getBlockEntity(secondPos, RouterBlockEntity.class);
        com.asagistudio.caac.TestPower.charge(first, second);
        test.startSequence()
                // A full window, so that each router has told the PC once.
                .thenIdle(PowerSettings.WINDOW + 1)
                .thenExecute(() -> test.assertTrue(lit(test, pcPos), "Both routers power the PC"))
                // Too little for one more tick: the router stops on its next tick and says so.
                .thenExecute(() -> first.battery().load(1, true))
                .thenExecuteAfter(2, () -> {
                    test.assertFalse(first.running(), "The first router has stopped");
                    test.assertTrue(lit(test, pcPos), "The second router still powers the PC");
                    second.battery().load(1, true);
                })
                .thenExecuteAfter(2, () -> {
                    test.assertFalse(second.running(), "The second router has stopped too");
                    test.assertFalse(lit(test, pcPos), "The PC goes dark as soon as its last router stops");
                })
                .thenSucceed();
    }

    /**
     * On a LAN whose router is stopped, ping to the subnet's broadcast address tells that it is no host before it
     * tells of the power: a typing mistake stays one whether or not the power comes back.
     */
    public static void invalidHostFirst(GameTestHelper test) {
        var routerPos = new BlockPos(0, 1, 0);
        test.setBlock(routerPos, ModBlocks.ROUTER.get());
        test.setBlock(new BlockPos(1, 1, 0), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(2, 1, 0), ModBlocks.TERMINAL.get());
        var router = test.getBlockEntity(routerPos, RouterBlockEntity.class);
        var terminal = test.getBlockEntity(new BlockPos(2, 1, 0), TerminalBlockEntity.class);
        var player = GameTestPlayers.player(test);
        player.setPos(test.absolutePos(new BlockPos(1, 1, 1)).getCenter());
        router.configure(player, Direction.EAST, "192.168.1.1/24");
        terminal.open(player, Direction.WEST);
        new ConfigAction(player.containerMenu.containerId, Direction.WEST, "set", "192.168.1.2", 0).apply(player);
        test.assertTrue(terminal.address(Direction.WEST).equals(Ipv4Address.parse("192.168.1.2")), "The terminal is 192.168.1.2/24");
        test.assertFalse(router.running(), "The router has no power");
        var broadcast = terminal.ping(player, Direction.WEST, Ipv4Address.parse("192.168.1.255").orElseThrow());
        test.assertTrue("invalid_host".equals(broadcast.error()), "Ping to the broadcast address is refused as no host: " + broadcast.error());
        var network = terminal.ping(player, Direction.WEST, Ipv4Address.parse("192.168.1.0").orElseThrow());
        test.assertTrue("invalid_host".equals(network.error()), "So is the network address");
        var host = terminal.ping(player, Direction.WEST, Ipv4Address.parse("192.168.1.10").orElseThrow());
        test.assertTrue("router_stopped".equals(host.error()), "A real host address is told the router is stopped");
        test.succeed();
    }

    /**
     * A PC saved lit keeps its lamp for a while after loading, until its routers have spoken. A stopped router it
     * never heard from does not put it out; the last router it knew stopping does, at once.
     */
    public static void loadedLit(GameTestHelper test) {
        var pcPos = new BlockPos(2, 1, 2);
        test.setBlock(pcPos, ModBlocks.PC.get().defaultBlockState().setValue(NetworkDeviceBlock.LIT, true));
        var pc = test.getBlockEntity(pcPos, com.asagistudio.caac.block.computer.pc.PcBlockEntity.class);
        var running = test.absolutePos(new BlockPos(0, 1, 2));
        var stopped = test.absolutePos(new BlockPos(4, 1, 2));
        test.startSequence()
                .thenExecuteAfter(1, () -> {
                    test.assertTrue(lit(test, pcPos), "Just loaded, the PC shows what was saved");
                    pc.powerNotice(stopped, false);
                    test.assertTrue(lit(test, pcPos), "A stopped router it never heard from does not put it out");
                    pc.powerNotice(running, true);
                    pc.powerNotice(stopped, false);
                    test.assertTrue(lit(test, pcPos), "Nor after a running router has spoken");
                    pc.powerNotice(running, false);
                    test.assertFalse(lit(test, pcPos), "The last router it knew stopping puts it out at once");
                })
                .thenSucceed();
    }

    /**
     * A router may speak before a just-loaded PC has ticked even once (a block entity waits for its chunk's entities to
     * load): a stopped router it never heard from still does not put out the lamp the save shows.
     */
    public static void loadedLitBeforeFirstTick(GameTestHelper test) {
        var pcPos = new BlockPos(2, 1, 2);
        test.setBlock(pcPos, ModBlocks.PC.get().defaultBlockState().setValue(NetworkDeviceBlock.LIT, true));
        var pc = test.getBlockEntity(pcPos, com.asagistudio.caac.block.computer.pc.PcBlockEntity.class);
        pc.powerNotice(test.absolutePos(new BlockPos(4, 1, 2)), false);
        test.assertTrue(lit(test, pcPos), "Not yet ticked, the PC still shows what was saved");
        test.succeed();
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
