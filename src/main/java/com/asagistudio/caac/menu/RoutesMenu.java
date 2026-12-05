package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.router.BasicRouterBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.routing.RouteTable;
import com.asagistudio.caac.network.routing.RouterInterface;
import com.asagistudio.caac.network.routing.Routing;
import com.asagistudio.caac.network.routing.StaticRoute;
import com.asagistudio.caac.network.topology.CableKind;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * A Basic Router's route table: its directly connected subnets and its static routes, each checked against the
 * router it names as next hop. Edits reopen the menu with the router's new table.
 */
public final class RoutesMenu extends AbstractContainerMenu {
    public record Connected(Direction face, RouterInterface iface) {}
    /** {@code problem} is the {@code caac.*} key that stops the next hop, or empty when the next hop is a reachable Basic Router. */
    public record Entry(StaticRoute route, String problem) {}
    /**
     * {@code connected} lists the NICs that have an address; {@code linked} lists the cable kinds plugged in now.
     * The two are independent: a NIC can have a cable and no address yet, or keep its address with no cable.
     */
    public record View(List<Connected> connected, List<Entry> routes, Set<CableKind> linked) {
        public View {
            connected = List.copyOf(connected);
            routes = List.copyOf(routes);
            linked = Set.copyOf(linked);
        }
        public Optional<Connected> nic(CableKind kind) {
            return connected.stream().filter(c -> CableKind.ofKey(c.face()) == kind).findFirst();
        }
        public boolean linked(CableKind kind) { return linked.contains(kind); }
    }

    private final View view;
    private final BasicRouterBlockEntity router;
    private final Direction face;
    private final Consumer<ServerPlayer> back;

    RoutesMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, read(buf), null, Direction.NORTH, player -> {});
    }
    private RoutesMenu(int id, View view, BasicRouterBlockEntity router, Direction face, Consumer<ServerPlayer> back) {
        super(DeviceMenu.ROUTES.get(), id);
        this.view = view;
        this.router = router;
        this.face = face;
        this.back = back;
    }

    /** Opens the table of {@code router}; Back runs {@code back}, and edits reopen the table from {@code face}. */
    public static OptionalInt open(ServerPlayer player, BasicRouterBlockEntity router, Direction face, Consumer<ServerPlayer> back) {
        var view = view(router);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new RoutesMenu(id, view, router, face, back),
                Component.translatable("caac.routes.title")), buf -> write(buf, view));
    }

    public View view() { return view; }

    /** What the table of {@code router} shows now. */
    public static View view(BasicRouterBlockEntity router) {
        var connected = new ArrayList<Connected>();
        router.interfaces().forEach((side, iface) -> connected.add(new Connected(side, iface)));
        var entries = new ArrayList<Entry>();
        for (var route : router.routes().routes()) {
            var next = Routing.nextHop(router, route.nextHop());
            entries.add(new Entry(route, next.error() == null ? "" : next.error()));
        }
        var linked = EnumSet.noneOf(CableKind.class);
        for (var kind : CableKind.values()) if (router.cabledFace(kind).isPresent()) linked.add(kind);
        return new View(connected, entries, linked);
    }

    /** Adds or removes a route for the player; a change reopens the table so it shows the router's new state. */
    public void edit(ServerPlayer player, boolean add, String destination, String nextHop) {
        if (router == null) return;
        boolean changed = add ? router.addRoute(player, destination, nextHop) : router.removeRoute(player, destination);
        if (changed) router.openRoutes(player, face);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != 0 || !(player instanceof ServerPlayer server) || !stillValid(player)) return false;
        back.accept(server);
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int slotIndex) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return router == null || Container.stillValidBlockEntity(router, player); }

    private static void write(RegistryFriendlyByteBuf buf, View view) {
        buf.writeVarInt(view.connected().size());
        for (var connected : view.connected()) {
            buf.writeEnum(connected.face());
            buf.writeInt(connected.iface().address().bits());
            writeSubnet(buf, connected.iface().subnet());
        }
        buf.writeVarInt(view.routes().size());
        for (var entry : view.routes()) {
            writeSubnet(buf, entry.route().destination());
            buf.writeInt(entry.route().nextHop().bits());
            buf.writeUtf(entry.problem());
        }
        for (var kind : CableKind.values()) buf.writeBoolean(view.linked(kind));
    }
    private static View read(RegistryFriendlyByteBuf buf) {
        var connected = new ArrayList<Connected>();
        for (int i = 0, n = count(buf, 6); i < n; i++) {
            var face = buf.readEnum(Direction.class);
            var address = new Ipv4Address(buf.readInt());
            connected.add(new Connected(face, new RouterInterface(address, readSubnet(buf))));
        }
        var routes = new ArrayList<Entry>();
        for (int i = 0, n = count(buf, RouteTable.MAX_ROUTES); i < n; i++) {
            var destination = readSubnet(buf);
            routes.add(new Entry(new StaticRoute(destination, new Ipv4Address(buf.readInt())), buf.readUtf()));
        }
        var linked = EnumSet.noneOf(CableKind.class);
        for (var kind : CableKind.values()) if (buf.readBoolean()) linked.add(kind);
        return new View(connected, routes, linked);
    }
    private static void writeSubnet(RegistryFriendlyByteBuf buf, Ipv4Subnet subnet) {
        buf.writeInt(subnet.network().bits());
        buf.writeByte(subnet.prefix());
    }
    private static Ipv4Subnet readSubnet(RegistryFriendlyByteBuf buf) {
        var network = new Ipv4Address(buf.readInt());
        int prefix = buf.readUnsignedByte();
        return Ipv4Subnet.parse(network + "/" + prefix).orElseThrow(() -> new DecoderException("Invalid subnet"));
    }
    private static int count(RegistryFriendlyByteBuf buf, int limit) {
        int count = buf.readVarInt();
        if (count < 0 || count > limit) throw new DecoderException("Too many entries: " + count);
        return count;
    }
}
