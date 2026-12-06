package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlockEntity;
import com.asagistudio.caac.block.transport.importer.ItemImporterBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.ConsumerMenu;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.transfer.TransferStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The charcoal loop of {@link TransportAcceptance}, set up by name: a player puts a DHCP server on the LAN, names the
 * storage PC, the CraftMQ PC and the exporter on the furnace on the DHCP screen, and then types only names into the
 * importer, the transporter and the consumer. The furnace finishes three logs on its own charcoal.
 */
public final class NamingAcceptance {
    private NamingAcceptance() {}

    private static void act(ServerPlayer player, Direction face, String action, String ip, int port) {
        new ConfigAction(player.containerMenu.containerId, face, action, ip, port).apply(player);
    }
    private static void open(ServerPlayer player, NetworkDeviceEntity device, Direction face) {
        player.setPos(device.getBlockPos().getCenter());
        device.open(player, face);
    }
    /** Shift-clicks {@code stack}, put in the player's first inventory row, into the open menu. */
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

    public static void run(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var player = bench.player;
        var furnacePos = new BlockPos(3, 2, 3);
        var importerPos = new BlockPos(3, 1, 3);
        var exporterPos = new BlockPos(2, 2, 3);
        test.setBlock(furnacePos, Blocks.FURNACE);
        test.setBlock(importerPos, ModBlocks.IMPORTER.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.DOWN));
        test.setBlock(exporterPos, ModBlocks.EXPORTER.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
        test.setBlock(new BlockPos(2, 1, 3), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(1, 1, 1), ModBlocks.HIGH_SPEC_PC.get());
        test.setBlock(new BlockPos(4, 1, 1), ModBlocks.PC.get());
        test.setBlock(new BlockPos(3, 1, 1), ModBlocks.TERMINAL.get());
        test.setBlock(new BlockPos(2, 1, 1), ModBlocks.PC.get());
        var dhcp = test.getBlockEntity(new BlockPos(2, 1, 1), PcBlockEntity.class);
        var furnace = test.getBlockEntity(furnacePos, FurnaceBlockEntity.class);
        var importer = test.getBlockEntity(importerPos, ItemImporterBlockEntity.class);
        var exporter = test.getBlockEntity(exporterPos, ItemExporterBlockEntity.class);
        var a = test.getBlockEntity(new BlockPos(1, 1, 1), PcBlockEntity.class);
        var b = test.getBlockEntity(new BlockPos(4, 1, 1), PcBlockEntity.class);
        var terminal = test.getBlockEntity(new BlockPos(3, 1, 1), TerminalBlockEntity.class);

        // PC A runs a storage, a transporter and a CraftMQ; PC B a consumer.
        open(player, a, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.10", 0);
        for (var card : new ItemStack[] {new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()),
                new ItemStack(ModItems.CRAFTMQ_CARD.get())}) shiftClick(player, card);
        test.assertTrue(a.card().getItem(2).is(ModItems.CRAFTMQ_CARD.get()), "Three cards in ports 0, 1 and 2");
        open(player, b, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.11", 0);
        shiftClick(player, new ItemStack(ModItems.CONSUMER_CARD.get()));
        open(player, dhcp, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.5", 0);
        shiftClick(player, new ItemStack(ModItems.DHCP_CARD.get()));

        // The importer under the furnace sends to the storage; the exporter on its side needs only an address.
        open(player, importer, Direction.NORTH);
        test.assertTrue(((DeviceMenu) player.containerMenu).importer, "The importer opens its own screen");
        act(player, Direction.NORTH, "set", "192.168.1.20", 0);
        act(player, Direction.NORTH, "send", "depot", 0);
        test.assertTrue(importer.target().text().equals("depot.local"), "The importer keeps the name: " + importer.target().text());
        open(player, exporter, Direction.DOWN);
        test.assertTrue(((DeviceMenu) player.containerMenu).exporter, "The exporter opens its own screen");
        act(player, Direction.DOWN, "set", "192.168.1.21", 0);
        player.closeContainer();
        test.assertTrue(importer.attached().equals(test.absolutePos(furnacePos)) && exporter.attached().equals(test.absolutePos(furnacePos)),
                "Both plates stick to the furnace");

        // The furnace gets three logs and one plank: enough for a log and a half.
        furnace.setItem(0, new ItemStack(Items.OAK_LOG, 3));
        furnace.setItem(1, new ItemStack(Items.OAK_PLANKS, 1));

        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(a, b, dhcp, terminal, importer, exporter), "Everything runs"))
                .thenExecute(() -> {
                    // The terminal sets up the transporter: storage → CraftMQ, charcoal only.
                    open(player, terminal, Direction.SOUTH);
                    act(player, Direction.SOUTH, "set", "192.168.1.30", 0);
                    // The DHCP screen names the storage PC, the CraftMQ PC and the exporter.
                    act(player, Direction.SOUTH, "connect", "192.168.1.5", 0);
                    test.assertTrue(player.containerMenu instanceof DhcpMenu, "The terminal opens the DHCP server");
                    var names = (DhcpMenu) player.containerMenu;
                    names.name(player, TransportBench.ip("192.168.1.10"), "Depot");
                    names.name(player, TransportBench.ip("192.168.1.11"), "queue");
                    names.name(player, TransportBench.ip("192.168.1.21"), "kiln1");
                    test.assertTrue(names.rename(TransportBench.ip("192.168.1.30"), "kiln1").map(r -> r.error()).orElse("").equals("name.taken"),
                            "A name is used once on the LAN");
                    test.assertTrue(dhcp.dhcpNames(0).label(TransportBench.ip("192.168.1.21")).orElse("").equals("kiln1"),
                            "The server keeps the names");
                    names.clickMenuButton(player, 0);
                    test.assertTrue(player.containerMenu instanceof DeviceMenu, "Back opens the terminal's settings");
                    act(player, Direction.SOUTH, "connect", "depot", 1);
                    test.assertTrue(player.containerMenu instanceof TransporterMenu, "The terminal opens the transporter");
                    var transporter = (TransporterMenu) player.containerMenu;
                    transporter.edit(player, "from", "depot", 0);
                    transporter.edit(player, "to", "depot.local", 2);
                    transporter.edit(player, "mode", "", 0);
                    shiftClick(player, new ItemStack(Items.CHARCOAL));
                    test.assertTrue(a.transporter(1).filter().getItem(0).is(Items.CHARCOAL), "The filter shows charcoal");
                    test.assertTrue(player.getInventory().getItem(9).is(Items.CHARCOAL), "A filter only names the item");

                    // Back to the settings, then to the consumer: CraftMQ → charcoal → the exporter.
                    ((AppMenu) player.containerMenu).clickMenuButton(player, 0);
                    test.assertTrue(player.containerMenu instanceof DeviceMenu, "Back opens the terminal's settings");
                    act(player, Direction.SOUTH, "connect", "queue", 0);
                    test.assertTrue(player.containerMenu instanceof ConsumerMenu, "The terminal opens the consumer");
                    var consumer = (ConsumerMenu) player.containerMenu;
                    consumer.edit(player, "source", "depot", 2);
                    shiftClick(player, new ItemStack(Items.CHARCOAL));
                    consumer.edit(player, "route0", "kiln1", 0);
                    test.assertTrue(b.consumer(0).destination(0).text().equals("kiln1.local"), "Route 1 keeps the name");
                    test.assertTrue(b.consumer(0).routeItems().getItem(0).is(Items.CHARCOAL), "Route 1 takes charcoal");
                    player.closeContainer();
                })
                .thenWaitUntil(() -> test.assertTrue(a.queue(2).reader(test.getLevel().getGameTime()).isPresent(),
                        "The consumer reads the CraftMQ"))
                .thenWaitUntil(() -> test.assertTrue(furnace.getItem(0).isEmpty(), "All three logs burn: the charcoal keeps the fire going"))
                .thenWaitUntil(() -> test.assertTrue(furnace.getItem(2).isEmpty() && importer.buffer().isEmpty() && a.storage(0).isEmpty()
                        && a.queue(2).topic().isEmpty() && exporter.buffer().isEmpty(), "No charcoal is stuck on the way"))
                .thenExecute(() -> {
                    test.assertTrue(furnace.getItem(1).is(Items.CHARCOAL), "The spare charcoal waits as fuel");
                    test.assertTrue(exporter.dropped() == 0, "Nothing dropped");
                    test.assertTrue(a.transporter(1).status().fine() && b.consumer(0).status().fine(),
                            "Transporter and consumer are fine: " + a.transporter(1).status() + " " + b.consumer(0).status());
                    test.assertTrue(b.consumer(0).routeStatus(0) != TransferStatus.FULL, "The route is not held up");
                })
                .thenSucceed();
    }
}
