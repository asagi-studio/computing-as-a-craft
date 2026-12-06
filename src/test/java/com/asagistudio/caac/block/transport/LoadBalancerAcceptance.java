package com.asagistudio.caac.block.transport;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.ConsumerMenu;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.LoadBalancerMenu;
import com.asagistudio.caac.network.payload.ConfigAction;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

/**
 * A player feeds three furnaces from one CraftMQ through a Simple Load Balancer: they put the CraftMQ, the consumer
 * and the balancer cards in a High-Spec PC, give the three exporters on the furnaces' sides their addresses, and from
 * a terminal list the exporters on the balancer's screen and point the consumer's coal route at the balancer. Three
 * coal go one to each furnace, and each furnace burns its log into charcoal.
 */
public final class LoadBalancerAcceptance {
    private LoadBalancerAcceptance() {}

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
        test.setBlock(new BlockPos(1, 1, 1), ModBlocks.HIGH_SPEC_PC.get());
        test.setBlock(new BlockPos(2, 1, 1), ModBlocks.TERMINAL.get());
        var a = test.getBlockEntity(new BlockPos(1, 1, 1), PcBlockEntity.class);
        var terminal = test.getBlockEntity(new BlockPos(2, 1, 1), TerminalBlockEntity.class);
        // Three furnaces south of the cable, each with an exporter on its north side (fuel) and one log to burn.
        var exporters = new ArrayList<ItemExporterBlockEntity>();
        var furnaces = new ArrayList<FurnaceBlockEntity>();
        for (int x = 2; x <= 4; x++) {
            exporters.add(bench.exporter(x, null, Blocks.FURNACE));
            var furnace = test.getBlockEntity(bench.behind(x), FurnaceBlockEntity.class);
            furnace.setItem(0, new ItemStack(Items.OAK_LOG));
            furnaces.add(furnace);
        }

        // PC A runs the CraftMQ (port 0), the consumer (1) and the load balancer (2).
        open(player, a, Direction.SOUTH);
        act(player, Direction.SOUTH, "set", "192.168.1.10", 0);
        for (var card : new ItemStack[] {new ItemStack(ModItems.CRAFTMQ_CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()),
                new ItemStack(ModItems.BALANCER_CARD.get())}) shiftClick(player, card);
        test.assertTrue(a.card().getItem(2).is(ModItems.BALANCER_CARD.get()), "Three cards in ports 0, 1 and 2");
        for (int i = 0; i < 3; i++) {
            open(player, exporters.get(i), Direction.NORTH);
            act(player, Direction.NORTH, "set", "192.168.1." + (21 + i), 0);
        }
        player.closeContainer();

        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(a, terminal) && TransportBench.lit(exporters.toArray(NetworkDeviceEntity[]::new)),
                        "Everything runs"))
                .thenExecute(() -> {
                    open(player, terminal, Direction.SOUTH);
                    act(player, Direction.SOUTH, "set", "192.168.1.30", 0);
                    act(player, Direction.SOUTH, "connect", "192.168.1.10", 2);
                    test.assertTrue(player.containerMenu instanceof LoadBalancerMenu, "The terminal opens the load balancer");
                    var balancer = (LoadBalancerMenu) player.containerMenu;
                    for (int i = 0; i < 3; i++) balancer.edit(player, "dest" + i, "192.168.1." + (21 + i), 0);
                    test.assertTrue(balancer.rowSet(2) && !balancer.rowSet(3), "Three rows are set");
                    // An exporter has no screen: Configure on its row says so and the balancer stays open.
                    balancer.edit(player, "cfg0", "", 0);
                    test.assertTrue(player.containerMenu == balancer, "The balancer stays open");

                    ((AppMenu) player.containerMenu).clickMenuButton(player, 0);
                    test.assertTrue(player.containerMenu instanceof DeviceMenu, "Back opens the terminal's settings");
                    act(player, Direction.SOUTH, "connect", "192.168.1.10", 1);
                    test.assertTrue(player.containerMenu instanceof ConsumerMenu, "The terminal opens the consumer");
                    var consumer = (ConsumerMenu) player.containerMenu;
                    consumer.edit(player, "source", "192.168.1.10", 0);
                    shiftClick(player, new ItemStack(Items.COAL));
                    consumer.edit(player, "route0", "192.168.1.10", 2);
                    test.assertTrue(a.consumer(1).destination(0).label().equals("192.168.1.10:2"), "Coal goes to the balancer");
                    player.closeContainer();
                    for (int i = 0; i < 3; i++) a.queue(0).receiver.offer(new ItemStack(Items.COAL));
                })
                .thenWaitUntil(() -> {
                    for (var furnace : furnaces) test.assertTrue(furnace.getItem(2).is(Items.CHARCOAL), "Every furnace makes charcoal");
                })
                .thenExecute(() -> {
                    test.assertTrue(a.queue(0).topic().isEmpty(), "No coal waits in the CraftMQ");
                    var sent = List.of(a.loadBalancer(2).sent(0), a.loadBalancer(2).sent(1), a.loadBalancer(2).sent(2));
                    test.assertTrue(sent.equals(List.of(1, 1, 1)), "One coal to each furnace: " + sent);
                    test.assertTrue(exporters.stream().allMatch(e -> e.dropped() == 0), "Nothing dropped");
                })
                .thenSucceed();
    }
}
