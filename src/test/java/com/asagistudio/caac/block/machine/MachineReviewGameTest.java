package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.TestPower;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity;
import com.asagistudio.caac.block.machine.crystallizer.CrystallizerBlockEntity;
import com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity;
import com.asagistudio.caac.block.transport.TransportBench;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.MachineMenu;
import com.asagistudio.caac.network.naming.Destination;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * The machines at the edges the second review found: the cable beside a machine taken away, exposure yields that
 * fit one by one, a refused result that does not hold back the others, double-clicks on a tabbed screen, and a piece
 * saved and loaded; then from the third: shift-double-clicks on hidden ports, a swap saved at once, and an unplugged
 * machine beginning nothing; from the fourth, a drag into a hidden port;
 * from the fifth, leftover silicon that keeps no chip out; from the sixth, tools that do not combine, a blocked
 * chip that lets a wafer grow, and a wafer under way that keeps its progress when a chip comes in or it is saved; from the seventh, a
 * stack shrunk in place.
 */
public final class MachineReviewGameTest {
    private MachineReviewGameTest() {}

    /** The cable beside a working machine is taken away: the piece is dropped at once, before the lamp goes out. */
    public static void cableGoneDropsThePiece(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        crusher.setItem(crusher.layout().input(0, 0), new ItemStack(Items.RAW_IRON));
        var cable = new BlockPos(1, 1, TransportBench.CABLE_Z);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.core().progress(0) >= 300, "The crusher is under way"))
                .thenExecute(() -> test.setBlock(cable, Blocks.AIR))
                .thenIdle(1)
                .thenExecute(() -> {
                    test.assertTrue(!crusher.core().working() && crusher.core().progress(0) == 0, "The piece is dropped: " + crusher.core().progress(0));
                    test.setBlock(cable, ModBlocks.CABLE.get());
                })
                .thenIdle(3)
                .thenExecute(() -> test.assertTrue(crusher.core().progress(0) < 100,
                        "Back on the cable before the lamp went out, it starts again from nothing: " + crusher.core().progress(0)))
                .thenSucceed();
    }

    /** 63 defective chips in one result slot, the other empty: every yield of two chips fits, so the wafer is exposed. */
    public static void exposureFitsEachYield(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        exposure.setItem(layout.tool(0), new ItemStack(ModItems.LOGIC_MASK.get()));
        exposure.setItem(layout.output(0, 0), new ItemStack(ModItems.DEFECTIVE_CHIP.get(), 63));
        exposure.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get()));
        exposure.setItem(layout.input(0, 1), new ItemStack(Items.GOLD_NUGGET));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(exposure.core().working(), "The wafer is exposed"))
                .thenSucceed();
    }

    /** A good chip first and a defective chip second; the crystallizer takes only the defective one, and gets it. */
    public static void refusedResultHoldsNothingBack(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 2, "192.168.1.43");
        var layout = exposure.layout();
        exposure.setItem(layout.output(0, 0), new ItemStack(ModItems.LOGIC_CHIP.get()));
        exposure.setItem(layout.output(0, 1), new ItemStack(ModItems.DEFECTIVE_CHIP.get()));
        exposure.setTarget(bench.player, 0, Destination.parse("192.168.1.43").destination(), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crystallizer.input(0, 1).is(ModItems.DEFECTIVE_CHIP.get()), "The defective chip goes on"))
                .thenExecute(() -> test.assertTrue(exposure.getItem(layout.output(0, 0)).is(ModItems.LOGIC_CHIP.get()), "The good chip stays"))
                .thenSucceed();
    }

    /** A double-click with wafers in hand on port 0's tab gathers port 0's wafers, not the hidden ports'. */
    public static void doubleClickKeepsToTheShownPort(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        exposure.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get(), 3));
        exposure.setItem(layout.input(2, 0), new ItemStack(ModItems.SILICON_WAFER.get(), 5));
        var player = bench.player;
        player.setPos(exposure.getBlockPos().getCenter());
        exposure.open(player, Direction.SOUTH);
        var menu = (MachineMenu) player.containerMenu;
        menu.setCarried(new ItemStack(ModItems.SILICON_WAFER.get()));
        int empty = -1;
        for (int i = 0; i < menu.slots.size() && empty < 0; i++) {
            var slot = menu.slots.get(i);
            if (slot.container == player.getInventory() && !slot.hasItem()) empty = i;
        }
        menu.clicked(empty, 0, ContainerInput.PICKUP_ALL, player);
        test.assertTrue(menu.getCarried().getCount() == 4, "The wafer in hand and port 0's three: " + menu.getCarried().getCount());
        test.assertTrue(exposure.input(2, 0).getCount() == 5, "Port 2 keeps its five: " + exposure.input(2, 0));
        test.succeed();
    }

    /** A piece saved half way and loaded into a new machine: swapping its material then still starts again from nothing. */
    public static void loadedPieceKnowsItsMaterial(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        var layout = crusher.layout();
        crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_IRON));
        var registries = test.getLevel().registryAccess();
        var pos = new BlockPos(1, 1, 1);
        CrusherBlockEntity[] loaded = new CrusherBlockEntity[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.core().progress(0) >= 500, "Half way"))
                .thenExecute(() -> {
                    var tag = crusher.saveWithFullMetadata(registries);
                    var state = crusher.getBlockState();
                    crusher.clearContent();
                    test.setBlock(pos, Blocks.AIR);
                    test.setBlock(pos, state);
                    loaded[0] = test.getBlockEntity(pos, CrusherBlockEntity.class);
                    loaded[0].loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                            net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
                    test.assertTrue(loaded[0].core().progress(0) >= 500, "The load keeps the progress: " + loaded[0].core().progress(0));
                    loaded[0].setItem(layout.input(0, 0), new ItemStack(Items.RAW_COPPER));
                })
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(loaded[0].core().progress(0) < 50, "The copper starts from nothing: " + loaded[0].core().progress(0)))
                .thenSucceed();
    }

    /** Shift-double-click on a tabbed screen: a hidden port's slot gives nothing up, though the server sees it. */
    public static void quickMoveKeepsOffHiddenPorts(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        exposure.setItem(layout.input(2, 0), new ItemStack(ModItems.SILICON_WAFER.get(), 5));
        var player = bench.player;
        player.setPos(exposure.getBlockPos().getCenter());
        exposure.open(player, Direction.SOUTH);
        var menu = (MachineMenu) player.containerMenu;
        int hidden = -1;
        for (int i = 0; i < menu.slots.size() && hidden < 0; i++) if (menu.slots.get(i).getContainerSlot() == layout.input(2, 0) && menu.slots.get(i).container == exposure) hidden = i;
        menu.clicked(hidden, 0, ContainerInput.QUICK_MOVE, player);
        test.assertTrue(exposure.input(2, 0).getCount() == 5, "Port 2 is hidden behind port 0's tab: it keeps its five: " + exposure.input(2, 0));
        test.succeed();
    }

    /** Iron swapped for copper and saved in the same tick: loaded, the copper starts from nothing. */
    public static void swapSavedAtOnceStartsAgain(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        var layout = crusher.layout();
        crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_IRON));
        var registries = test.getLevel().registryAccess();
        var pos = new BlockPos(1, 1, 1);
        CrusherBlockEntity[] loaded = new CrusherBlockEntity[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.core().progress(0) >= 500, "Half way"))
                .thenExecute(() -> {
                    crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_COPPER));
                    var tag = crusher.saveWithFullMetadata(registries);
                    var state = crusher.getBlockState();
                    crusher.clearContent();
                    test.setBlock(pos, Blocks.AIR);
                    test.setBlock(pos, state);
                    loaded[0] = test.getBlockEntity(pos, CrusherBlockEntity.class);
                    loaded[0].loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                            net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
                })
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(loaded[0].core().progress(0) < 50, "The copper starts from nothing: " + loaded[0].core().progress(0)))
                .thenSucceed();
    }

    /** Unplugged while its lamp still glows, a machine begins nothing either: two ticks in a row, no piece in work. */
    public static void unpluggedBeginsNothing(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = MachineGameTest.machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        crusher.setItem(crusher.layout().input(0, 0), new ItemStack(Items.RAW_IRON));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.core().working(), "The crusher works"))
                .thenExecute(() -> test.setBlock(new BlockPos(1, 1, TransportBench.CABLE_Z), Blocks.AIR))
                .thenIdle(2)
                .thenExecute(() -> test.assertTrue(crusher.powered() && !crusher.core().working(), "The lamp still glows, nothing in work"))
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(!crusher.core().working(), "Nor a tick later"))
                .thenSucceed();
    }

    /** A drag begun on port 2's tab and let go on port 0's: port 2's slots, hidden now, take nothing. */
    public static void hiddenPortTakesNoDrag(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        exposure.setItem(layout.tool(2), new ItemStack(ModItems.IO_MASK.get()));
        var player = bench.player;
        player.setPos(exposure.getBlockPos().getCenter());
        exposure.open(player, Direction.SOUTH);
        var menu = (MachineMenu) player.containerMenu;
        net.minecraft.world.inventory.Slot wafer = null;
        for (var slot : menu.slots) if (slot.container == exposure && slot.getContainerSlot() == layout.input(2, 0)) wafer = slot;
        var stack = new ItemStack(ModItems.SILICON_WAFER.get());
        test.assertTrue(menu.clickMenuButton(player, 2) && wafer.mayPlace(stack), "Shown, port 2 takes a wafer");
        test.assertTrue(menu.clickMenuButton(player, 0) && !wafer.mayPlace(stack), "Hidden, it takes none");
        test.succeed();
    }

    /** One silicon left short of a wafer: a defective chip sent back still goes in, and melts into silicon. */
    public static void leftoverSiliconTakesChips(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 1, "192.168.1.43");
        var layout = crystallizer.layout();
        crystallizer.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON.get()));
        var receiver = crystallizer.dataReceiver(0).orElseThrow();
        var chip = new ItemStack(ModItems.DEFECTIVE_CHIP.get());
        test.assertTrue(receiver.hasRoom(chip), "The chip has a slot of its own");
        receiver.receive(chip);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(MachineGameTest.count(crystallizer, ModItems.SILICON.get()) == 3, "The chip melts into two silicon"))
                .thenExecute(() -> test.assertTrue(crystallizer.input(0, 0).getCount() == 1, "The leftover silicon waits for more"))
                .thenSucceed();
    }

    /** Two worn hammers in the grid make no repaired hammer: the grid would hand both back, three for two. */
    public static void toolsDoNotCombine(GameTestHelper test) {
        var worn = new ItemStack(ModItems.FORGE_HAMMER.get());
        worn.setDamageValue(10);
        var input = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(worn, worn.copy()));
        test.assertFalse(net.minecraft.world.item.crafting.RepairItemRecipe.INSTANCE.matches(input, test.getLevel()), "Hammers do not combine");
        var cutters = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(
                damaged(ModItems.WIRE_CUTTER.get()), damaged(ModItems.WIRE_CUTTER.get())));
        test.assertFalse(net.minecraft.world.item.crafting.RepairItemRecipe.INSTANCE.matches(cutters, test.getLevel()), "Wire cutters do not combine");
        test.succeed();
    }
    private static ItemStack damaged(net.minecraft.world.item.Item item) {
        var stack = new ItemStack(item);
        stack.setDamageValue(10);
        return stack;
    }

    /** No room for a chip's silicon, room for a wafer: the crystallizer grows the wafer rather than stand idle. */
    public static void blockedChipLetsWaferGrow(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 1, "192.168.1.43");
        var layout = crystallizer.layout();
        crystallizer.setItem(layout.output(0, 0), new ItemStack(ModItems.SILICON.get(), 64));
        crystallizer.setItem(layout.output(0, 1), new ItemStack(ModItems.SILICON_WAFER.get(), 10));
        crystallizer.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON.get(), 4));
        crystallizer.setItem(layout.input(0, 1), new ItemStack(ModItems.DEFECTIVE_CHIP.get()));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crystallizer.getItem(layout.output(0, 1)).getCount() == 11, "The wafer grows"))
                .thenExecute(() -> test.assertTrue(crystallizer.input(0, 1).is(ModItems.DEFECTIVE_CHIP.get()), "The chip waits for room"))
                .thenSucceed();
    }

    /** A wafer under way: a chip a pipe only tries to put in, and one sent over the network, leave its progress be. */
    public static void chipBesideWaferKeepsProgress(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 1, "192.168.1.43");
        var layout = crystallizer.layout();
        crystallizer.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON.get(), 4));
        int[] before = new int[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crystallizer.core().progress(0) >= 100, "The wafer is under way"))
                .thenExecute(() -> {
                    before[0] = crystallizer.core().progress(0);
                    var pipe = test.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK, crystallizer.getBlockPos(), net.minecraft.core.Direction.UP);
                    try (var tx = net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()) {
                        int put = 0;
                        for (int i = 0; i < pipe.size() && put == 0; i++)
                            put = pipe.insert(i, net.neoforged.neoforge.transfer.item.ItemResource.of(ModItems.DEFECTIVE_CHIP.get()), 1, tx);
                        test.assertTrue(put == 1, "The pipe could put the chip in");
                    }
                    test.assertTrue(crystallizer.core().progress(0) >= before[0], "A trial put leaves the progress: " + crystallizer.core().progress(0));
                    crystallizer.dataReceiver(0).orElseThrow().receive(new ItemStack(ModItems.DEFECTIVE_CHIP.get()));
                    test.assertTrue(crystallizer.core().progress(0) >= before[0], "A chip sent in leaves it too: " + crystallizer.core().progress(0));
                })
                .thenWaitUntil(() -> test.assertTrue(crystallizer.getItem(layout.output(0, 0)).is(ModItems.SILICON_WAFER.get()), "The wafer is finished first"))
                .thenSucceed();
    }

    /** A wafer saved half way with a chip beside it: loaded, the wafer goes on and the chip does not take its progress. */
    public static void savedWaferStaysAWafer(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var crystallizer = MachineGameTest.machine(bench, ModBlocks.CRYSTALLIZER.get(), CrystallizerBlockEntity.class, 1, "192.168.1.43");
        var layout = crystallizer.layout();
        crystallizer.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON.get(), 4));
        var registries = test.getLevel().registryAccess();
        var pos = new BlockPos(1, 1, 1);
        CrystallizerBlockEntity[] loaded = new CrystallizerBlockEntity[1];
        int[] before = new int[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crystallizer.core().progress(0) >= 300, "The wafer is under way"))
                .thenExecute(() -> {
                    crystallizer.dataReceiver(0).orElseThrow().receive(new ItemStack(ModItems.DEFECTIVE_CHIP.get()));
                    before[0] = crystallizer.core().progress(0);
                    var tag = crystallizer.saveWithFullMetadata(registries);
                    var state = crystallizer.getBlockState();
                    crystallizer.clearContent();
                    test.setBlock(pos, Blocks.AIR);
                    test.setBlock(pos, state);
                    loaded[0] = test.getBlockEntity(pos, CrystallizerBlockEntity.class);
                    loaded[0].loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                            net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
                })
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(loaded[0].core().progress(0) >= before[0], "The progress goes on: " + loaded[0].core().progress(0)))
                .thenWaitUntil(() -> test.assertTrue(!loaded[0].getItem(layout.output(0, 0)).isEmpty(), "A piece is finished"))
                .thenExecute(() -> {
                    test.assertTrue(loaded[0].getItem(layout.output(0, 0)).is(ModItems.SILICON_WAFER.get()), "It is the wafer: " + loaded[0].getItem(layout.output(0, 0)));
                    test.assertTrue(loaded[0].input(0, 1).is(ModItems.DEFECTIVE_CHIP.get()) || loaded[0].core().working(), "The chip is melted after");
                })
                .thenSucceed();
    }

    /**
     * One of the two wires an I/O exposure takes is shift-clicked out (the stack shrinks in place, and the machine is
     * only told it changed); topped up again in the same tick, the exposure still starts again from nothing.
     */
    public static void shrunkInPlaceStartsAgain(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        TestPower.keepCharged(test, bench.router);
        var exposure = MachineGameTest.machine(bench, ModBlocks.EXPOSURE.get(), ExposureBlockEntity.class, 1, "192.168.1.42");
        var layout = exposure.layout();
        exposure.setItem(layout.tool(0), new ItemStack(ModItems.IO_MASK.get()));
        exposure.setItem(layout.input(0, 0), new ItemStack(ModItems.SILICON_WAFER.get()));
        exposure.setItem(layout.input(0, 1), new ItemStack(ModItems.COPPER_WIRE.get(), 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(exposure.core().progress(0) >= 300, "The exposure is under way"))
                .thenExecute(() -> {
                    exposure.input(0, 1).shrink(1);
                    exposure.setChanged();
                    exposure.input(0, 1).grow(1);
                })
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(exposure.core().progress(0) < 50, "It starts again: " + exposure.core().progress(0)))
                .thenSucceed();
    }
}
