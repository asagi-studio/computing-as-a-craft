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
        test.assertTrue(importer.pipeSlots(true).size() == com.asagistudio.caac.network.transfer.TransferSettings.BUFFER_SLOTS, "Pipes see the importer's one buffer slot");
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
        pc.storage(0).setItem(0, new ItemStack(Items.STONE, com.asagistudio.caac.network.transfer.TransferSettings.STORAGE_CAPACITY));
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
        transporter.setFilterMode(com.asagistudio.caac.network.transfer.FilterMode.LISTED);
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
        for (int i = 0; i < com.asagistudio.caac.network.transfer.TransferSettings.BUFFER_SLOTS * 64 + 12; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COBBLESTONE)), "It takes every item");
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
                    for (int i = 0; i < exporter.buffer().getContainerSize(); i++) exporter.buffer().setItem(i, new ItemStack(Items.COBBLESTONE, 16));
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

    private static int moved(net.minecraft.world.Container out, net.minecraft.world.item.Item item) { return count(out, item); }
    /** A transporter on port 1 of a High-Spec PC, from its storage on port 0 (dirt, iron, gold) to the storage on port 2. */
    private static com.asagistudio.caac.block.computer.pc.PcBlockEntity filterBench(TransportBench bench) {
        var pc = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()),
                new ItemStack(ModItems.CARD.get()));
        pc.storage(0).setItem(0, new ItemStack(Items.DIRT, 64));
        pc.storage(0).setItem(1, new ItemStack(Items.IRON_INGOT, 64));
        pc.storage(0).setItem(2, new ItemStack(Items.GOLD_INGOT, 64));
        pc.transporter(1).setFrom(Endpoint.of(ip("192.168.1.10"), 0));
        pc.transporter(1).setTo(Endpoint.of(ip("192.168.1.10"), 2));
        return pc;
    }

    /**
     * "Filter items only": the player swaps iron for gold through the terminal while the transporter runs, clearing the
     * slot with an empty hand first. While the filter is empty nothing moves; dirt never does.
     */
    public static void filterSwapWhileRunning(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = filterBench(bench);
        var transporter = pc.transporter(1);
        var player = bench.player;
        transporter.filter().setItem(0, new ItemStack(Items.IRON_INGOT));
        bench.near(pc);
        com.asagistudio.caac.menu.TransporterMenu.open(player, net.minecraft.network.chat.Component.literal("t"), pc, 1, p -> true, p -> {});
        var menu = (com.asagistudio.caac.menu.TransporterMenu) player.containerMenu;
        test.assertTrue(transporter.filterMode() == com.asagistudio.caac.network.transfer.FilterMode.ALL, "A new card sends everything");
        menu.edit(player, "mode", "", 0);
        test.assertTrue(transporter.filterMode() == com.asagistudio.caac.network.transfer.FilterMode.LISTED, "The button switches to filter items only");
        int[] ironBefore = new int[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(moved(pc.storage(2), Items.IRON_INGOT) >= 2, "Iron moves"))
                .thenExecute(() -> {
                    // An empty hand clears the iron: the filter is empty for a while.
                    menu.setCarried(ItemStack.EMPTY);
                    menu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                    test.assertTrue(transporter.filter().isEmpty(), "The filter is empty");
                    ironBefore[0] = moved(pc.storage(2), Items.IRON_INGOT);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    test.assertTrue(transporter.status() == TransferStatus.FILTER_EMPTY, "Filter empty: stopped: " + transporter.status());
                    test.assertTrue(moved(pc.storage(2), Items.DIRT) == 0 && moved(pc.storage(2), Items.GOLD_INGOT) == 0
                            && moved(pc.storage(2), Items.IRON_INGOT) == ironBefore[0], "Nothing moves while the filter is empty");
                    menu.setCarried(new ItemStack(Items.GOLD_INGOT));
                    menu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
                    menu.setCarried(ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> test.assertTrue(moved(pc.storage(2), Items.GOLD_INGOT) >= 2, "Gold moves"))
                .thenExecute(() -> test.assertTrue(moved(pc.storage(2), Items.DIRT) == 0, "No dirt ever moved"))
                .thenSucceed();
    }

    /** "Send everything" sends every kind, though the filter still holds iron (kept, not used). */
    public static void sendEverything(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = filterBench(bench);
        var transporter = pc.transporter(1);
        pc.storage(0).setItem(0, new ItemStack(Items.DIRT, 1));
        pc.storage(0).setItem(1, new ItemStack(Items.IRON_INGOT, 1));
        pc.storage(0).setItem(2, new ItemStack(Items.GOLD_INGOT, 1));
        transporter.filter().setItem(0, new ItemStack(Items.IRON_INGOT));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(moved(pc.storage(2), Items.DIRT) == 1 && moved(pc.storage(2), Items.IRON_INGOT) == 1
                        && moved(pc.storage(2), Items.GOLD_INGOT) == 1, "Every kind moves"))
                .thenExecute(() -> test.assertTrue(transporter.filter().getItem(0).is(Items.IRON_INGOT), "The filter keeps its iron"))
                .thenSucceed();
    }

    /** Cards saved before modes existed: a filter with items means only those, an empty one everything. */
    public static void oldFilterLoads(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = filterBench(bench);
        var registries = test.getLevel().registryAccess();
        java.util.function.Function<Boolean, com.asagistudio.caac.network.transfer.FilterMode> reload = withItem -> {
            pc.transporter(1).filter().setItem(0, withItem ? new ItemStack(Items.IRON_INGOT) : ItemStack.EMPTY);
            var tag = pc.saveWithFullMetadata(registries);
            var card = tag.getCompound("transporter_1").orElseThrow();
            test.assertTrue(card.contains("filter_mode"), "New saves keep the mode");
            card.remove("filter_mode");
            var loaded = (com.asagistudio.caac.block.computer.pc.PcBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                    pc.getBlockPos(), pc.getBlockState(), tag, registries);
            return loaded.transporter(1).filterMode();
        };
        test.assertTrue(reload.apply(true) == com.asagistudio.caac.network.transfer.FilterMode.LISTED, "A filter with items: filter items only");
        test.assertTrue(reload.apply(false) == com.asagistudio.caac.network.transfer.FilterMode.ALL, "An empty filter: send everything");
        test.succeed();
    }

    /** A plate saved with the old nine-slot buffer keeps what fits its one slot and drops the rest above itself: nothing is lost. */
    public static void oldBufferLoads(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var exporter = bench.exporter(2, "192.168.1.21", TransportBench.air());
        var registries = test.getLevel().registryAccess();
        var tag = exporter.saveWithFullMetadata(registries);
        var items = new net.minecraft.nbt.ListTag();
        for (int slot = 0; slot < 9; slot++) {
            var entry = new net.minecraft.nbt.CompoundTag();
            entry.putByte("Slot", (byte) slot);
            entry.putString("id", slot < 3 ? "minecraft:cobblestone" : "minecraft:diamond");
            entry.putInt("count", slot < 3 ? 64 : 2);
            items.add(entry);
        }
        var buffer = new net.minecraft.nbt.CompoundTag();
        buffer.put("Items", items);
        tag.put("buffer", buffer);
        exporter.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
        test.assertTrue(count(exporter.buffer(), Items.COBBLESTONE) == 64, "The first slot stays");
        test.startSequence()
                .thenWaitUntil(() -> {
                    var above = test.getEntities(EntityType.ITEM, new BlockPos(2, 2, 3), 1.5);
                    int diamonds = above.stream().filter(entity -> entity.getItem().is(Items.DIAMOND)).mapToInt(entity -> entity.getItem().getCount()).sum();
                    int cobblestone = above.stream().filter(entity -> entity.getItem().is(Items.COBBLESTONE)).mapToInt(entity -> entity.getItem().getCount()).sum();
                    test.assertTrue(diamonds == 12 && cobblestone == 128, "The other eight slots drop above it: " + diamonds + " diamonds, " + cobblestone + " cobblestone");
                })
                .thenSucceed();
    }

    /**
     * An importer and a terminal draw the LAN cables plugged into them on up to their body: the faces with a LAN cable
     * beside them turn on, others (the block behind, a fiber optic cable, nothing) stay off, and a pulled cable turns off.
     */
    public static void cablesReachSmallDevices(GameTestHelper test) {
        for (var block : java.util.List.of(ModBlocks.IMPORTER.get(), ModBlocks.TERMINAL.get())) {
            int y = block == ModBlocks.IMPORTER.get() ? 1 : 3;
            var pos = new BlockPos(1, y, 1);
            test.setBlock(pos.east(), Blocks.STONE);
            test.setBlock(pos, block.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.WEST));
            test.setBlock(pos.west(), ModBlocks.CABLE.get());
            test.setBlock(pos.south(), ModBlocks.CABLE.get());
            test.setBlock(pos.north(), ModBlocks.FIBER_CABLE.get());
            var state = test.getBlockState(pos);
            var sides = com.asagistudio.caac.block.CableSides.SIDES;
            test.assertTrue(state.getValue(sides.get(Direction.WEST)) && state.getValue(sides.get(Direction.SOUTH)),
                    block.getName().getString() + ": the cables in front and at the side reach it");
            test.assertFalse(state.getValue(sides.get(Direction.EAST)) || state.getValue(sides.get(Direction.NORTH))
                    || state.getValue(sides.get(Direction.UP)), block.getName().getString() + ": no cable drawn to the block behind or a fiber cable");
            test.setBlock(pos.south(), Blocks.AIR);
            test.assertFalse(test.getBlockState(pos).getValue(sides.get(Direction.SOUTH)), block.getName().getString() + ": a pulled cable is not drawn");
        }
        test.succeed();
    }

    /**
     * A terminal and an importer saved before they kept their cable faces load with none drawn; once loaded, they look
     * at the cables beside them by themselves, with no cable placed again.
     */
    public static void cableSidesAfterLoading(GameTestHelper test) {
        var sides = com.asagistudio.caac.block.CableSides.SIDES;
        var places = new java.util.ArrayList<BlockPos>();
        for (var block : java.util.List.of(ModBlocks.IMPORTER.get(), ModBlocks.TERMINAL.get())) {
            var pos = new BlockPos(1, block == ModBlocks.IMPORTER.get() ? 1 : 3, 1);
            test.setBlock(pos.east(), Blocks.STONE);
            test.setBlock(pos.south(), ModBlocks.CABLE.get());
            // As an old save loads it: the cable is there, the faces are not.
            var old = block.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.WEST);
            test.setBlock(pos, old);
            test.getLevel().setBlock(test.absolutePos(pos), com.asagistudio.caac.block.CableSides.none(old),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
            test.assertFalse(test.getBlockState(pos).getValue(sides.get(Direction.SOUTH)), "Loaded without the face");
            places.add(pos);
        }
        test.succeedWhen(() -> {
            for (var pos : places)
                test.assertTrue(test.getBlockState(pos).getValue(sides.get(Direction.SOUTH)), "The cable is drawn again at " + pos);
        });
    }

    /** Mirrored or turned in a structure, a terminal's and a plate's cable faces move with the block, at once. */
    public static void cableSidesMirrorAndRotate(GameTestHelper test) {
        var sides = com.asagistudio.caac.block.CableSides.SIDES;
        var facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
        for (var block : java.util.List.of(ModBlocks.IMPORTER.get(), ModBlocks.EXPORTER.get(), ModBlocks.TERMINAL.get())) {
            var state = block.defaultBlockState().setValue(facing, Direction.NORTH).setValue(sides.get(Direction.EAST), true);
            for (var mirror : net.minecraft.world.level.block.Mirror.values()) {
                var mirrored = state.mirror(mirror);
                test.assertTrue(mirrored.getValue(facing) == mirror.mirror(Direction.NORTH), "Facing mirrored by " + mirror);
                for (var face : Direction.values())
                    test.assertTrue(mirrored.getValue(sides.get(face)) == (face == mirror.mirror(Direction.EAST)),
                            block.getName().getString() + " mirrored by " + mirror + ": cable on " + face + " is " + mirrored.getValue(sides.get(face)));
            }
            for (var rotation : net.minecraft.world.level.block.Rotation.values()) {
                var turned = state.rotate(rotation);
                test.assertTrue(turned.getValue(facing) == rotation.rotate(Direction.NORTH), "Facing turned by " + rotation);
                for (var face : Direction.values())
                    test.assertTrue(turned.getValue(sides.get(face)) == (face == rotation.rotate(Direction.EAST)),
                            block.getName().getString() + " turned by " + rotation + ": cable on " + face);
            }
        }
        test.succeed();
    }
}
