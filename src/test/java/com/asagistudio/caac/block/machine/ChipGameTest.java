package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.crystallizer.CrystallizerBlockEntity;
import com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity;
import com.asagistudio.caac.block.transport.TransportBench;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.FilterMode;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

/** Integration tests of the chip machines: the crystallizer, the exposure machine, and sorting what they make. */
public final class ChipGameTest {
    private ChipGameTest() {}

    /** A port takes a wafer and its mask's additive only: no mask, no wafer; the wrong additive stays out. */
    public static void exposureTakesWhatItsMaskAsks(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        test.assertFalse(exposure.canPlaceItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get())), "No mask: no wafer");
        test.assertTrue(exposure.canPlaceItem(layout.tool(0), new ItemStack(ModItems.LOGIC_MASK.get())), "A mask goes in a mask slot");
        test.assertFalse(exposure.canPlaceItem(layout.tool(0), new ItemStack(ModItems.SILICON_WAFER.get())), "A wafer is no mask");
        exposure.setItem(layout.tool(0), new ItemStack(ModItems.LOGIC_MASK.get()));
        exposure.setItem(layout.tool(1), new ItemStack(ModItems.MEMORY_MASK.get()));
        exposure.setItem(layout.tool(2), new ItemStack(ModItems.IO_MASK.get()));
        test.assertTrue(exposure.canPlaceItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get())), "The logic port takes a wafer");
        test.assertTrue(exposure.canPlaceItem(layout.input(0, 1), new ItemStack(Items.GOLD_NUGGET)), "Logic takes gold nuggets");
        test.assertFalse(exposure.canPlaceItem(layout.input(0, 1), new ItemStack(Items.LAPIS_LAZULI)), "Logic takes no lapis");
        test.assertTrue(exposure.canPlaceItem(layout.input(1, 1), new ItemStack(Items.LAPIS_LAZULI)), "Memory takes lapis");
        test.assertTrue(exposure.canPlaceItem(layout.input(2, 1), new ItemStack(ModItems.COPPER_WIRE.get())), "I/O takes copper wire");
        test.assertTrue(exposure.materialSlot(2, new ItemStack(ModItems.SILICON_WAFER.get())) == layout.input(2, 0), "A wafer sent to port 2 goes to its wafer slot");
        test.assertTrue(exposure.materialSlot(2, new ItemStack(Items.GOLD_NUGGET)) < 0, "Gold sent to the I/O port is refused");
        test.assertTrue(exposure.hint(new ItemStack(ModItems.IO_MASK.get())).orElseThrow().getString().contains("2"), "The screen says I/O takes two wire");
        // One wire is not enough for an I/O chip: the wafer waits.
        exposure.setItem(layout.input(2, 0), new ItemStack(ModItems.SILICON_WAFER.get()));
        exposure.setItem(layout.input(2, 1), new ItemStack(ModItems.COPPER_WIRE.get(), 1));
        test.assertFalse(exposure.ready(2), "One wire is not enough");
        exposure.setItem(layout.input(2, 1), new ItemStack(ModItems.COPPER_WIRE.get(), 2));
        test.assertTrue(exposure.ready(2), "Two wire are");
        test.succeed();
    }

    /** Four silicon grow into a wafer; three wait. Nether quartz smelts into silicon. */
    public static void crystallizerGrowsWafers(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        com.asagistudio.caac.TestPower.keepCharged(test, bench.router);
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 1, "192.168.1.43");
        var layout = crystallizer.layout();
        crystallizer.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON.get(), 3));
        test.assertFalse(crystallizer.ready(0), "Three silicon are not a wafer");
        test.assertFalse(crystallizer.canPlaceItem(layout.input(0, 0), new ItemStack(Items.QUARTZ)), "Quartz is no silicon yet");
        crystallizer.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON.get(), 5));
        test.setBlock(new BlockPos(3, 1, 4), Blocks.FURNACE);
        var furnace = test.getBlockEntity(new BlockPos(3, 1, 4), FurnaceBlockEntity.class);
        furnace.setItem(0, new ItemStack(Items.QUARTZ));
        furnace.setItem(1, new ItemStack(Items.COAL));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(furnace.getItem(2).is(ModItems.SILICON.get()), "Quartz smelts into silicon"))
                .thenWaitUntil(() -> test.assertTrue(crystallizer.getItem(layout.output(0, 0)).is(ModItems.SILICON_WAFER.get()), "Four silicon make a wafer"))
                .thenExecute(() -> {
                    test.assertTrue(crystallizer.getItem(layout.input(0, 0)).getCount() == 1, "One silicon is left");
                })
                // The tick that finished the wafer drew the working rate; the next draws the idle rate.
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(crystallizer.powerUse() == MachineBlockEntity.IDLE_USE, "Nothing more to grow"))
                .thenSucceed();
    }

    /**
     * A wafer through the logic mask makes one good chip and one defective (the rolls are set). Both go to a Simple
     * Storage; a Data Transporter there sends only defective chips back to the crystallizer, which melts one into two
     * silicon. The good chip stays.
     */
    public static void sortDefectsBack(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        // Machines working for over a minute would drain the router's battery.
        com.asagistudio.caac.TestPower.keepCharged(test, bench.router);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 2, "192.168.1.43");
        var pc = bench.pc(3, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()));
        var layout = exposure.layout();
        exposure.setItem(layout.tool(0), new ItemStack(ModItems.LOGIC_MASK.get()));
        exposure.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get()));
        exposure.setItem(layout.input(0, 1), new ItemStack(Items.GOLD_NUGGET));
        double[] rolls = {0.1, 0.9};
        int[] next = {0};
        exposure.setRoll(() -> rolls[next[0]++ % rolls.length]);
        exposure.setTarget(bench.player, 0, Destination.parse("192.168.1.10").destination(), 0);
        var transporter = pc.transporter(1);
        transporter.setFrom(Endpoint.of(TransportBench.ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(TransportBench.ip("192.168.1.43"), 0));
        transporter.filter().setItem(0, new ItemStack(ModItems.DEFECTIVE_CHIP.get()));
        transporter.setFilterMode(FilterMode.LISTED);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(MachineGameTest.count(pc.storage(0), ModItems.LOGIC_CHIP.get()) == 1, "The good chip reaches the storage"))
                .thenWaitUntil(() -> test.assertTrue(crystallizer.getItem(crystallizer.layout().output(0, 0)).is(ModItems.SILICON.get())
                        && crystallizer.getItem(crystallizer.layout().output(0, 0)).getCount() == 2, "The defective chip melts into two silicon"))
                .thenExecute(() -> {
                    test.assertTrue(MachineGameTest.count(pc.storage(0), ModItems.DEFECTIVE_CHIP.get()) == 0, "No defective chip is left in the storage");
                    test.assertTrue(MachineGameTest.count(pc.storage(0), ModItems.LOGIC_CHIP.get()) == 1, "The good chip stays");
                    test.assertTrue(exposure.input(0, 0).isEmpty() && exposure.input(0, 1).isEmpty(), "The wafer and the nugget are used");
                })
                .thenSucceed();
    }
}
