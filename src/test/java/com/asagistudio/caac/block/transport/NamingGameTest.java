package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.TestPower;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.payload.ConfigAction;
import net.minecraft.network.chat.Component;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.naming.LanNames;
import com.asagistudio.caac.network.naming.NameLookup;
import com.asagistudio.caac.network.naming.NameTable;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Integration tests of {@code .local} names: movers find their destinations by the names the LAN's DHCP server gives. */
public final class NamingGameTest {
    private NamingGameTest() {}

    private static final Ipv4Subnet LAN = Ipv4Subnet.parse("192.168.1.0/24").orElseThrow();

    private static int count(Container container, Item item) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) if (container.getItem(i).is(item)) count += container.getItem(i).getCount();
        return count;
    }
    private static Endpoint named(String typed, int port) {
        return Endpoint.of(Destination.parse(typed).destination(), port);
    }
    /** Names {@code ip} {@code label} in the DHCP server on {@code port} of {@code dhcp}. */
    private static void name(PcBlockEntity dhcp, int port, String ip, String label, Ipv4Subnet subnet) {
        var assigned = dhcp.dhcpNames(port).assign(ip(ip), HostName.local(label).name(), subnet);
        if (!assigned.ok()) throw new IllegalStateException(assigned.error());
        dhcp.setDhcpNames(port, assigned.table());
    }
    private static void name(PcBlockEntity dhcp, String ip, String label) { name(dhcp, 0, ip, label, LAN); }

    /**
     * An importer sends to {@code store:0}. When the storage PC gets another address and the name moves with it, the
     * coal still arrives; once the name is cleared, the coal stays in the chest and the importer says why.
     */
    public static void importerFollowsName(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var dhcp = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.DHCP_CARD.get()));
        var store = bench.pc(2, false, "192.168.1.11", new ItemStack(ModItems.CARD.get()));
        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        name(dhcp, "192.168.1.11", "Store");
        importer.setTarget(bench.player, Destination.parse("store").destination(), 0);
        test.assertTrue(importer.target().text().equals("store.local"), "A bare name is read as .local: " + importer.target().text());
        chest.setItem(0, new ItemStack(Items.COAL, 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(store.storage(0), Items.COAL) == 2, "The coal reaches store.local"))
                .thenExecute(() -> {
                    store.assign(bench.player, Direction.SOUTH, Optional.of(ip("192.168.1.12")));
                    dhcp.setDhcpNames(0, dhcp.dhcpNames(0).clear(ip("192.168.1.11")));
                    name(dhcp, "192.168.1.12", "store");
                    chest.setItem(0, new ItemStack(Items.COAL, 2));
                })
                .thenWaitUntil(() -> test.assertTrue(count(store.storage(0), Items.COAL) == 4, "The name follows the new address"))
                .thenExecute(() -> {
                    dhcp.setDhcpNames(0, dhcp.dhcpNames(0).clear(ip("192.168.1.12")));
                    chest.setItem(0, new ItemStack(Items.COAL, 2));
                })
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.NAME_NOT_FOUND,
                        "The importer says the name is unknown: " + importer.status()))
                .thenIdle(20)
                .thenExecute(() -> test.assertTrue(count(chest, Items.COAL) == 2 && count(store.storage(0), Items.COAL) == 4,
                        "Without the name the coal stays in the chest"))
                .thenSucceed();
    }

    /** Storage → Transporter → CraftMQ → Consumer → Exporter, every hop named. */
    public static void pipelineByName(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var a = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.DHCP_CARD.get()), new ItemStack(ModItems.CARD.get()),
                new ItemStack(ModItems.TRANSPORTER_CARD.get()));
        var b = bench.pc(2, true, "192.168.1.11", new ItemStack(ModItems.CRAFTMQ_CARD.get()), new ItemStack(ModItems.CONSUMER_CARD.get()));
        bench.exporter(4, "192.168.1.21", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(4), ChestBlockEntity.class);
        name(a, "192.168.1.10", "depot");
        name(a, "192.168.1.11", "queue");
        name(a, "192.168.1.21", "kiln1");
        a.storage(1).setItem(0, new ItemStack(Items.COAL, 3));
        a.transporter(2).setFrom(named("depot", 1));
        a.transporter(2).setTo(named("queue.local", 0));
        var consumer = b.consumer(1);
        consumer.setSource(named("queue", 0));
        consumer.routeItems().setItem(0, new ItemStack(Items.COAL));
        consumer.setDestination(0, named("KILN1", 0));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(count(chest, Items.COAL) == 3, "The coal reaches kiln1.local"))
                .thenExecute(() -> test.assertTrue(a.storage(1).isEmpty() && b.queue(0).topic().isEmpty(), "Nothing is left on the way"))
                .thenSucceed();
    }

    /** A LAN without a DHCP server cannot look names up: the coal stays, and the reason says so. */
    public static void noDhcpServer(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var store = bench.pc(2, false, "192.168.1.11", new ItemStack(ModItems.CARD.get()));
        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        importer.setTarget(bench.player, Destination.parse("store").destination(), 0);
        chest.setItem(0, new ItemStack(Items.COAL, 2));
        unresolved(test, importer, chest, store, NameLookup.Problem.NO_DHCP);
    }

    /** Two DHCP servers on one LAN: names are not looked up, as Auto IP is not given. */
    public static void twoDhcpServers(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var dhcp = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.DHCP_CARD.get()));
        bench.pc(4, false, "192.168.1.13", new ItemStack(ModItems.DHCP_CARD.get()));
        var store = bench.pc(2, false, "192.168.1.11", new ItemStack(ModItems.CARD.get()));
        name(dhcp, "192.168.1.11", "store");
        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        importer.setTarget(bench.player, Destination.parse("store").destination(), 0);
        chest.setItem(0, new ItemStack(Items.COAL, 2));
        unresolved(test, importer, chest, store, NameLookup.Problem.MULTIPLE_DHCP);
    }

    private static void unresolved(GameTestHelper test, TransportPlateEntity importer, ChestBlockEntity chest, PcBlockEntity store,
                                   NameLookup.Problem expected) {
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.NAME_UNRESOLVED,
                        "The importer cannot look the name up: " + importer.status()))
                .thenIdle(20)
                .thenExecute(() -> {
                    test.assertTrue(count(chest, Items.COAL) == 2 && store.storage(0).isEmpty(), "The coal stays in the chest");
                    var lookup = LanNames.lookup(CableNetwork.scan(importer, Direction.NORTH), Destination.parse("store").destination());
                    test.assertTrue(lookup.problem() == expected, "The reason is " + expected + ": " + lookup.problem());
                })
                .thenSucceed();
    }

    /**
     * A name given by the DHCP server of another LAN is not known on this one. A name counts only within its LAN, so
     * this LAN may then give the same name to one of its own addresses, and each LAN finds its own.
     */
    public static void otherLanName(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var here = bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.DHCP_CARD.get()));
        var mine = bench.pc(2, false, "192.168.1.11", new ItemStack(ModItems.CARD.get()));
        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var chest = test.getBlockEntity(bench.behind(3), ChestBlockEntity.class);
        // A second LAN along z = 5, one block clear of the neighbouring test (tests sit 8 blocks apart): its own router, DHCP server and storage named store.local.
        for (int x = 0; x <= 3; x++) test.setBlock(new BlockPos(x, 1, 5), ModBlocks.CABLE.get());
        test.setBlock(new BlockPos(0, 1, 6), ModBlocks.ROUTER.get());
        var router = test.getBlockEntity(new BlockPos(0, 1, 6), RouterBlockEntity.class);
        router.configure(bench.player, Direction.NORTH, "192.168.2.1/24");
        TestPower.charge(router);
        var other = Ipv4Subnet.parse("192.168.2.0/24").orElseThrow();
        test.setBlock(new BlockPos(1, 1, 6), ModBlocks.PC.get());
        test.setBlock(new BlockPos(2, 1, 6), ModBlocks.PC.get());
        var dhcp = test.getBlockEntity(new BlockPos(1, 1, 6), PcBlockEntity.class);
        var store = test.getBlockEntity(new BlockPos(2, 1, 6), PcBlockEntity.class);
        dhcp.assign(bench.player, Direction.NORTH, Optional.of(ip("192.168.2.10")));
        store.assign(bench.player, Direction.NORTH, Optional.of(ip("192.168.2.11")));
        dhcp.card().setItem(0, new ItemStack(ModItems.DHCP_CARD.get()));
        store.card().setItem(0, new ItemStack(ModItems.CARD.get()));
        name(dhcp, 0, "192.168.2.11", "store", other);
        importer.setTarget(bench.player, Destination.parse("store").destination(), 0);
        chest.setItem(0, new ItemStack(Items.COAL, 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(importer.status() == TransferStatus.NAME_NOT_FOUND,
                        "The name is unknown on the importer's LAN: " + importer.status()))
                .thenIdle(20)
                .thenExecute(() -> {
                    test.assertTrue(count(chest, Items.COAL) == 2 && store.storage(0).isEmpty(), "The coal stays in the chest");
                    var there = LanNames.resolve(CableNetwork.scan(store, Direction.NORTH), HostName.local("store").name());
                    test.assertTrue(ip("192.168.2.11").equals(there.address()), "The other LAN knows the name: " + there);
                    name(here, "192.168.1.11", "store");
                })
                .thenWaitUntil(() -> test.assertTrue(count(mine.storage(0), Items.COAL) == 2, "store.local on this LAN takes the coal"))
                .thenExecute(() -> {
                    test.assertTrue(store.storage(0).isEmpty(), "Nothing goes to the other LAN's store.local");
                    var there = LanNames.resolve(CableNetwork.scan(store, Direction.NORTH), HostName.local("store").name());
                    test.assertTrue(ip("192.168.2.11").equals(there.address()), "The other LAN still finds its own: " + there);
                })
                .thenSucceed();
    }

    /**
     * Two players have the DHCP screen open: the second names another address with the first one's name, and the
     * server refuses it, so the second screen keeps the name on the first address. A destination just set by name
     * shows at once what it stands for, on the transporter's and the importer's screens.
     */
    public static void screensFollowTheServer(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        var dhcp = bench.pc(1, true, "192.168.1.10", new ItemStack(ModItems.DHCP_CARD.get()), new ItemStack(ModItems.TRANSPORTER_CARD.get()));
        var importer = bench.importer(3, "192.168.1.20", Blocks.CHEST);
        var view = new DhcpMenu.View(ip("192.168.1.10"), Optional.of(LAN), java.util.Set.of());
        var first = bench.player;
        var second = com.asagistudio.caac.GameTestPlayers.player(test);
        second.setPos(first.position());
        DhcpMenu.open(second, Component.empty(), view, dhcp, 0, p -> true, p -> {});
        var late = (DhcpMenu) second.containerMenu;
        DhcpMenu.open(first, Component.empty(), view, dhcp, 0, p -> true, p -> {});
        var early = (DhcpMenu) first.containerMenu;
        early.name(first, ip("192.168.1.11"), "kiln");
        test.assertTrue(late.names().label(ip("192.168.1.11")).isEmpty(), "The second screen opened before the name");
        var refused = late.rename(ip("192.168.1.12"), "kiln");
        test.assertTrue(refused.map(DhcpMenu.Refusal::args).orElse(java.util.List.of()).equals(java.util.List.of("kiln.local", "192.168.1.11")),
                "The server refuses the name the other screen gave: " + refused);
        test.assertTrue(late.names().label(ip("192.168.1.12")).isEmpty() && late.names().label(ip("192.168.1.11")).orElse("").equals("kiln"),
                "The refusing screen now shows the name where the server keeps it");
        test.assertTrue(dhcp.dhcpNames(0).label(ip("192.168.1.12")).isEmpty(), "The PC keeps one kiln");

        first.closeContainer();
        TransporterMenu.open(first, Component.empty(), dhcp, 1, p -> true, p -> {});
        var transporter = (TransporterMenu) first.containerMenu;
        test.assertTrue(transporter.fromShows("", 0), "Nothing is set yet");
        transporter.edit(first, "from", "kiln1", 0);
        test.assertTrue(transporter.fromShows("kiln1", 0) && transporter.fromShows("KILN1.local", 0) && !transporter.fromShows("", 0),
                "Right after Set the screen knows its field holds what is saved");
        test.assertTrue(transporter.fromNote().problem().orElse(null) == NameLookup.Problem.NOT_FOUND,
                "and that the name stands for nothing: " + transporter.fromNote());
        // "an.local" and "c0.local" share a String hash: an unsaved c0.local shows nothing of what an.local reaches.
        transporter.edit(first, "from", "an", 0);
        test.assertTrue(transporter.fromShows("an.local", 0) && !transporter.fromShows("c0.local", 0),
                "Before Set, c0.local is not taken for the saved an.local");
        transporter.edit(first, "from", "kiln", 0);
        test.assertTrue(transporter.fromNote().resolvedNow() && ip("192.168.1.11").equals(transporter.fromNote().address()),
                "A known name shows its address at once: " + transporter.fromNote());

        first.closeContainer();
        bench.near(importer);
        importer.open(first, Direction.NORTH);
        var plate = (DeviceMenu) first.containerMenu;
        new ConfigAction(plate.containerId, Direction.NORTH, "send", "kiln2", 0).apply(first);
        test.assertTrue(plate.targetShows("kiln2", 0) && plate.targetNote().problem().orElse(null) == NameLookup.Problem.NOT_FOUND,
                "The importer's screen shows at once that kiln2 stands for nothing: " + plate.targetNote());
        test.succeed();
    }

}
