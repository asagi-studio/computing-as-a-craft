package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.application.LiquidStorage;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.item.liquid.LiquidSample;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * Integration tests of liquid transport: liquid importers and exporters, the Simple Liquid Storage, and the parts the
 * network shares between items and liquids (the transporter, the CraftMQ, the consumer and the load balancer).
 */
public final class LiquidGameTest {
    private LiquidGameTest() {}

    static final FluidResource WATER = FluidResource.of(Fluids.WATER), LAVA = FluidResource.of(Fluids.LAVA);

    static boolean fullOfWater(GameTestHelper test, BlockPos pos) {
        var state = test.getBlockState(pos);
        return state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == LayeredCauldronBlock.MAX_FILL_LEVEL;
    }
    static void waterCauldron(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL));
    }

    /**
     * A liquid importer sends its buffer and then a full water cauldron to a Simple Liquid Storage; a transporter
     * moves it on to a liquid exporter, which fills an empty cauldron and keeps the rest in its buffer.
     */
    public static void importerToExporter(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()));
        var importer = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        waterCauldron(test, bench.behind(2));
        importer.setBuffer(WATER, 3_000);
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        var exporter = bench.liquidExporter(3, "192.168.1.21", Blocks.CAULDRON);
        var transporter = pc.transporter(1);
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.21"), 0));
        var storage = pc.liquids(0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(test.getBlockState(bench.behind(2)).is(Blocks.CAULDRON),
                        "The importer empties the water cauldron"))
                .thenWaitUntil(() -> test.assertTrue(fullOfWater(test, bench.behind(3)), "The exporter fills the empty cauldron"))
                .thenWaitUntil(() -> test.assertTrue(storage.isEmpty() && importer.bufferAmount() == 0 && exporter.bufferAmount() == 3_000,
                        "All 4,000 mB arrive: 1,000 in the cauldron, 3,000 in the exporter's buffer: storage " + storage.total()
                                + ", importer " + importer.bufferAmount() + ", exporter " + exporter.bufferAmount()))
                .thenExecute(() -> test.assertTrue(exporter.bufferLiquid().equals(WATER), "The buffer holds water"))
                .thenSucceed();
    }

    /** Liquid sent to an item storage, items sent to a liquid storage, or liquid into a full one: all stay at the sender. */
    public static void wrongKindStays(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()));
        var liquid = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        liquid.setBuffer(WATER, 2_000);
        liquid.setTarget(bench.player, ip("192.168.1.10"), 0);
        var items = bench.importer(3, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 2));
        items.setTarget(bench.player, ip("192.168.1.10"), 1);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(liquid.status() == TransferStatus.NO_LIQUIDS, "A Simple Storage takes no liquid: " + liquid.status()))
                .thenWaitUntil(() -> test.assertTrue(items.status() == TransferStatus.NO_ITEMS, "A liquid storage takes no items: " + items.status()))
                .thenExecute(() -> {
                    test.assertTrue(liquid.bufferAmount() == 2_000 && pc.storage(0).isEmpty(), "The water stays in the importer");
                    test.assertTrue(chest.getItem(0).getCount() == 2 && pc.liquids(1).isEmpty(), "The cobblestone stays in the chest");
                    pc.liquids(1).set(LAVA, LiquidStorage.CAPACITY_MB);
                    liquid.setTarget(bench.player, ip("192.168.1.10"), 1);
                })
                .thenWaitUntil(() -> test.assertTrue(liquid.status() == TransferStatus.FULL, "A storage full of lava takes no water: " + liquid.status()))
                .thenExecute(() -> test.assertTrue(liquid.bufferAmount() == 2_000, "The water still stays"))
                .thenSucceed();
    }

    /**
     * A cauldron gives whole buckets only: with room for 500 mB at the storage, the importer still takes the bucket,
     * sends 500 mB and keeps the other 500 in its buffer.
     */
    public static void cauldronIntoSmallRoom(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()));
        var storage = pc.liquids(0);
        storage.set(LAVA, LiquidStorage.CAPACITY_MB - 64_000);
        storage.set(WATER, 64_000 - 500);
        var importer = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        waterCauldron(test, bench.behind(2));
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(test.getBlockState(bench.behind(2)).is(Blocks.CAULDRON),
                        "The importer takes the cauldron's bucket"))
                .thenWaitUntil(() -> test.assertTrue(storage.amountOf(WATER) == 64_000
                        && importer.bufferAmount() == 500 && importer.bufferLiquid().equals(WATER),
                        "500 mB arrive and 500 wait in the buffer: storage " + storage.amountOf(WATER) + ", buffer " + importer.bufferAmount()))
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL, "Then the storage is full: " + importer.status()))
                .thenSucceed();
    }

    /**
     * Water waits in the importer's buffer and the storage has no room for water, but room for lava: it holds its 54
     * kinds (lava and 53 kinds of named water) and water is none of them. The lava of the attached cauldron still goes,
     * and the water stays.
     */
    public static void stuckBufferLetsOtherLiquidGo(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.LIQUID_STORAGE_CARD.get()));
        var storage = pc.liquids(0);
        storage.set(LAVA, 63_000);
        for (int kind = 1; kind < LiquidStorage.KINDS; kind++) storage.set(namedWater(kind), 1_000);
        var importer = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        test.setBlock(bench.behind(2), Blocks.LAVA_CAULDRON);
        importer.setBuffer(WATER, 500);
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(test.getBlockState(bench.behind(2)).is(Blocks.CAULDRON),
                        "The lava leaves the cauldron past the stuck water"))
                .thenWaitUntil(() -> test.assertTrue(storage.amountOf(LAVA) == 64_000, "The lava arrives: " + storage.amountOf(LAVA)))
                .thenExecute(() -> test.assertTrue(importer.bufferAmount() == 500 && importer.bufferLiquid().equals(WATER)
                        && storage.amountOf(WATER) == 0, "The water stays: no 55th kind goes in"))
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL, "Then nothing fits: " + importer.status()))
                .thenSucceed();
    }
    /** Water with a name: a kind of its own. */
    static net.neoforged.neoforge.transfer.fluid.FluidResource namedWater(int n) {
        return WATER.with(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("water " + n));
    }

    /**
     * A source with two liquids: when the destination has no room for the first (water), the importer sends the second
     * (lava) instead of stopping; with room for neither it is full, and with nothing in the source nothing comes out.
     */
    public static void secondLiquidGoesOn(GameTestHelper test) {
        var source = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(2, 8_000);
        source.set(0, WATER, 4_000);
        source.set(1, LAVA, 4_000);
        var taken = com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.take(source, liquid -> liquid.equals(LAVA) ? 1_000 : 0, new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 0));
        test.assertTrue(taken != null && taken.liquid().equals(LAVA) && taken.amount() == 1_000, "The lava goes on: " + taken);
        test.assertTrue(source.getAmountAsLong(0) == 4_000 && source.getAmountAsLong(1) == 3_000, "Only the lava leaves the source");
        taken = com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.take(source, liquid -> 300, new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 0));
        test.assertTrue(taken != null && taken.liquid().equals(WATER) && taken.amount() == 300, "Only the room comes out: " + taken);
        test.assertTrue(com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.take(source, liquid -> 0, new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 0)) == null,
                "No room for any liquid: full");
        var empty = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(2, 8_000);
        test.assertTrue(com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.take(empty, liquid -> 1_000, new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 0)) == null,
                "An empty source gives nothing");

        // A tank that gives its water two buckets at a time only: the lava behind it still goes; with room in the
        // buffer, the water comes out whole for the buffer to keep the rest.
        var coarse = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(2, 8_000) {
            @Override public int extract(int index, FluidResource resource, int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext tx) {
                if (resource.equals(WATER)) amount = amount / 2_000 * 2_000;
                return amount <= 0 ? 0 : super.extract(index, resource, amount, tx);
            }
        };
        coarse.set(0, WATER, 4_000);
        coarse.set(1, LAVA, 4_000);
        taken = com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.take(coarse, liquid -> 1_000, new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 0));
        test.assertTrue(taken != null && taken.liquid().equals(LAVA) && taken.amount() == 1_000, "The coarse water lets the lava go: " + taken);
        taken = com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.take(coarse, liquid -> 1_000, new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 2_000));
        test.assertTrue(taken != null && taken.liquid().equals(WATER) && taken.amount() == 2_000, "With a spare bucket, two come out: " + taken);
        test.succeed();
    }

    /**
     * Water goes through a Simple CraftMQ like items do: a consumer routes it, by a liquid sample, to a load balancer
     * that shares it between two liquid exporters, one send (1,000 mB) each.
     */
    public static void queueAndBalancer(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CRAFTMQ_CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()),
                new ItemStack(ModItems.BALANCER_CARD.get()));
        var importer = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        importer.setBuffer(WATER, 2_000);
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        bench.liquidExporter(3, "192.168.1.21", Blocks.CAULDRON);
        bench.liquidExporter(4, "192.168.1.22", Blocks.CAULDRON);
        var balancer = pc.loadBalancer(2);
        balancer.setDestination(0, Endpoint.of(ip("192.168.1.21"), 0));
        balancer.setDestination(1, Endpoint.of(ip("192.168.1.22"), 0));
        var consumer = pc.consumer(1);
        consumer.setSource(Endpoint.of(ip("192.168.1.10"), 0));
        consumer.routeItems().setItem(0, LiquidSample.of(WATER));
        consumer.setDestination(0, Endpoint.of(ip("192.168.1.10"), 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(fullOfWater(test, bench.behind(3)) && fullOfWater(test, bench.behind(4)),
                        "Both cauldrons fill, one send each"))
                .thenWaitUntil(() -> test.assertTrue(pc.queue(0).topic().isEmpty() && importer.bufferAmount() == 0, "Nothing waits"))
                .thenExecute(() -> test.assertTrue(balancer.sent(0) == 1 && balancer.sent(1) == 1,
                        "The balancer sends one to each row: " + balancer.sent(0) + ", " + balancer.sent(1)))
                .thenSucceed();
    }

    /**
     * A tank that lets a pipe drain the exporter as soon as it is filled: the pipe finds the poured water already gone
     * from the buffer, so 1,000 mB reach the tank and none reach the pipe, and the buffer keeps the rest.
     */
    public static void exporterPoursOnce(GameTestHelper test) {
        var buffer = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 4_000);
        buffer.set(0, WATER, 1_500);
        var pipe = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 8_000);
        var tank = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 8_000) {
            @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
                // Called when the pour is committed: the pipe pulls all it can out of the buffer at once.
                try (var tx = net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()) {
                    int drained = buffer.extract(0, WATER, 8_000, tx);
                    pipe.insert(0, WATER, drained, tx);
                    tx.commit();
                }
            }
        };
        int poured = com.asagistudio.caac.block.transport.liquid.LiquidExporterBlockEntity.pour(buffer, tank, 1_000);
        test.assertTrue(poured == 1_000 && tank.getAmountAsLong(0) == 1_000, "One send reaches the tank: " + poured);
        test.assertTrue(tank.getAmountAsLong(0) + pipe.getAmountAsLong(0) + buffer.getAmountAsLong(0) == 1_500,
                "No water appears: tank " + tank.getAmountAsLong(0) + ", pipe " + pipe.getAmountAsLong(0) + ", buffer " + buffer.getAmountAsLong(0));
        var full = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 0);
        buffer.set(0, WATER, 1_000);
        test.assertTrue(com.asagistudio.caac.block.transport.liquid.LiquidExporterBlockEntity.pour(buffer, full, 1_000) == 0
                && buffer.getAmountAsLong(0) == 1_000, "Nothing fits: the buffer keeps it all");
        test.succeed();
    }

    /**
     * A tank that gives two buckets at a time: the importer takes both, sends one send (1,000 mB) and keeps the other in
     * its buffer, never more than one send at once.
     */
    public static void importerSendsOneSendAtMost(GameTestHelper test) {
        var asked = new int[1];
        var receiver = new com.asagistudio.caac.network.transfer.DataReceiver() {
            @Override public boolean hasRoom(ItemStack item) { return false; }
            @Override public void receive(ItemStack item) {}
            @Override public boolean takesItems() { return false; }
            @Override public boolean takesLiquids() { return true; }
            @Override public int liquidRoom(FluidResource liquid, int most) { return most; }
            @Override public int receiveLiquid(FluidResource liquid, int most) { asked[0] = most; return most; }
        };
        test.assertTrue(com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.send(receiver, WATER, 2_000) == 1_000
                && asked[0] == 1_000, "Two buckets taken, one send goes: " + asked[0]);
        test.assertTrue(com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.send(receiver, WATER, 300) == 300,
                "Less than a send goes whole");
        test.succeed();
    }

    /**
     * A load balancer with an item storage on its first row and a liquid exporter on its second: water passes the
     * first row over like a device of another kind (the row is not marked as unreachable or full), and reaches the second.
     */
    public static void balancerPassesOtherKindOver(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.BALANCER_CARD.get()));
        var importer = bench.liquidImporter(2, "192.168.1.20", TransportBench.air());
        importer.setBuffer(WATER, 1_000);
        importer.setTarget(bench.player, ip("192.168.1.10"), 1);
        bench.liquidExporter(3, "192.168.1.21", Blocks.CAULDRON);
        var balancer = pc.loadBalancer(1);
        balancer.setDestination(0, Endpoint.of(ip("192.168.1.10"), 0));
        balancer.setDestination(1, Endpoint.of(ip("192.168.1.21"), 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(fullOfWater(test, bench.behind(3)), "The water reaches the exporter"))
                .thenExecute(() -> {
                    test.assertTrue(balancer.state(0) == null, "Taking no liquid is no trouble with the row: " + balancer.state(0));
                    test.assertTrue(balancer.sent(0) == 0 && balancer.sent(1) == 1 && pc.storage(0).isEmpty(), "Only the second row took it");
                })
                .thenSucceed();
    }

    /**
     * A tank that gives two buckets at a time and takes nothing back, and a pipe that fills the importer's buffer with
     * lava the moment the water leaves the tank: the water goes into the buffer as it leaves, so the pipe finds the
     * buffer taken, and no water is lost (one bucket is sent, the other waits in the buffer).
     */
    public static void importerLosesNoLiquid(GameTestHelper test) {
        var pipeOn = new boolean[1];
        var buffer = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 4_000);
        var tank = new net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler(1, 8_000) {
            @Override public int extract(int index, FluidResource resource, int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext tx) {
                amount = amount / 2_000 * 2_000;
                return amount <= 0 ? 0 : super.extract(index, resource, amount, tx);
            }
            @Override public int insert(int index, FluidResource resource, int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext tx) { return 0; }
            @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
                if (!pipeOn[0]) return;
                try (var tx = net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()) {
                    buffer.insert(0, LAVA, 4_000, tx);
                    tx.commit();
                }
            }
        };
        tank.set(0, WATER, 4_000);
        pipeOn[0] = true;
        var received = new int[1];
        var receiver = new com.asagistudio.caac.network.transfer.DataReceiver() {
            @Override public boolean hasRoom(ItemStack item) { return false; }
            @Override public void receive(ItemStack item) {}
            @Override public boolean takesItems() { return false; }
            @Override public boolean takesLiquids() { return true; }
            @Override public int liquidRoom(FluidResource liquid, int most) { return most; }
            @Override public int receiveLiquid(FluidResource liquid, int most) { received[0] += most; return most; }
        };
        var taken = com.asagistudio.caac.block.transport.liquid.LiquidImporterBlockEntity.importFrom(tank, receiver, buffer);
        test.assertTrue(taken != null && taken.amount() == 2_000 && received[0] == 1_000, "Two buckets leave, one is sent: " + taken + ", " + received[0]);
        long water = tank.getAmountAsLong(0) + received[0] + (buffer.getResource(0).equals(WATER) ? buffer.getAmountAsLong(0) : 0);
        test.assertTrue(water == 4_000, "No water is lost: tank " + tank.getAmountAsLong(0) + ", sent " + received[0]
                + ", buffer " + buffer.getAmountAsLong(0) + " " + buffer.getResource(0));
        test.succeed();
    }
}
