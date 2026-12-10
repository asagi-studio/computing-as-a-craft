package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.GameTestPlayers;
import com.asagistudio.caac.TestPower;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.generator.GeneratorBlockEntity;
import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.block.terminal.TerminalBlockEntity;
import com.asagistudio.caac.block.transport.exporter.ItemExporterBlockEntity;
import com.asagistudio.caac.block.transport.importer.ItemImporterBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.menu.LoadBalancerMenu;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.balance.BalancedTransfer;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import com.asagistudio.caac.menu.StorageMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Integration tests of the Simple Load Balancer: it shares items out in turn and passes over what cannot take them. */
public final class LoadBalancerGameTest {
    private LoadBalancerGameTest() {}

    private static int count(Container container, Item item) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).is(item)) count += container.getItem(i).getCount();
        return count;
    }
    private static Endpoint at(String ip, int port) { return Endpoint.of(ip(ip), port); }
    private static ItemStack card(Item card) { return new ItemStack(card); }
    private static void fill(Container container, Item item) {
        for (int i = 0; i < container.getContainerSize(); i++) container.setItem(i, new ItemStack(item, item.getDefaultMaxStackSize()));
    }
    /** Fills a Simple Storage to its 6,912 items. */
    private static void fill(com.asagistudio.caac.application.ItemStorage storage, Item item) {
        storage.setItem(0, new ItemStack(item, com.asagistudio.caac.network.transfer.TransferSettings.STORAGE_CAPACITY));
    }

    /**
     * A plate at {@code pos} facing {@code facing}, stuck to {@code behind} on its other side. Tests sit 6 blocks apart
     * along x and 8 along z, so everything here stays within x 0 to 4 and z 0 to 6, clear of the neighbours.
     */
    private static <T extends TransportPlateEntity> T plate(TransportBench bench, net.minecraft.world.level.block.Block plate, Class<T> type,
                                                          BlockPos pos, Direction facing, String ip, net.minecraft.world.level.block.Block behind) {
        var test = bench.test;
        test.setBlock(pos.relative(facing.getOpposite()), behind);
        test.setBlock(pos, plate.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, facing));
        var entity = test.getBlockEntity(pos, type);
        if (ip != null) entity.assign(bench.player, facing, Optional.of(ip(ip)));
        return entity;
    }

    /**
     * Eight exporters on barrels, 192.168.1.21 to .28: four south of the bench's cable at x = 1 to 4, four more above
     * them on a second cable at y = 2. The High-Spec PC at x = 1 runs the CraftMQ (port 0), the consumer (1) and the
     * balancer (2).
     */
    private record Line(TransportBench bench, PcBlockEntity pc, List<ItemExporterBlockEntity> exporters, List<Container> chests) {}
    private static Line line(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        for (int x = 1; x <= 4; x++) test.setBlock(new BlockPos(x, 2, TransportBench.CABLE_Z), ModBlocks.CABLE.get());
        var pc = bench.pc(1, true, "192.168.1.10", card(ModItems.CRAFTMQ_CARD.get()), card(ModItems.CONSUMER_CARD.get()),
                card(ModItems.BALANCER_CARD.get()));
        var exporters = new ArrayList<ItemExporterBlockEntity>();
        var chests = new ArrayList<Container>();
        for (int i = 0; i < 8; i++) {
            var pos = new BlockPos(1 + i % 4, 1 + i / 4, 3);
            exporters.add(plate(bench, ModBlocks.EXPORTER.get(), ItemExporterBlockEntity.class, pos, Direction.NORTH, "192.168.1." + (21 + i), Blocks.BARREL));
            chests.add(test.getBlockEntity(pos.south(), BarrelBlockEntity.class));
            pc.loadBalancer(2).setDestination(i, at("192.168.1." + (21 + i), 0));
        }
        var consumer = pc.consumer(1);
        consumer.setSource(at("192.168.1.10", 0));
        consumer.routeItems().setItem(0, new ItemStack(Items.COBBLESTONE));
        consumer.setDestination(0, at("192.168.1.10", 2));
        return new Line(bench, pc, exporters, chests);
    }
    private static void queue(PcBlockEntity pc, int count) {
        for (int i = 0; i < count; i++) pc.queue(0).receiver.offer(new ItemStack(Items.COBBLESTONE));
    }

    /** Consumer → balancer → eight exporters: two each; with one full, the other seven go on and nothing drops. */
    public static void consumerSharesOut(GameTestHelper test) {
        var line = line(test);
        queue(line.pc(), 16);
        test.startSequence()
                .thenWaitUntil(() -> {
                    for (var chest : line.chests()) test.assertTrue(count(chest, Items.COBBLESTONE) == 2, "Two cobblestone in every chest");
                })
                .thenExecute(() -> {
                    for (int i = 0; i < 8; i++) test.assertTrue(line.pc().loadBalancer(2).sent(i) == 2, "Each row counts two");
                    // The third exporter is full: its buffer and its chest.
                    fill(line.chests().get(2), Items.STONE);
                    fill(line.exporters().get(2).buffer(), Items.STONE);
                    queue(line.pc(), 14);
                })
                .thenWaitUntil(() -> {
                    for (int i = 0; i < 8; i++) if (i != 2)
                        test.assertTrue(count(line.chests().get(i), Items.COBBLESTONE) == 4, "The other seven get two more each");
                })
                .thenExecute(() -> {
                    test.assertTrue(line.pc().queue(0).topic().isEmpty(), "Nothing waits");
                    test.assertTrue(line.exporters().stream().allMatch(e -> e.dropped() == 0), "Nothing drops");
                    test.assertTrue(line.pc().loadBalancer(2).state(2) == TransferStatus.FULL, "The full row says so: "
                            + line.pc().loadBalancer(2).state(2));
                })
                .thenSucceed();
    }

    /** All eight full: the consumer takes nothing out of the CraftMQ, and nothing drops. */
    public static void allFullConsumerWaits(GameTestHelper test) {
        var line = line(test);
        for (int i = 0; i < 8; i++) {
            fill(line.chests().get(i), Items.STONE);
            fill(line.exporters().get(i).buffer(), Items.STONE);
        }
        queue(line.pc(), 5);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(line.pc().consumer(1).status() == TransferStatus.FULL,
                        "The consumer waits: " + line.pc().consumer(1).status()))
                .thenIdle(40)
                .thenExecute(() -> {
                    test.assertTrue(line.pc().queue(0).lagUnits() == 5, "The events stay in the CraftMQ: " + line.pc().queue(0).lagUnits());
                    test.assertTrue(line.exporters().stream().allMatch(e -> e.dropped() == 0), "Nothing drops");
                    line.chests().get(5).clearContent();
                    line.exporters().get(5).buffer().clearContent();
                })
                .thenWaitUntil(() -> test.assertTrue(line.pc().queue(0).topic().isEmpty(), "With room at one, all go there: " + line.pc().queue(0).lagUnits() + " " + line.pc().consumer(1).status() + " " + line.exporters().get(5).buffer().getItem(0) + " " + line.pc().loadBalancer(2).state(5)))
                .thenExecute(() -> test.assertTrue(line.exporters().get(5).dropped() == 0, "Still nothing drops"))
                .thenSucceed();
    }

    /** A transporter and an importer send to a balancer whose storages are full: their items stay where they are. */
    public static void sendersKeepItems(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", card(ModItems.CARD.get()), card(ModItems.TRANSPORTER_CARD.get()),
                card(ModItems.BALANCER_CARD.get()));
        var b = bench.pc(2, true, "192.168.1.11", card(ModItems.CARD.get()), card(ModItems.CARD.get()));
        fill(b.storage(0), Items.STONE);
        fill(b.storage(1), Items.STONE);
        a.loadBalancer(2).setDestination(0, at("192.168.1.11", 0));
        a.loadBalancer(2).setDestination(1, at("192.168.1.11", 1));
        a.storage(0).setItem(0, new ItemStack(Items.COAL, 3));
        a.transporter(1).setFrom(at("192.168.1.10", 0));
        a.transporter(1).setTo(at("192.168.1.10", 2));
        var importer = bench.importer(4, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(4), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COAL, 3));
        importer.setTarget(bench.player, ip("192.168.1.10"), 2);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(a.transporter(1).status() == TransferStatus.FULL
                        && importer.status() == TransferStatus.FULL, "Both wait: " + a.transporter(1).status() + " " + importer.status() + " lit=" + TransportBench.lit(a, b, importer) + " rows=" + a.loadBalancer(2).state(0) + "," + a.loadBalancer(2).state(1)))
                .thenIdle(20)
                .thenExecute(() -> test.assertTrue(count(a.storage(0), Items.COAL) == 3 && count(chest, Items.COAL) == 3,
                        "The coal stays with the senders"))
                .thenExecute(() -> b.storage(1).setItem(0, ItemStack.EMPTY))
                .thenWaitUntil(() -> test.assertTrue(count(b.storage(1), Items.COAL) == 6, "With room behind it, the balancer takes it all"))
                .thenSucceed();
    }

    /** Breaking a PC that runs a balancer drops its card and nothing else; taking the card out keeps its rows. */
    public static void breakDropsNothing(GameTestHelper test) {
        var bench = new TransportBench(test, 3);
        var pc = bench.pc(1, false, "192.168.1.10", card(ModItems.BALANCER_CARD.get()));
        pc.loadBalancer(0).setDestination(3, at("192.168.1.11", 2));
        pc.card().removeItem(0, 1);
        var saved = (PcBlockEntity) BlockEntity.loadStatic(pc.getBlockPos(), pc.getBlockState(),
                pc.saveWithFullMetadata(test.getLevel().registryAccess()), test.getLevel().registryAccess());
        test.assertTrue(saved != null && saved.loadBalancer(0).destination(3).label().equals("192.168.1.11:2"),
                "The rows are saved, card or not");
        pc.card().setItem(0, card(ModItems.BALANCER_CARD.get()));
        test.destroyBlock(new BlockPos(1, 1, 1));
        test.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    var drops = test.getEntities(EntityType.ITEM, new BlockPos(1, 1, 1), 2);
                    test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(ModItems.BALANCER_CARD.get()),
                            "Only the card drops: " + drops.stream().map(e -> e.getItem().toString()).toList());
                })
                .thenSucceed();
    }

    /**
     * A transporter takes from a balancer in front of three storages: one item from each in turn. The balancer's other
     * rows (an exporter, a CraftMQ) are passed over when taking.
     */
    public static void transporterTakesInTurn(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.TRANSPORTER_CARD.get()),
                card(ModItems.CARD.get()));
        var b = bench.pc(2, true, "192.168.1.11", card(ModItems.CARD.get()), card(ModItems.CARD.get()), card(ModItems.CARD.get()));
        var c = bench.pc(3, false, "192.168.1.12", card(ModItems.CRAFTMQ_CARD.get()));
        bench.exporter(4, "192.168.1.21", Blocks.CHEST);
        var lb = a.loadBalancer(0);
        lb.setDestination(0, at("192.168.1.21", 0));
        for (int port = 0; port < 3; port++) {
            b.storage(port).setItem(0, new ItemStack(Items.COAL, 4));
            lb.setDestination(1 + port * 2, at("192.168.1.11", port));
        }
        lb.setDestination(2, at("192.168.1.12", 0));
        c.queue(0).receiver.offer(new ItemStack(Items.COAL));
        a.transporter(1).setFrom(at("192.168.1.10", 0));
        a.transporter(1).setTo(at("192.168.1.10", 2));
        test.startSequence()
                .thenWaitUntil(() -> {
                    int moved = count(a.storage(2), Items.COAL);
                    test.assertTrue(moved == 3, "Three moved: " + moved + " " + a.transporter(1).status() + " lit=" + TransportBench.lit(a, b, c) + " b=" + count(b.storage(0), Items.COAL) + count(b.storage(1), Items.COAL) + count(b.storage(2), Items.COAL) + " rows=" + lb.state(0) + lb.state(1) + lb.state(2) + lb.state(3) + lb.state(5));
                    for (int port = 0; port < 3; port++)
                        test.assertTrue(count(b.storage(port), Items.COAL) == 3, "One from each storage in turn");
                })
                .thenWaitUntil(() -> test.assertTrue(count(a.storage(2), Items.COAL) == 12, "All twelve come out"))
                .thenIdle(20)
                .thenExecute(() -> {
                    test.assertTrue(c.queue(0).lagUnits() == 1, "The CraftMQ row is not taken from");
                    test.assertTrue(a.transporter(1).status() == TransferStatus.IDLE, "All empty: nothing to send, " + a.transporter(1).status());
                })
                .thenSucceed();
    }

    /** Behind a row, another balancer whose storages are both full: the row is passed over, the other gets everything. */
    public static void nestedAllFullSkipped(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var outer = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.BALANCER_CARD.get()),
                card(ModItems.CARD.get()));
        var full = bench.pc(2, true, "192.168.1.11", card(ModItems.CARD.get()), card(ModItems.CARD.get()));
        fill(full.storage(0), Items.STONE);
        fill(full.storage(1), Items.STONE);
        outer.loadBalancer(1).setDestination(0, at("192.168.1.11", 0));
        outer.loadBalancer(1).setDestination(1, at("192.168.1.11", 1));
        outer.loadBalancer(0).setDestination(0, at("192.168.1.10", 1));
        outer.loadBalancer(0).setDestination(1, at("192.168.1.10", 2));
        var importer = bench.importer(4, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(4), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COAL, 4));
        importer.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(outer.storage(2), Items.COAL) == 4, "All four go to the storage beside it"))
                .thenExecute(() -> {
                    test.assertTrue(outer.loadBalancer(0).state(0) == TransferStatus.FULL, "The inner balancer's row says full: "
                            + outer.loadBalancer(0).state(0));
                    test.assertTrue(outer.loadBalancer(0).sent(0) == 0 && outer.loadBalancer(0).sent(1) == 4, "Only the second row sent");
                })
                .thenSucceed();
    }

    /**
     * One balancer, rows of every kind: a storage, a CraftMQ, an exporter and a generator take items in turn; a DHCP
     * server and an importer take none and are passed over, and the screen tells they are not used.
     */
    public static void mixedRows(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.CARD.get()),
                card(ModItems.CRAFTMQ_CARD.get()));
        var b = bench.pc(2, false, "192.168.1.11", card(ModItems.DHCP_CARD.get()));
        test.setBlock(new BlockPos(3, 1, 1), ModBlocks.GENERATOR.get());
        var generator = test.getBlockEntity(new BlockPos(3, 1, 1), GeneratorBlockEntity.class);
        generator.assign(bench.player, Direction.SOUTH, Optional.of(ip("192.168.1.12")));
        var exporter = bench.exporter(4, "192.168.1.21", Blocks.CHEST);
        var exportChest = test.getBlockEntity(bench.behind(4), ChestBlockEntity.class);
        // The importer in a row sits north of the cable, stuck to nothing; the one that sends, on a barrel beside the exporter's chest.
        var rowImporter = plate(bench, ModBlocks.IMPORTER.get(), ItemImporterBlockEntity.class, new BlockPos(4, 1, 1), Direction.SOUTH,
                "192.168.1.22", Blocks.AIR);
        var sender = bench.importer(3, "192.168.1.23", Blocks.BARREL);
        var chest = test.getBlockEntity(bench.behind(3), BarrelBlockEntity.class);
        var lb = a.loadBalancer(0);
        lb.setDestination(0, at("192.168.1.10", 1));
        lb.setDestination(1, at("192.168.1.11", 0));
        lb.setDestination(2, at("192.168.1.10", 2));
        lb.setDestination(3, at("192.168.1.22", 0));
        lb.setDestination(4, at("192.168.1.21", 0));
        lb.setDestination(5, at("192.168.1.12", 0));
        chest.setItem(0, new ItemStack(Items.COAL, 8));
        sender.setTarget(bench.player, ip("192.168.1.10"), 0);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(chest, Items.COAL) == 0, "All eight coal are sent"))
                .thenIdle(20)
                .thenExecute(() -> {
                    test.assertTrue(count(a.storage(1), Items.COAL) == 2, "Two in the storage");
                    test.assertTrue(a.queue(2).lagUnits() == 2, "Two in the CraftMQ");
                    test.assertTrue(count(exportChest, Items.COAL) + count(exporter.buffer(), Items.COAL) == 2, "Two through the exporter");
                    test.assertTrue(lb.sent(5) == 2, "Two in the generator");
                    test.assertTrue(lb.sent(1) == 0 && lb.sent(3) == 0 && rowImporter.buffer().isEmpty(), "None to DHCP or the importer");
                    test.assertTrue(BalancedTransfer.check(a, 0, lb.destination(1)) == TransferStatus.NOT_RECEIVER
                            && BalancedTransfer.check(a, 0, lb.destination(3)) == TransferStatus.NOT_RECEIVER, "The screen says they are not used");
                    test.assertTrue(BalancedTransfer.check(a, 0, lb.destination(0)) == null, "The storage row is fine");
                })
                .thenSucceed();
    }

    /** Two balancers that name each other: the loop is found and shown, and items still go to the storage beside it. */
    public static void loopShown(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.BALANCER_CARD.get()),
                card(ModItems.CARD.get()));
        a.loadBalancer(0).setDestination(0, at("192.168.1.10", 1));
        a.loadBalancer(0).setDestination(1, at("192.168.1.10", 2));
        a.loadBalancer(1).setDestination(0, at("192.168.1.10", 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(a), "The PC runs"))
                .thenExecute(() -> {
                    test.assertTrue(BalancedTransfer.check(a, 0, a.loadBalancer(0).destination(0)) == TransferStatus.LOOP,
                            "The loop is found: " + BalancedTransfer.check(a, 0, a.loadBalancer(0).destination(0)));
                    var receiver = a.receiver(0).orElseThrow();
                    for (int i = 0; i < 4; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "The balancer takes coal");
                    test.assertTrue(count(a.storage(2), Items.COAL) == 4, "All of it reaches the storage");
                    test.assertTrue(a.loadBalancer(1).state(0) == TransferStatus.LOOP, "The row that leads back says loop: " + a.loadBalancer(1).state(0));
                })
                .thenSucceed();
    }

    /**
     * A's only row leads to B, whose rows are A again and a storage. Items go by the storage, so A's screen shows its
     * row sending and counts it; the loop is shown on B's screen, on B's row back to A.
     */
    public static void loopBehindASoundRow(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var pc = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.BALANCER_CARD.get()),
                card(ModItems.CARD.get()));
        pc.loadBalancer(0).setDestination(0, at("192.168.1.10", 1));
        pc.loadBalancer(1).setDestination(0, at("192.168.1.10", 0));
        pc.loadBalancer(1).setDestination(1, at("192.168.1.10", 2));
        var player = bench.player;
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc), "The PC runs"))
                .thenExecute(() -> {
                    var receiver = pc.receiver(0).orElseThrow();
                    for (int i = 0; i < 3; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "A takes coal");
                    test.assertTrue(count(pc.storage(2), Items.COAL) == 3, "All of it reaches the storage");
                    bench.near(pc);
                    LoadBalancerMenu.open(player, net.minecraft.network.chat.Component.literal("A"), pc, 0, p -> true, p -> {}, (p, row) -> {});
                    var a = (LoadBalancerMenu) player.containerMenu;
                    test.assertTrue(a.reason(0).isEmpty(), "A's row is not all loop: " + a.reason(0));
                    test.assertTrue(a.sent(0) == 3, "A's row counts what it sent: " + a.sent(0));
                    LoadBalancerMenu.open(player, net.minecraft.network.chat.Component.literal("B"), pc, 1, p -> true, p -> {}, (p, row) -> {});
                    var b = (LoadBalancerMenu) player.containerMenu;
                    test.assertTrue(b.reason(0).equals(Optional.of(TransferStatus.LOOP)), "B's row back to A loops: " + b.reason(0));
                    test.assertTrue(b.reason(1).isEmpty() && b.sent(1) == 3, "B's storage row sends");
                    player.closeContainer();
                })
                .thenSucceed();
    }

    /**
     * E's first row is a long way to X (fourteen balancers, so X stands sixteen deep and Y behind it would be a
     * seventeenth); its second row goes to X at once. X, cut off on the long way, still serves by the short one.
     */
    public static void shortWayAfterTooDeep(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        for (int x = 1; x <= 4; x++) test.setBlock(new BlockPos(x, 2, TransportBench.CABLE_Z), ModBlocks.CABLE.get());
        // Seventeen balancers on six High-Spec PCs (four at y = 1, two at y = 2), and a storage on a seventh.
        var pcs = new ArrayList<PcBlockEntity>();
        for (int i = 0; i < 7; i++) {
            var pos = new BlockPos(1 + i % 4, 1 + i / 4, 1);
            test.setBlock(pos, ModBlocks.HIGH_SPEC_PC.get());
            var pc = test.getBlockEntity(pos, PcBlockEntity.class);
            pc.assign(bench.player, Direction.SOUTH, Optional.of(ip("192.168.1." + (10 + i))));
            for (int port = 0; port < 3; port++) pc.card().setItem(port, card(i < 6 ? ModItems.BALANCER_CARD.get() : ModItems.CARD.get()));
            pcs.add(pc);
        }
        java.util.function.IntFunction<Endpoint> lb = k -> at("192.168.1." + (10 + k / 3), k % 3);
        java.util.function.BiConsumer<Integer, Endpoint[]> rows = (k, to) -> {
            for (int row = 0; row < to.length; row++) pcs.get(k / 3).loadBalancer(k % 3).setDestination(row, to[row]);
        };
        // c0..c13 are balancers 0 to 13, X is 14, Y 15 and E 16.
        for (int k = 0; k < 13; k++) rows.accept(k, new Endpoint[] {lb.apply(k + 1)});
        rows.accept(13, new Endpoint[] {lb.apply(14)});
        rows.accept(14, new Endpoint[] {lb.apply(15)});
        rows.accept(15, new Endpoint[] {at("192.168.1.16", 0)});
        rows.accept(16, new Endpoint[] {lb.apply(0), lb.apply(14)});
        var e = pcs.get(5);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pcs.toArray(PcBlockEntity[]::new)), "Every PC runs"))
                .thenExecute(() -> {
                    var receiver = e.receiver(1).orElseThrow();
                    for (int i = 0; i < 2; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "E takes coal by the short way");
                    test.assertTrue(count(pcs.get(6).storage(0), Items.COAL) == 2, "The storage behind Y gets it");
                    test.assertTrue(e.loadBalancer(1).sent(1) == 2 && e.loadBalancer(1).sent(0) == 0, "Only the short row sent");
                    test.assertTrue(e.loadBalancer(1).state(0) == TransferStatus.TOO_DEEP, "The long row is too deep: " + e.loadBalancer(1).state(0));
                })
                .thenSucceed();
    }

    /**
     * The entrance's first row leads into A, B, C, D (every row of A on B, of B on C, of C on D, and D back to A); its
     * second row is E, in front of a storage with room. The loop is asked once, and E serves, send after send.
     */
    public static void loopInFirstRowLeavesNext(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var one = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.BALANCER_CARD.get()),
                card(ModItems.BALANCER_CARD.get()));
        var two = bench.pc(2, true, "192.168.1.11", card(ModItems.BALANCER_CARD.get()), card(ModItems.BALANCER_CARD.get()),
                card(ModItems.BALANCER_CARD.get()));
        var store = bench.pc(3, false, "192.168.1.12", card(ModItems.CARD.get()));
        // Entrance 10:0, A 10:1, B 10:2, C 11:0, D 11:1, E 11:2.
        var entrance = one.loadBalancer(0);
        entrance.setDestination(0, at("192.168.1.10", 1));
        entrance.setDestination(1, at("192.168.1.11", 2));
        for (int row = 0; row < 8; row++) {
            one.loadBalancer(1).setDestination(row, at("192.168.1.10", 2));
            one.loadBalancer(2).setDestination(row, at("192.168.1.11", 0));
            two.loadBalancer(0).setDestination(row, at("192.168.1.11", 1));
        }
        two.loadBalancer(1).setDestination(0, at("192.168.1.10", 1));
        two.loadBalancer(2).setDestination(0, at("192.168.1.12", 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(one, two, store), "Every PC runs"))
                .thenExecute(() -> {
                    var receiver = one.receiver(0).orElseThrow();
                    for (int i = 0; i < 2; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "The entrance takes coal by E");
                    test.assertTrue(count(store.storage(0), Items.COAL) == 2, "The storage behind E gets it");
                    test.assertTrue(entrance.sent(0) == 0 && entrance.sent(1) == 2, "Only E's row sent");
                    test.assertTrue(entrance.state(0) == TransferStatus.LOOP, "The first row loops: " + entrance.state(0));
                })
                .thenSucceed();
    }

    /**
     * The entrance's first row is LB1, its second LB10. LB1 to LB9 point their eight rows at the other eight; LB10's one
     * row is a storage with room. Ways through the mesh are without end, yet the request finds LB10, send after send.
     */
    public static void meshInFirstRowLeavesNext(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        test.setBlock(new BlockPos(1, 2, TransportBench.CABLE_Z), ModBlocks.CABLE.get());
        // Eleven balancers on four High-Spec PCs at y = 1: k = 0 is the entrance, 1 to 9 the mesh, 10 is LB10.
        var pcs = new ArrayList<PcBlockEntity>();
        for (int i = 0; i < 4; i++) {
            var pc = bench.pc(1 + i, true, "192.168.1." + (10 + i), card(ModItems.BALANCER_CARD.get()),
                    card(ModItems.BALANCER_CARD.get()), card(ModItems.BALANCER_CARD.get()));
            pcs.add(pc);
        }
        test.setBlock(new BlockPos(1, 2, 1), ModBlocks.PC.get());
        var store = test.getBlockEntity(new BlockPos(1, 2, 1), PcBlockEntity.class);
        store.assign(bench.player, Direction.SOUTH, Optional.of(ip("192.168.1.20")));
        store.card().setItem(0, card(ModItems.CARD.get()));
        java.util.function.IntFunction<Endpoint> lb = k -> at("192.168.1." + (10 + k / 3), k % 3);
        java.util.function.IntFunction<com.asagistudio.caac.application.LoadBalancer> balancer = k -> pcs.get(k / 3).loadBalancer(k % 3);
        for (int k = 1; k <= 9; k++) {
            int row = 0;
            for (int other = 1; other <= 9; other++) if (other != k) balancer.apply(k).setDestination(row++, lb.apply(other));
        }
        balancer.apply(10).setDestination(0, at("192.168.1.20", 0));
        var entrance = balancer.apply(0);
        entrance.setDestination(0, lb.apply(1));
        entrance.setDestination(1, lb.apply(10));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pcs.get(0), pcs.get(1), pcs.get(2), pcs.get(3), store), "Every PC runs"))
                .thenExecute(() -> {
                    var receiver = pcs.get(0).receiver(0).orElseThrow();
                    for (int i = 0; i < 2; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "The entrance takes coal by LB10");
                    test.assertTrue(count(store.storage(0), Items.COAL) == 2, "The storage behind LB10 gets it");
                    test.assertTrue(entrance.sent(0) == 0 && entrance.sent(1) == 2, "Only LB10's row sent");
                    test.assertTrue(entrance.state(0) == TransferStatus.LOOP, "The mesh row loops: " + entrance.state(0));
                })
                .thenSucceed();
    }

    /** Rows by name, looked up on the balancer's own LAN; a name that stands for nothing is passed over. */
    public static void rowsByName(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.DHCP_CARD.get()));
        var b = bench.pc(2, false, "192.168.1.11", card(ModItems.CARD.get()));
        var subnet = Ipv4Subnet.parse("192.168.1.0/24").orElseThrow();
        var named = a.dhcpNames(1).assign(ip("192.168.1.11"), HostName.local("store").name(), subnet);
        a.setDhcpNames(1, named.table());
        a.loadBalancer(0).setDestination(0, Endpoint.of(Destination.parse("store").destination(), 0));
        a.loadBalancer(0).setDestination(1, Endpoint.of(Destination.parse("nowhere").destination(), 0));
        var receiver = a.receiver(0).orElseThrow();
        for (int i = 0; i < 3; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "The balancer takes coal");
        test.assertTrue(count(b.storage(0), Items.COAL) == 3, "store.local gets it all");
        test.assertTrue(BalancedTransfer.check(a, 0, a.loadBalancer(0).destination(1)) == TransferStatus.NAME_NOT_FOUND,
                "The unknown name is shown");
        test.succeed();
    }

    /**
     * PC 192.168.1.10 - R1 - fiber - R2 - PC 192.168.2.5: a balancer's rows may lie past routers, reached the way a
     * terminal connects.
     */
    public static void rowsPastRouters(GameTestHelper test) {
        var player = GameTestPlayers.player(test);
        var pcPos = new BlockPos(0, 1, 1);
        var r1Pos = new BlockPos(2, 1, 1);
        var r2Pos = new BlockPos(3, 1, 3);
        var farPos = new BlockPos(1, 1, 3);
        test.setBlock(pcPos, ModBlocks.HIGH_SPEC_PC.get());
        test.setBlock(pcPos.east(), ModBlocks.CABLE.get());
        test.setBlock(r1Pos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(r1Pos.east(), ModBlocks.FIBER_CABLE.get());
        test.setBlock(r1Pos.east().south(), ModBlocks.FIBER_CABLE.get());
        test.setBlock(r2Pos, ModBlocks.BASIC_ROUTER.get());
        test.setBlock(r2Pos.west(), ModBlocks.CABLE.get());
        test.setBlock(farPos, ModBlocks.PC.get());
        var pc = test.getBlockEntity(pcPos, PcBlockEntity.class);
        var far = test.getBlockEntity(farPos, PcBlockEntity.class);
        var r1 = test.getBlockEntity(r1Pos, BasicRouterBlockEntity.class);
        var r2 = test.getBlockEntity(r2Pos, BasicRouterBlockEntity.class);
        TestPower.charge(r1, r2);
        player.setPos(test.absolutePos(new BlockPos(2, 1, 2)).getCenter());
        r1.configure(player, Direction.WEST, "192.168.1.1/24");
        r1.configure(player, Direction.EAST, "10.0.0.1/30");
        r2.configure(player, Direction.NORTH, "10.0.0.2/30");
        r2.configure(player, Direction.WEST, "192.168.2.1/24");
        r1.addRoute(player, "192.168.2.0/24", "10.0.0.2");
        r2.addRoute(player, "192.168.1.0/24", "10.0.0.1");
        pc.assign(player, Direction.EAST, Optional.of(ip("192.168.1.10")));
        pc.card().setItem(0, card(ModItems.BALANCER_CARD.get()));
        pc.card().setItem(1, card(ModItems.CARD.get()));
        far.assign(player, Direction.EAST, Optional.of(ip("192.168.2.5")));
        far.card().setItem(0, card(ModItems.CARD.get()));
        pc.loadBalancer(0).setDestination(0, at("192.168.1.10", 1));
        pc.loadBalancer(0).setDestination(1, at("192.168.2.5", 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(pc, far), "Both LANs run"))
                .thenExecute(() -> {
                    var receiver = pc.receiver(0).orElseThrow();
                    for (int i = 0; i < 4; i++) test.assertTrue(receiver.offer(new ItemStack(Items.COAL)), "The balancer takes coal");
                    test.assertTrue(count(pc.storage(1), Items.COAL) == 2 && count(far.storage(0), Items.COAL) == 2,
                            "Half stays on this LAN, half goes past the routers");
                })
                .thenSucceed();
    }

    /**
     * From a terminal: the balancer's screen sets a row, Configure opens that row's storage, and Back returns to the
     * balancer. An empty row's Configure does nothing, and an unreachable one says why.
     */
    public static void configureOpensRow(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", card(ModItems.BALANCER_CARD.get()), card(ModItems.CARD.get()));
        test.setBlock(new BlockPos(2, 1, 1), ModBlocks.TERMINAL.get());
        var terminal = test.getBlockEntity(new BlockPos(2, 1, 1), TerminalBlockEntity.class);
        terminal.assign(bench.player, Direction.SOUTH, Optional.of(ip("192.168.1.30")));
        var player = bench.player;
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(TransportBench.lit(a, terminal), "Everything runs"))
                .thenExecute(() -> {
                    bench.near(terminal);
                    terminal.connect(player, Direction.SOUTH, ip("192.168.1.10"), 0);
                    test.assertTrue(player.containerMenu instanceof LoadBalancerMenu, "The terminal opens the balancer");
                    var menu = (LoadBalancerMenu) player.containerMenu;
                    menu.edit(player, "dest0", "192.168.1.10", 1);
                    menu.edit(player, "dest1", "192.168.1.99", 0);
                    test.assertTrue(a.loadBalancer(0).destination(0).label().equals("192.168.1.10:1"), "Row 1 is set");
                    menu.edit(player, "cfg2", "", 0);
                    test.assertTrue(player.containerMenu == menu, "An empty row opens nothing");
                    // A row on the balancer itself: Configure says it loops and opens no second copy.
                    menu.edit(player, "dest3", "192.168.1.10", 0);
                    menu.edit(player, "cfg3", "", 0);
                    test.assertTrue(player.containerMenu == menu, "A row back to the balancer opens nothing");
                    menu.edit(player, "dest3", "", 0);
                    menu.edit(player, "cfg1", "", 0);
                    test.assertTrue(player.containerMenu == menu, "An unreachable row opens nothing");
                    menu.edit(player, "cfg0", "", 0);
                    test.assertTrue(player.containerMenu instanceof StorageMenu, "Configure opens the storage behind row 1");
                    player.containerMenu.clickMenuButton(player, 0);
                    test.assertTrue(player.containerMenu instanceof LoadBalancerMenu, "Back returns to the balancer");
                    ((AppMenu) player.containerMenu).clickMenuButton(player, 0);
                    test.assertTrue(player.containerMenu instanceof com.asagistudio.caac.menu.DeviceMenu, "Back again: the terminal's settings");
                    player.closeContainer();
                })
                .thenSucceed();
    }
}
