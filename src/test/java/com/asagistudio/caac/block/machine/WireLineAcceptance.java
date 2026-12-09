package com.asagistudio.caac.block.machine;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.press.PressBlockEntity;
import com.asagistudio.caac.block.transport.TransportBench;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.MachineMenu;
import com.asagistudio.caac.network.payload.MachineAction;
import com.asagistudio.caac.network.transfer.TransferStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * A player builds a copper wire line with one press. On the press's screen they set its address, shift-click a Plate
 * Mold (it goes to port 0) and a Wire Mold (port 1), send port 0's plates to the press's own port 1, and port 1's wire
 * to a Simple Storage. An importer on a chest of copper ingots sends them to port 0. Two ingots come out as six wire.
 */
public final class WireLineAcceptance {
    private WireLineAcceptance() {}

    private static void act(ServerPlayer player, String action, int port, String text, int appPort) {
        new MachineAction(player.containerMenu.containerId, action, port, text, appPort).apply(player);
    }
    static void shiftClick(ServerPlayer player, ItemStack stack) {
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

    public static void run(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var player = bench.player;
        var pc = bench.pc(2, false, "192.168.1.10", new ItemStack(ModItems.CARD.get()));
        test.setBlock(new BlockPos(1, 1, 1), ModBlocks.PRESS.get());
        var press = test.getBlockEntity(new BlockPos(1, 1, 1), PressBlockEntity.class);

        player.setPos(press.getBlockPos().getCenter());
        press.open(player, Direction.SOUTH);
        test.assertTrue(player.containerMenu instanceof MachineMenu, "The press opens its own screen");
        act(player, "set", -1, "192.168.1.40", 0);
        test.assertTrue(press.address(Direction.SOUTH).map(Object::toString).orElse("").equals("192.168.1.40"), "The press has its address");
        // The press's screen shows one port at a time: port 0's tab for the plate mold, port 1's for the wire mold.
        shiftClick(player, new ItemStack(ModItems.PLATE_MOLD.get()));
        test.assertTrue(player.containerMenu.clickMenuButton(player, 1), "The tab shows port 1");
        shiftClick(player, new ItemStack(ModItems.WIRE_MOLD.get()));
        test.assertTrue(press.tool(0).is(ModItems.PLATE_MOLD.get()) && press.tool(1).is(ModItems.WIRE_MOLD.get()),
                "The plate mold goes to port 0, the wire mold to port 1");
        shiftClick(player, new ItemStack(Items.DIRT));
        test.assertTrue(player.getInventory().getItem(9).is(Items.DIRT), "Dirt fits no mold: it stays with the player");
        act(player, "send", 0, "192.168.1.40", 1);
        act(player, "send", 1, "192.168.1.10", 0);
        test.assertTrue(press.target(0).port() == 1 && press.target(1).text().equals("192.168.1.10"), "Both ports know where results go");
        player.closeContainer();

        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
        importer.setTarget(player, TransportBench.ip("192.168.1.40"), 0);

        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(MachineGameTest.count(pc.storage(0), ModItems.COPPER_WIRE.get()) == 6,
                        "Two ingots reach the storage as six wire"))
                .thenWaitUntil(() -> test.assertTrue(press.status(0) == TransferStatus.IDLE && press.status(1) == TransferStatus.IDLE,
                        "Both ports wait: " + press.status(0) + " " + press.status(1)))
                .thenExecute(() -> {
                    test.assertTrue(chest.isEmpty(), "The chest is empty");
                    for (int port = 0; port < 2; port++) {
                        test.assertTrue(press.input(port, 0).isEmpty() && press.getItem(press.layout().output(port, 0)).isEmpty(),
                                "Nothing is left in port " + port);
                    }
                    test.assertTrue(press.tool(0).is(ModItems.PLATE_MOLD.get()) && press.tool(1).is(ModItems.WIRE_MOLD.get()), "Molds do not wear");
                })
                .thenSucceed();
    }
}
