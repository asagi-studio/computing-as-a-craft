package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferSpeed;
import com.asagistudio.caac.network.transfer.TransferStatus;
import com.asagistudio.caac.network.service.Service;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Integration tests of item transport: importers, exporters and the Simple Data Transporter on one powered LAN. */
public final class TransportGameTest {
    private TransportGameTest() {}

    private static int count(net.minecraft.world.Container container, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).is(item)) count += container.getItem(i).getCount();
        return count;
    }

    /** An importer on a chest sends the chest's items, and first what pipes pushed into its buffer, to a Simple Storage. */
    public static void importerToStorage(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.CARD.get()));
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 3));
        importer.buffer().setItem(0, new ItemStack(Items.DIAMOND));
        test.assertTrue(importer.pipeSlots(true).size() == 9, "Pipes see the importer's nine buffer slots");
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.assertTrue(importer.savedTarget().equals("192.168.1.10") && importer.savedApplicationPort() == 0, "The destination is kept");
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, importer), "The router powers the PC and the importer"))
                .thenWaitUntil(() -> test.assertTrue(pc.storage(0).getItem(0).is(Items.DIAMOND), "The buffer goes first"))
                .thenWaitUntil(() -> test.assertTrue(count(pc.storage(0), Items.COBBLESTONE) == 3 && chest.isEmpty(),
                        "Everything in the chest reaches the storage"))
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.IDLE, "Nothing left to send: " + importer.status()))
                .thenSucceed();
    }

    /** A full storage, a missing address, or an application that takes no items: the items stay in the chest. */
    public static void staysWithSender(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()));
        for (int i = 0; i < 54; i++) pc.storage(0).setItem(i, new ItemStack(Items.STONE, 64));
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 2));
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.FULL && importer.statusService().orElse(null) == Service.STORAGE,
                        "A full storage: " + importer.status()))
                .thenExecute(() -> {
                    test.assertTrue(count(chest, Items.COBBLESTONE) == 2, "The chest keeps its items while the storage is full");
                    importer.setTarget(bench.player, ip("192.168.1.99"), 0);
                })
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.UNREACHABLE, "No device there: " + importer.status()))
                .thenExecute(() -> importer.setTarget(bench.player, ip("192.168.1.10"), 1))
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.NOT_RECEIVER,
                        "A consumer reads its queue itself and takes no items: " + importer.status()))
                .thenExecute(() -> importer.setTarget(bench.player, ip("192.168.1.10"), 2))
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.NO_APP, "An empty port: " + importer.status()))
                .thenExecute(() -> test.assertTrue(count(chest, Items.COBBLESTONE) == 2, "Nothing ever left the chest"))
                .thenSucceed();
    }

    /** Storage → Data Transporter (filter: iron) → Exporter on a chest. Dirt stays; a transporter to a consumer port sends nothing. */
    public static void transporterToExporter(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()),
                new ItemStack(ModItems.CONSUMER_CARD.get()));
        var exporter = bench.exporter(2, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        pc.storage(0).setItem(0, new ItemStack(Items.DIRT, 2));
        pc.storage(0).setItem(1, new ItemStack(Items.IRON_INGOT, 3));
        var transporter = pc.transporter(1);
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.10"), 2));
        transporter.filter().setItem(0, new ItemStack(Items.IRON_INGOT));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(transporter.status() == TransferStatus.NOT_RECEIVER, "To a consumer port: " + transporter.status()))
                .thenExecute(() -> {
                    test.assertTrue(count(pc.storage(0), Items.IRON_INGOT) == 3, "Nothing leaves the storage for a consumer port");
                    transporter.setTo(Endpoint.of(ip("192.168.1.21"), 0));
                })
                .thenWaitUntil(() -> test.assertTrue(count(chest, Items.IRON_INGOT) == 3, "The iron reaches the chest through the exporter"))
                .thenExecute(() -> {
                    test.assertTrue(count(pc.storage(0), Items.DIRT) == 2, "The filter keeps the dirt in the storage");
                    test.assertTrue(exporter.buffer().isEmpty(), "The exporter put everything into the chest");
                })
                .thenSucceed();
    }

    /** Storage → Transporter → Simple Generator: coal goes into the fuel slot, an iron ingot stays in the storage. */
    public static void transporterToGenerator(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()));
        var generatorPos = new BlockPos(3, 1, 3);
        test.setBlock(generatorPos, ModBlocks.GENERATOR.get());
        var generator = test.getBlockEntity(generatorPos, GeneratorBlockEntity.class);
        generator.assign(bench.player, Direction.NORTH, java.util.Optional.of(ip("192.168.1.40")));
        pc.storage(0).setItem(0, new ItemStack(Items.IRON_INGOT, 1));
        pc.storage(0).setItem(1, new ItemStack(Items.COAL, 2));
        var transporter = pc.transporter(1);
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.40"), 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(pc.storage(0), Items.COAL) == 0, "The coal leaves the storage"))
                .thenExecute(() -> {
                    // The generator may already burn one; what is left and what burns add up to two.
                    test.assertTrue(generator.getItem(0).is(Items.COAL) || generator.core().burnLeft() > 0, "The coal reached the fuel slot");
                    test.assertTrue(count(pc.storage(0), Items.IRON_INGOT) == 1, "A generator takes no iron: it stays in the storage");
                })
                .thenWaitUntil(() -> test.assertTrue(transporter.status() == TransferStatus.FULL, "The iron waits: " + transporter.status()))
                .thenSucceed();
    }

    /** At 0 items a second a transporter takes nothing out and says it is stopped. */
    public static void transporterStopped(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()),
                new ItemStack(ModItems.CARD.get()));
        pc.storage(0).setItem(0, new ItemStack(Items.IRON_INGOT, 4));
        var transporter = pc.transporter(1);
        test.assertTrue(transporter.speed() == TransferSpeed.SIMPLE_MAX, "A new card starts at 2.5 a second");
        transporter.setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        transporter.setTo(Endpoint.of(ip("192.168.1.10"), 2));
        transporter.setSpeed(TransferSpeed.STOPPED);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc), "The PC runs"))
                .thenIdle(60)
                .thenExecute(() -> {
                    test.assertTrue(transporter.status() == TransferStatus.STOPPED, "Stopped: " + transporter.status());
                    test.assertTrue(count(pc.storage(0), Items.IRON_INGOT) == 4 && pc.storage(2).isEmpty(), "Nothing moved");
                    transporter.setSpeed(TransferSpeed.STOPPED.faster());
                })
                .thenWaitUntil(() -> test.assertTrue(count(pc.storage(2), Items.IRON_INGOT) == 1, "At 0.5 a second it moves again"))
                .thenSucceed();
    }

    /** An exporter takes everything: what its buffer cannot hold drops on top of it, and it counts what dropped. */
    public static void exporterOverflow(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var exporter = bench.exporter(2, "192.168.1.21", TransportBench.air());
        var receiver = exporter.receiver(0).orElseThrow();
        test.assertFalse(receiver.keepsData(), "An exporter turns data back into items");
        for (int i = 0; i < 9 * 64 + 12; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COBBLESTONE)), "It takes every item");
        test.assertTrue(exporter.dropped() == 12, "Twelve dropped: " + exporter.dropped());
        test.assertTrue(exporter.receiver(1).isEmpty(), "The Simple exporter receives on port 0 only");
        test.startSequence()
                .thenWaitUntil(() -> {
                    int above = test.getEntities(EntityType.ITEM, new BlockPos(2, 2, 3), 1.5).stream()
                            .mapToInt(entity -> entity.getItem().getCount()).sum();
                    test.assertTrue(above == 12, "The overflow lies above the exporter: " + above);
                })
                .thenWaitUntil(() -> test.assertTrue(exporter.status() == TransferStatus.NO_BLOCK, "Nothing behind it: " + exporter.status()))
                .thenSucceed();
    }

    /** Without power the importer does nothing: the router has an empty battery. */
    public static void noPower(GameTestHelper test) {
        var bench = new TransportBench(test, 4, false);
        var pc = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.CARD.get()));
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 2));
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    test.assertTrue(importer.status() == TransferStatus.NO_POWER, "No power: " + importer.status());
                    test.assertTrue(count(chest, Items.COBBLESTONE) == 2 && pc.storage(0).isEmpty(), "Nothing moved");
                })
                .thenSucceed();
    }

    /** An importer sends to a Simple Generator, which runs no application: empty or with coal, nothing breaks. */
    public static void importerToGenerator(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        var generatorPos = new BlockPos(3, 1, 3);
        test.setBlock(generatorPos, ModBlocks.GENERATOR.get());
        var generator = test.getBlockEntity(generatorPos, GeneratorBlockEntity.class);
        generator.assign(bench.player, Direction.NORTH, java.util.Optional.of(ip("192.168.1.40")));
        importer.setTarget(bench.player, ip("192.168.1.40"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(importer), "The importer runs"))
                .thenIdle(24)
                .thenExecute(() -> {
                    test.assertTrue(importer.status() == TransferStatus.IDLE && importer.statusService().isEmpty(),
                            "Nothing to send, and a generator names no application: " + importer.status());
                    chest.setItem(0, new ItemStack(Items.COAL));
                })
                .thenWaitUntil(() -> test.assertTrue(chest.isEmpty()
                        && (generator.getItem(0).is(Items.COAL) || generator.core().burnLeft() > 0), "The coal reaches the fuel slot"))
                .thenSucceed();
    }

    /** Cutting the cable stops an exporter at once, though its lamp may stay lit for a few seconds. */
    public static void exporterCableCut(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var exporter = bench.exporter(2, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        int[] before = new int[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(exporter), "The exporter runs"))
                .thenExecute(() -> {
                    for (int i = 0; i < 9; i++) exporter.buffer().setItem(i, new ItemStack(Items.COBBLESTONE, 16));
                })
                .thenWaitUntil(() -> test.assertTrue(count(chest, Items.COBBLESTONE) >= 2, "With power it puts items in"))
                .thenExecute(() -> {
                    test.setBlock(new BlockPos(2, 1, TransportBench.CABLE_Z), Blocks.AIR);
                    before[0] = count(chest, Items.COBBLESTONE);
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    test.assertTrue(count(chest, Items.COBBLESTONE) == before[0],
                            "Nothing more goes in once the cable is cut: " + before[0] + " -> " + count(chest, Items.COBBLESTONE));
                    test.assertTrue(exporter.status() == TransferStatus.NO_POWER, "No power: " + exporter.status());
                })
                .thenSucceed();
    }

    /** Idle plates do not search the network: an empty exporter and an importer with nothing to send never ask for power. */
    public static void idlePlatesStayQuiet(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.CARD.get()));
        var importer = bench.importer(2, "192.168.1.20", Blocks.CHEST);
        var exporter = bench.exporter(3, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(2), ChestBlockEntity.class);
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, importer, exporter), "Everything runs"))
                .thenIdle(40)
                .thenExecute(() -> {
                    test.assertTrue(importer.supplyChecks() == 0 && exporter.supplyChecks() == 0,
                            "No search while idle: importer " + importer.supplyChecks() + ", exporter " + exporter.supplyChecks());
                    test.assertTrue(importer.status() == TransferStatus.IDLE && exporter.status() == TransferStatus.IDLE, "Both idle");
                    chest.setItem(0, new ItemStack(Items.COBBLESTONE));
                    exporter.buffer().setItem(0, new ItemStack(Items.COBBLESTONE));
                })
                .thenWaitUntil(() -> test.assertTrue(pc.storage(0).getItem(0).is(Items.COBBLESTONE)
                        && count(test.getBlockEntity(bench.behind(3), ChestBlockEntity.class), Items.COBBLESTONE) == 1,
                        "With an item each, both move it"))
                .thenExecute(() -> test.assertTrue(importer.supplyChecks() > 0 && exporter.supplyChecks() > 0,
                        "They ask for power before they move"))
                .thenSucceed();
    }
}
