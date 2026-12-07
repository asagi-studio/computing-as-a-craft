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
                    for (int slot = 0; slot < LiquidStorage.SLOTS; slot++) pc.liquids(1).set(slot, LAVA, LiquidStorage.SLOT_MB);
                    liquid.setTarget(bench.player, ip("192.168.1.10"), 1);
                })
                .thenWaitUntil(() -> test.assertTrue(liquid.status() == TransferStatus.FULL, "A storage full of lava takes no water: " + liquid.status()))
                .thenExecute(() -> test.assertTrue(liquid.bufferAmount() == 2_000, "The water still stays"))
                .thenSucceed();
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
}
