package com.asagistudio.caac.block.machine;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity;
import com.asagistudio.caac.block.machine.press.PressBlockEntity;
import com.asagistudio.caac.block.transport.TransportBench;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

/** Integration tests of the Simple FA machines on a powered LAN: what they take, what they make, and where it goes. */
public final class MachineGameTest {
    private MachineGameTest() {}

    /** A machine north of the bench's cable at {@code x}, with {@code ip}. */
    static <T extends MachineBlockEntity> T machine(TransportBench bench, net.minecraft.world.level.block.Block block, Class<T> type, int x, String ip) {
        var pos = new BlockPos(x, 1, 1);
        bench.test.setBlock(pos, block);
        var machine = bench.test.getBlockEntity(pos, type);
        if (ip != null) machine.assign(bench.player, Direction.SOUTH, Optional.of(ip(ip)));
        return machine;
    }
    static int count(net.minecraft.world.Container container, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).is(item)) count += container.getItem(i).getCount();
        return count;
    }

    /** The press takes only what its port's mold presses; a port without a mold takes nothing. Pipes never reach the molds. */
    public static void pressTakesWhatItsMoldPresses(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var press = machine(bench, ModBlocks.PRESS.get(), PressBlockEntity.class, 1, "192.168.1.40");
        var layout = press.layout();
        test.assertTrue(press.canPlaceItem(layout.tool(0), new ItemStack(ModItems.PLATE_MOLD.get())), "A mold goes in a mold slot");
        test.assertFalse(press.canPlaceItem(layout.tool(0), new ItemStack(Items.IRON_INGOT)), "An ingot is no mold");
        test.assertFalse(press.canPlaceItem(layout.input(0, 0), new ItemStack(Items.IRON_INGOT)), "No mold: the port takes nothing");
        press.setItem(layout.tool(0), new ItemStack(ModItems.PLATE_MOLD.get()));
        press.setItem(layout.tool(1), new ItemStack(ModItems.WIRE_MOLD.get()));
        test.assertTrue(press.canPlaceItem(layout.input(0, 0), new ItemStack(Items.IRON_INGOT)), "The plate mold takes iron");
        test.assertTrue(press.canPlaceItem(layout.input(0, 0), new ItemStack(Items.COPPER_INGOT)), "The plate mold takes copper");
        test.assertFalse(press.canPlaceItem(layout.input(0, 0), new ItemStack(ModItems.COPPER_PLATE.get())), "The plate mold takes no plate");
        test.assertTrue(press.canPlaceItem(layout.input(1, 0), new ItemStack(ModItems.COPPER_PLATE.get())), "The wire mold takes a copper plate");
        test.assertFalse(press.canPlaceItem(layout.input(1, 0), new ItemStack(ModItems.IRON_PLATE.get())), "The wire mold takes no iron plate");
        test.assertFalse(press.canPlaceItem(layout.output(0, 0), new ItemStack(ModItems.IRON_PLATE.get())), "Nothing is put in a result slot");
        for (int slot : press.getSlotsForFace(Direction.UP))
            test.assertTrue(layout.kindOf(slot) != 0, "Pipes do not see the mold slot " + slot);
        test.assertTrue(PressBlockEntity.pressed(new ItemStack(ModItems.WIRE_MOLD.get()), new ItemStack(ModItems.COPPER_PLATE.get())).getCount() == 3,
                "A copper plate makes three wire");
        test.succeed();
    }

    /**
     * An importer on a chest sends ingots to the press's port 0 (plate mold); the press sends the plates on to a Simple
     * Storage. Copper plates sent to the same port stay in the chest: the plate mold does not take them.
     */
    public static void pressLine(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(2, false, "192.168.1.10", new ItemStack(ModItems.CARD.get()));
        var press = machine(bench, ModBlocks.PRESS.get(), PressBlockEntity.class, 1, "192.168.1.40");
        press.setItem(press.layout().tool(0), new ItemStack(ModItems.PLATE_MOLD.get()));
        press.setTarget(bench.player, 0, com.asagistudio.caac.network.naming.Destination.parse("192.168.1.10").destination(), 0);
        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 2));
        importer.setTarget(bench.player, ip("192.168.1.40"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(pc.storage(0), ModItems.IRON_PLATE.get()) == 2, "Two plates reach the storage"))
                .thenWaitUntil(() -> test.assertTrue(press.status(0) == TransferStatus.IDLE, "Nothing left to send: " + press.status(0)))
                .thenExecute(() -> {
                    test.assertTrue(chest.isEmpty(), "Both ingots left the chest");
                    chest.setItem(0, new ItemStack(ModItems.COPPER_PLATE.get(), 1));
                })
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL, "The plate mold refuses a plate: " + importer.status()))
                .thenExecute(() -> test.assertTrue(count(chest, ModItems.COPPER_PLATE.get()) == 1, "The plate stays in the chest"))
                .thenSucceed();
    }

    /** A crusher with no destination keeps its dust for pipes; raw iron makes two dust; and the dust smelts into an ingot. */
    public static void crusherKeepsDustForPipes(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var crusher = machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        var layout = crusher.layout();
        test.assertFalse(crusher.canPlaceItem(layout.input(0, 0), new ItemStack(Items.IRON_INGOT)), "An ingot does not crush");
        test.assertTrue(CrusherBlockEntity.crushed(new ItemStack(Items.GOLD_ORE)).is(ModItems.GOLD_DUST.get()), "Gold ore crushes into gold dust");
        crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_IRON, 1));
        test.setBlock(new BlockPos(3, 1, 4), Blocks.FURNACE);
        var furnace = test.getBlockEntity(new BlockPos(3, 1, 4), FurnaceBlockEntity.class);
        furnace.setItem(0, new ItemStack(ModItems.IRON_DUST.get()));
        furnace.setItem(1, new ItemStack(Items.COAL));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(crusher.getItem(layout.output(0, 0)).is(ModItems.IRON_DUST.get())
                        && crusher.getItem(layout.output(0, 0)).getCount() == 2, "Raw iron makes two iron dust"))
                .thenExecute(() -> {
                    test.assertTrue(crusher.status(0) == TransferStatus.NO_TARGET, "No destination: " + crusher.status(0));
                    test.assertTrue(crusher.canTakeItemThroughFace(layout.output(0, 0), crusher.getItem(layout.output(0, 0)), Direction.DOWN),
                            "Pipes take the dust");
                    test.assertTrue(crusher.getItem(layout.input(0, 0)).isEmpty(), "The raw iron is used up");
                })
                .thenWaitUntil(() -> test.assertTrue(furnace.getItem(2).is(Items.IRON_INGOT), "Iron dust smelts into an iron ingot"))
                .thenSucceed();
    }

    /** With no power the machine does not work: the material waits. Power back, it works and draws its working power. */
    public static void noPowerNoWork(GameTestHelper test) {
        var bench = new TransportBench(test, 3, false);
        var crusher = machine(bench, ModBlocks.CRUSHER.get(), CrusherBlockEntity.class, 1, "192.168.1.41");
        var layout = crusher.layout();
        crusher.setItem(layout.input(0, 0), new ItemStack(Items.RAW_COPPER, 1));
        test.startSequence()
                .thenIdle(CrusherBlockEntity.DURATION + 20)
                .thenExecute(() -> {
                    test.assertFalse(TransportBench.lit(crusher), "No power, no light");
                    test.assertTrue(crusher.getItem(layout.input(0, 0)).is(Items.RAW_COPPER) && crusher.getItem(layout.output(0, 0)).isEmpty(),
                            "Nothing is crushed without power");
                    test.assertTrue(crusher.status(0) == TransferStatus.NO_POWER, "The state says why: " + crusher.status(0));
                    com.asagistudio.caac.TestPower.charge(bench.router);
                })
                .thenWaitUntil(() -> test.assertTrue(crusher.core().working() && crusher.powerUse() == CrusherBlockEntity.USE,
                        "Working, it draws its working power"))
                .thenWaitUntil(() -> test.assertTrue(crusher.getItem(layout.output(0, 0)).is(ModItems.COPPER_DUST.get()), "Raw copper makes copper dust"))
                // The tick that finished the dust drew the working rate; the next draws the idle rate.
                .thenIdle(1)
                .thenExecute(() -> test.assertTrue(crusher.powerUse() == MachineBlockEntity.IDLE_USE, "Idle, it draws " + MachineBlockEntity.IDLE_USE))
                .thenSucceed();
    }
}
