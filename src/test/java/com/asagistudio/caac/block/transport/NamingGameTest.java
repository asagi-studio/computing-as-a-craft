package com.asagistudio.caac.block.transport;

import static com.asagistudio.caac.block.transport.TransportBench.ip;

import com.asagistudio.caac.TestPower;
import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.item.ModItems;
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

    /** A name given by the DHCP server of another LAN is not known on this one. */
    public static void otherLanName(GameTestHelper test) {
        var bench = new TransportBench(test, 4);
        bench.pc(1, false, "192.168.1.10", new ItemStack(ModItems.DHCP_CARD.get()));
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
                })
                .thenSucceed();
    }
}
