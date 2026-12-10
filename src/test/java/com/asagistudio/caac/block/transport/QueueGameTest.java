package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.queue.Topic;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import com.asagistudio.caac.network.transfer.Datum;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Integration tests of the Simple CraftMQ and the Simple Consumer. */
public final class QueueGameTest {
    private QueueGameTest() {}

    private static int count(net.minecraft.world.Container container, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).is(item)) count += container.getItem(i).getCount();
        return count;
    }

    /** Storage → Transporter → CraftMQ → Consumer (another PC) → Exporter on a chest. */
    public static void pipeline(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()),
                new ItemStack(ModItems.CRAFTMQ_CARD.get()));
        var b = bench.pc(3, false, "192.168.1.11", new ItemStack(ModItems.CONSUMER_CARD.get()));
        var exporter = bench.exporter(4, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(4), ChestBlockEntity.class);
        a.storage(0).setItem(0, new ItemStack(Items.COAL, 4));
        a.transporter(1).setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        a.transporter(1).setTo(Endpoint.of(ip("192.168.1.10"), 2));
        var consumer = b.consumer(0);
        consumer.setSource(Endpoint.of(ip("192.168.1.10"), 2));
        consumer.routeItems().setItem(0, new ItemStack(Items.COAL));
        consumer.setDestination(0, Endpoint.of(ip("192.168.1.21"), 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(chest, Items.COAL) == 4, "The coal comes out of the exporter"))
                .thenExecute(() -> {
                    test.assertTrue(a.queue(2).topic().isEmpty() && a.storage(0).isEmpty(), "Nothing is left on the way");
                    test.assertTrue(a.queue(2).reader(test.getLevel().getGameTime()).isPresent(), "The CraftMQ knows its consumer");
                })
                .thenSucceed();
    }

    /** A full destination holds up only its own kind; kinds no route names stay in the topic. */
    public static void destinationFull(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CRAFTMQ_CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()),
                new ItemStack(ModItems.CARD.get()));
        var storage = a.storage(2);
        storage.setItem(0, new ItemStack(Items.STONE, com.asagistudio.caac.network.transfer.TransferSettings.STORAGE_CAPACITY));
        var exporter = bench.exporter(3, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        var queue = a.queue(0);
        for (var item : List.of(Items.COAL, Items.COAL, Items.IRON_INGOT, Items.DIRT, Items.IRON_INGOT))
            queue.receiver.offer(new ItemStack(item));
        var consumer = a.consumer(1);
        consumer.setSource(Endpoint.of(ip("192.168.1.10"), 0));
        consumer.routeItems().setItem(0, new ItemStack(Items.COAL));
        consumer.setDestination(0, Endpoint.of(ip("192.168.1.10"), 2));
        consumer.routeItems().setItem(1, new ItemStack(Items.IRON_INGOT));
        consumer.setDestination(1, Endpoint.of(ip("192.168.1.21"), 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(chest, Items.IRON_INGOT) == 2, "The iron goes ahead of the coal"))
                .thenIdle(20)
                .thenExecute(() -> {
                    var topic = queue.topic();
                    test.assertTrue(topic.count(Datum.of(ItemResource.of(Items.COAL))) == 2, "The coal waits for the full storage");
                    test.assertTrue(topic.count(Datum.of(ItemResource.of(Items.DIRT))) == 1, "Dirt matches no route and stays");
                    test.assertTrue(consumer.routeStatus(0) == TransferStatus.FULL, "Route 1 says full: " + consumer.routeStatus(0));
                    var reader = queue.reader(test.getLevel().getGameTime()).orElseThrow();
                    test.assertTrue(reader.unrouted() == LiquidUnits.ITEM_WEIGHT, "The CraftMQ counts the dirt as unrouted: " + reader.unrouted());
                    storage.setItem(0, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> test.assertTrue(storage.getItem(0).is(Items.COAL) && storage.getItem(0).getCount() == 2,
                        "With room, the coal goes on"))
                .thenSucceed();
    }

    /** A full CraftMQ takes nothing: the importer's chest keeps its items. */
    public static void queueFull(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.CRAFTMQ_CARD.get()));
        a.queue(0).topic().load(List.of(new Topic.Run<>(Datum.of(ItemResource.of(Items.STONE)), TransferSettings.CRAFTMQ_CAPACITY)));
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 2));
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL, "The CraftMQ is full: " + importer.status()))
                .thenExecute(() -> test.assertTrue(count(chest, Items.COBBLESTONE) == 2
                        && a.queue(0).lagUnits() == TransferSettings.CRAFTMQ_CAPACITY, "The chest keeps its items"))
                .thenSucceed();
    }

    /** One CraftMQ has one consumer: a second one says so and reads nothing. */
    public static void secondConsumer(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CRAFTMQ_CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()));
        var b = bench.pc(2, false, "192.168.1.11", new ItemStack(ModItems.CONSUMER_CARD.get()));
        a.consumer(1).setSource(Endpoint.of(ip("192.168.1.10"), 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(a.queue(0).reader(test.getLevel().getGameTime()).isPresent(), "The first consumer reads"))
                .thenExecute(() -> b.consumer(0).setSource(Endpoint.of(ip("192.168.1.10"), 0)))
                .thenWaitUntil(() -> test.assertTrue(b.consumer(0).status() == TransferStatus.CLAIMED, "The second is refused: " + b.consumer(0).status()))
                .thenExecute(() -> test.assertTrue(a.queue(0).reader(test.getLevel().getGameTime()).orElseThrow().pc().equals(a.getBlockPos()),
                        "The first keeps reading"))
                .thenSucceed();
    }

    /** Breaking the PC drops what its CraftMQ holds; taking the card out keeps it. */
    public static void breakDrops(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.CRAFTMQ_CARD.get()));
        for (int i = 0; i < 70; i++) a.queue(0).receiver.offer(new ItemStack(Items.COBBLESTONE));
        a.card().removeItem(0, 1);
        var saved = (com.asagistudio.caac.block.computer.pc.PcBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                a.getBlockPos(), a.getBlockState(), a.saveWithFullMetadata(test.getLevel().registryAccess()), test.getLevel().registryAccess());
        test.assertTrue(saved != null && saved.queue(0).lagUnits() == 70, "The topic is saved, card or not");
        test.destroyBlock(new BlockPos(1, 1, 1));
        test.startSequence()
                .thenWaitUntil(() -> {
                    int dropped = test.getEntities(EntityType.ITEM, new BlockPos(1, 1, 1), 2).stream()
                            .filter(entity -> entity.getItem().is(Items.COBBLESTONE)).mapToInt(entity -> entity.getItem().getCount()).sum();
                    test.assertTrue(dropped == 70, "The 70 cobblestone drop: " + dropped);
                })
                .thenSucceed();
    }

    /**
     * A consumer takes an event only when its destination can take the item: an exporter whose buffer is full, on a
     * full chest, holds the events in the CraftMQ and drops nothing.
     */
    public static void exporterFullWaits(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CRAFTMQ_CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()),
                new ItemStack(ModItems.CARD.get()));
        var exporter = bench.exporter(3, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new ItemStack(Items.STONE, 64));
        for (int i = 0; i < exporter.buffer().getContainerSize(); i++) exporter.buffer().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        var queue = a.queue(0);
        for (int i = 0; i < 5; i++) queue.receiver.offer(new ItemStack(Items.COBBLESTONE));
        for (int i = 0; i < 3; i++) queue.receiver.offer(new ItemStack(Items.IRON_INGOT));
        var consumer = a.consumer(1);
        consumer.setSource(Endpoint.of(ip("192.168.1.10"), 0));
        consumer.routeItems().setItem(0, new ItemStack(Items.COBBLESTONE));
        consumer.setDestination(0, Endpoint.of(ip("192.168.1.21"), 0));
        consumer.routeItems().setItem(1, new ItemStack(Items.IRON_INGOT));
        consumer.setDestination(1, Endpoint.of(ip("192.168.1.10"), 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(a, exporter), "Everything runs"))
                .thenWaitUntil(() -> test.assertTrue(count(a.storage(2), Items.IRON_INGOT) == 3, "The other route goes on"))
                .thenIdle(60)
                .thenExecute(() -> {
                    test.assertTrue(queue.lagUnits() == 5, "The cobblestone events stay in the CraftMQ (lag 5): " + queue.lagUnits());
                    test.assertTrue(exporter.dropped() == 0, "Nothing overflows: " + exporter.dropped());
                    test.assertTrue(consumer.routeStatus(0) == TransferStatus.FULL, "Route 1 says full: " + consumer.routeStatus(0));
                    chest.clearContent();
                })
                .thenWaitUntil(() -> test.assertTrue(queue.topic().isEmpty(), "With room the events go on"))
                .thenExecute(() -> test.assertTrue(exporter.dropped() == 0, "Still nothing dropped"))
                .thenSucceed();
    }
}
