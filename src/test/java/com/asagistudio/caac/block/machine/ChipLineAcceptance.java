package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.crystallizer.CrystallizerBlockEntity;
import com.asagistudio.caac.block.machine.exposure.ExposureBlockEntity;
import com.asagistudio.caac.block.transport.TransportBench;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.MachineMenu;
import com.asagistudio.caac.network.payload.MachineAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * A player builds a line from silicon to I/O chips. The crystallizer grows the silicon an importer sends it into a
 * wafer and sends it to the exposure machine's port 0, where the player shift-clicked the I/O mask; a second importer
 * sends copper wire to the same port. The chips go to a Simple Storage. (The rolls are set: every chip comes out good.)
 */
public final class ChipLineAcceptance {
    private ChipLineAcceptance() {}

    private static void act(ServerPlayer player, String action, int port, String text, int appPort) {
        new MachineAction(player.containerMenu.containerId, action, port, text, appPort).apply(player);
    }
    private static void shiftClick(ServerPlayer player, ItemStack stack) {
        player.getInventory().setItem(9, stack);
        var menu = player.containerMenu;
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);
            if (slot.container == player.getInventory() && slot.getContainerSlot() == 9) {
                menu.quickMoveStack(player, i);
                return;
            }
        }
        throw new IllegalStateException("No inventory slot 9 in " + menu);
    }
    private static void open(ServerPlayer player, MachineBlockEntity machine) {
        player.setPos(machine.getBlockPos().getCenter());
        machine.open(player, Direction.SOUTH);
    }

    public static void run(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        // Machines working for over a minute would drain the router's battery.
        com.asagistudio.caac.TestPower.keepCharged(test, bench.router);
        var player = bench.player;
        test.setBlock(new BlockPos(1, 1, 1), ModBlocks.CRYSTALLIZER.get());
        test.setBlock(new BlockPos(2, 1, 1), ModBlocks.EXPOSURE.get());
        var crystallizer = test.getBlockEntity(new BlockPos(1, 1, 1), CrystallizerBlockEntity.class);
        var exposure = test.getBlockEntity(new BlockPos(2, 1, 1), ExposureBlockEntity.class);
        var pc = bench.pc(3, false, "192.168.1.10", new ItemStack(ModItems.CARD.get()));
        exposure.setRoll(() -> 0.0);

        open(player, crystallizer);
        test.assertTrue(player.containerMenu instanceof MachineMenu menu && !MachineMenu.tabbed(menu.layout), "The crystallizer shows its one port");
        act(player, "set", -1, "192.168.1.43", 0);
        act(player, "send", 0, "192.168.1.42", 0);

        open(player, exposure);
        test.assertTrue(player.containerMenu instanceof MachineMenu menu && MachineMenu.tabbed(menu.layout), "The exposure machine shows its ports in tabs");
        act(player, "set", -1, "192.168.1.42", 0);
        shiftClick(player, new ItemStack(ModItems.IO_MASK.get()));
        test.assertTrue(exposure.tool(0).is(ModItems.IO_MASK.get()), "The mask goes to port 0");
        act(player, "send", 0, "192.168.1.10", 0);
        player.closeContainer();

        var silicon = bench.importer(1, "192.168.1.20", Blocks.CHEST);
        var wire = bench.importer(2, "192.168.1.21", Blocks.CHEST);
        var siliconChest = test.getBlockEntity(bench.behind(1), ChestBlockEntity.class);
        var wireChest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        siliconChest.setItem(0, new ItemStack(ModItems.SILICON.get(), 4));
        wireChest.setItem(0, new ItemStack(ModItems.COPPER_WIRE.get(), 2));
        silicon.setTarget(player, TransportBench.ip("192.168.1.43"), 0);
        wire.setTarget(player, TransportBench.ip("192.168.1.42"), 0);

        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(MachineGameTest.count(pc.storage(0), ModItems.IO_CHIP.get()) == 2,
                        "Four silicon and two wire reach the storage as two I/O chips"))
                .thenExecute(() -> {
                    test.assertTrue(siliconChest.isEmpty() && wireChest.isEmpty(), "Both chests are empty");
                    test.assertTrue(crystallizer.input(0, 0).isEmpty() && crystallizer.input(0, 1).isEmpty() && exposure.input(0, 0).isEmpty() && exposure.input(0, 1).isEmpty(),
                            "Nothing is left in the machines");
                    test.assertTrue(exposure.tool(0).is(ModItems.IO_MASK.get()), "The mask does not wear");
                })
                .thenSucceed();
    }
}
