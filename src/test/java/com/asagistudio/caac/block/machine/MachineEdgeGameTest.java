package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.TestPower;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity;
import com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity;
import com.asagistudio.caac.block.machine.press.PressBlockEntity;
import com.asagistudio.caac.block.transport.TransportBench;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.MachineMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** The machines at their edges: power cut mid-piece, power drawn as work starts and stops, full slots, pipes, tabs, swaps. */
public final class MachineEdgeGameTest {
    private MachineEdgeGameTest() {}

    /** A cable cut just before a piece is done: the lamp still glows for a moment, but the piece is not finished. */
    public static void cutCableFinishesNothing(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        var layout = crusher.layout();
        crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_IRON));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.core().working(), "The crusher works"))
                .thenExecute(() -> {
                    test.setBlock(new BlockPos(1, 1, TransportBench.CABLE_Z), Blocks.AIR);
                    crusher.core().load(0, CrusherBlockEntity.DURATION - 3, 0);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    test.assertTrue(crusher.getItem(layout.output(0, 0)).isEmpty(), "No dust without power: " + crusher.getItem(layout.output(0, 0)));
                    test.assertTrue(crusher.input(0, 0).is(Items.RAW_IRON), "The raw iron stays");
                })
                .thenSucceed();
    }

    /** The router draws what the machine uses now: its working power from the start of a piece, its idle power after. */
    public static void routerDrawsTheLiveRate(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        int[] idle = new int[1];
        // The crusher's lamp comes on at the next look at its LAN's power, which falls on a tick set by where it stands:
        // wait for it rather than for a set number of ticks, or the test fails where the structure lands elsewhere.
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.powered(), "The crusher is powered"))
                .thenIdle(1)
                .thenExecute(() -> {
                    idle[0] = bench.router.totalUse();
                    crusher.setItem(crusher.layout().input(0, 0), new ItemStack(Items.RAW_COPPER));
                })
                .thenIdle(2)
                .thenExecute(() -> test.assertTrue(bench.router.totalUse() == idle[0] - MachineBlockEntity.IDLE_USE + CrusherBlockEntity.USE,
                        "Working at once: " + bench.router.totalUse() + " from " + idle[0]))
                .thenWaitUntil(() -> test.assertTrue(crusher.getItem(crusher.layout().output(0, 0)).is(ModItems.COPPER_DUST.get()), "Done"))
                .thenIdle(2)
                .thenExecute(() -> test.assertTrue(bench.router.totalUse() == idle[0], "Idle at once: " + bench.router.totalUse()))
                .thenSucceed();
    }

    /** Defective chips stack on the defective chips already there, leaving the other result slot for good chips. */
    public static void resultsStackFirst(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        exposure.setRoll(() -> 0.99);
        exposure.setItem(layout.tool(0), new ItemStack(ModItems.LOGIC_MASK.get()));
        exposure.setItem(layout.output(0, 1), new ItemStack(ModItems.DEFECTIVE_CHIP.get()));
        exposure.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get(), 2));
        exposure.setItem(layout.input(0, 1), new ItemStack(Items.GOLD_NUGGET, 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(exposure.input(0, 0).isEmpty(), "Both wafers are exposed"))
                .thenExecute(() -> {
                    test.assertTrue(exposure.getItem(layout.output(0, 0)).isEmpty(), "The first slot stays free: " + exposure.getItem(layout.output(0, 0)));
                    test.assertTrue(exposure.getItem(layout.output(0, 1)).getCount() == 5, "All five defects in one stack: " + exposure.getItem(layout.output(0, 1)));
                })
                .thenSucceed();
    }

    /** A pipe that names no face sees what a pipe on a face sees: materials in, results out, the mold never. */
    public static void unsidedPipesKeepOffTools(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var press = MachineGameTest.machine(bench, ModBlocks.PRESS.get(), PressBlockEntity.class, 1, "192.168.1.40");
        var layout = press.layout();
        press.setItem(layout.tool(0), new ItemStack(ModItems.PLATE_MOLD.get()));
        press.setItem(layout.input(0, 0), new ItemStack(Items.IRON_INGOT, 3));
        press.setItem(layout.output(0, 0), new ItemStack(ModItems.IRON_PLATE.get(), 2));
        var handler = test.getLevel().getCapability(Capabilities.Item.BLOCK, press.getBlockPos(), null);
        test.assertTrue(handler != null && handler.size() == layout.size() - layout.ports(), "No mold slots: " + (handler == null ? "none" : handler.size()));
        int taken = 0;
        try (var tx = Transaction.openRoot()) {
            for (int i = 0; i < handler.size(); i++) {
                var resource = handler.getResource(i);
                if (resource.isEmpty()) continue;
                int got = handler.extract(i, resource, 64, tx);
                test.assertTrue(got == 0 || resource.is(ModItems.IRON_PLATE.get()), "Only results come out: " + resource);
                taken += got;
            }
        }
        test.assertTrue(taken == 2, "The two plates come out: " + taken);
        test.succeed();
    }

    /** On the exposure machine's screen, a shift-click goes to the port its tab shows, not the first free one. */
    public static void shiftClickGoesToTheShownPort(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var player = bench.player;
        player.setPos(exposure.getBlockPos().getCenter());
        exposure.open(player, Direction.SOUTH);
        var menu = (MachineMenu) player.containerMenu;
        test.assertTrue(menu.clickMenuButton(player, 2), "The tab shows port 2");
        WireLineAcceptance.shiftClick(player, new ItemStack(ModItems.IO_MASK.get()));
        test.assertTrue(exposure.tool(2).is(ModItems.IO_MASK.get()) && exposure.tool(0).isEmpty(), "The mask goes to port 2");
        WireLineAcceptance.shiftClick(player, new ItemStack(ModItems.LOGIC_MASK.get()));
        test.assertTrue(exposure.tool(0).isEmpty() && player.getInventory().getItem(9).is(ModItems.LOGIC_MASK.get()),
                "Port 2 is full: the logic mask stays with the player rather than going to a hidden port");
        WireLineAcceptance.shiftClick(player, new ItemStack(ModItems.SILICON_WAFER.get()));
        test.assertTrue(exposure.input(2, 0).is(ModItems.SILICON_WAFER.get()), "The wafer goes to port 2");
        test.succeed();
    }

    /** Swapping the material mid-piece in one click starts the new one from nothing. */
    public static void swappedMaterialStartsAgain(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        var layout = crusher.layout();
        crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_IRON));
        int[] swappedAt = new int[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.core().progress(0) >= 500, "Half way"))
                .thenExecute(() -> crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_COPPER)))
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(crusher.core().progress(0) < 50, "The copper starts from nothing: " + crusher.core().progress(0)))
                .thenWaitUntil(() -> test.assertTrue(crusher.getItem(layout.output(0, 0)).is(ModItems.COPPER_DUST.get()), "Copper dust in the end"))
                .thenExecute(() -> test.assertTrue(crusher.getItem(layout.output(0, 0)).getCount() == 2, "Two dust, from the copper only"))
                .thenSucceed();
    }
}
