package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.QueueConsumer;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;

/** A Simple Consumer seen through a terminal: the CraftMQ it reads, and its routes "item → address". */
public final class ConsumerMenu extends AppMenu {
    public static final int ROUTES_Y = 72, ROUTE_STEP = 18, INVENTORY_Y = 168;
    private static final int ROUTES = TransferSettings.CONSUMER_ROUTES;
    /** Status, then per route its status; then what the source and each route reach. */
    private static final int HEAD = 1 + ROUTES, FIELDS = HEAD + (ROUTES + 1) * Probe.VALUES;
    private final QueueConsumer consumer;
    private final ContainerData data;
    public final Endpoint source;
    public final Endpoint[] destinations = new Endpoint[ROUTES];
    /** Whether the source fields, or a route's, holding {@code typed} and {@code port}, name what the consumer has saved now. */
    public boolean sourceShows(String typed, int port) { return shows("source", typed, port); }
    public boolean routeShows(int route, String typed, int port) { return shows("route" + route, typed, port); }

    ConsumerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, null, readEndpoint(buf), readRoutes(buf), player -> true, player -> {});
    }
    private static Endpoint[] readRoutes(RegistryFriendlyByteBuf buf) {
        var routes = new Endpoint[ROUTES];
        for (int i = 0; i < ROUTES; i++) routes[i] = readEndpoint(buf);
        return routes;
    }
    private ConsumerMenu(int id, Inventory inventory, PcBlockEntity pc, QueueConsumer consumer, Endpoint source, Endpoint[] destinations,
                         Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.CONSUMER.get(), id, pc, reachable, back);
        this.consumer = consumer;
        this.source = source;
        System.arraycopy(destinations, 0, this.destinations, 0, ROUTES);
        saved("source", source);
        for (int i = 0; i < ROUTES; i++) saved("route" + i, destinations[i]);
        Container items = consumer == null ? new SimpleContainer(ROUTES) : consumer.routeItems();
        for (int i = 0; i < ROUTES; i++) addSlot(new GhostSlot(items, i, 12, ROUTES_Y + i * ROUTE_STEP));
        playerInventory(inventory, INVENTORY_Y);
        data = consumer == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            private long second = Long.MIN_VALUE;
            private final Probe[] probes = new Probe[ROUTES + 1];
            { java.util.Arrays.fill(probes, Probe.NONE); }
            @Override public int get(int index) {
                long now = pc.getLevel().getGameTime() / 20;
                // Once a second, and at once after a Set, so the screen shows what a new destination reaches.
                boolean changed = !probes[0].saved().equals(consumer.source());
                for (int i = 0; i < ROUTES; i++) changed |= !probes[i + 1].saved().equals(consumer.destination(i));
                if (now != second || changed) {
                    second = now;
                    probes[0] = probe(consumer.source());
                    for (int i = 0; i < ROUTES; i++) probes[i + 1] = probe(consumer.destination(i));
                }
                if (index == 0) return consumer.status().ordinal();
                if (index < HEAD) return consumer.routeStatus(index - 1).ordinal();
                int field = (index - HEAD) / Probe.VALUES;
                return probes[field].value((index - HEAD) % Probe.VALUES);
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var consumer = pc.consumer(port);
        var routes = new Endpoint[ROUTES];
        for (int i = 0; i < ROUTES; i++) routes[i] = consumer.destination(i);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new ConsumerMenu(id, inventory, pc, consumer, consumer.source(), routes, reachable, back), title), buf -> {
            writeEndpoint(buf, consumer.source());
            for (var route : routes) writeEndpoint(buf, route);
        });
    }

    public TransferStatus status() { return TransferStatus.byOrdinal(data.get(0)); }
    public TransferStatus routeStatus(int route) { return TransferStatus.byOrdinal(data.get(1 + route)); }
    public int sourceApp() { return data.get(HEAD); }
    public int routeApp(int route) { return data.get(HEAD + (route + 1) * Probe.VALUES); }
    /** What the saved source name stands for now, and each route's. */
    public NameNote sourceNote() { return note(HEAD + 1); }
    public NameNote routeNote(int route) { return note(HEAD + (route + 1) * Probe.VALUES + 1); }
    private NameNote note(int at) { return NameNote.read(data.get(at), data.get(at + 1), data.get(at + 2)); }

    @Override public void edit(ServerPlayer player, String action, String ip, int port) {
        if (action.equals("source")) endpoint(player, ip, port).ifPresent(endpoint -> {
            consumer.setSource(endpoint);
            accepted(player, action, endpoint);
        });
        else if (action.startsWith("route") && action.length() == 6) {
            int route = action.charAt(5) - '0';
            if (route < 0 || route >= ROUTES) return;
            if (ip.isEmpty()) {
                consumer.setDestination(route, Endpoint.NONE);
                accepted(player, action, Endpoint.NONE);
            } else endpoint(player, ip, port).ifPresent(endpoint -> {
                consumer.setDestination(route, endpoint);
                accepted(player, action, endpoint);
            });
        } else return;
        pc.setChanged();
    }
    public QueueConsumer consumer() { return consumer; }
}
