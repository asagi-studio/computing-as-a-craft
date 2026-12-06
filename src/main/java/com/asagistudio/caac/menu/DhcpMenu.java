package com.asagistudio.caac.menu;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpScope;
import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.naming.HostName;
import com.asagistudio.caac.network.naming.NameTable;
import io.netty.handler.codec.DecoderException;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * The DHCP application as seen through a terminal: which hosts of the router subnet the server may lease, and the
 * {@code .local} names it gives them. The server side edits the PC's {@link DhcpScope} and {@link NameTable}; the
 * client side keeps a copy of both for the screen.
 */
public final class DhcpMenu extends AbstractContainerMenu {
    public enum Edit { TOGGLE, OFFER_ALL, OFFER_NONE }

    /** The server's address on the LAN, the router subnet it leases from, and the addresses held on that LAN. */
    public record View(Ipv4Address server, Optional<Ipv4Subnet> subnet, Set<Ipv4Address> inUse) {
        public View { inUse = Set.copyOf(inUse); }
    }
    private static final int MAX_IN_USE = 65_536;

    private final View view;
    private DhcpScope scope;
    private NameTable names;
    private final DhcpHost host;
    private final int port;
    private final Predicate<Player> reachable;
    private final Consumer<ServerPlayer> back;

    DhcpMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, readView(buf), readScope(buf), readNames(buf), null, 0, player -> true, player -> {});
    }
    private DhcpMenu(int id, View view, DhcpScope scope, NameTable names, DhcpHost host, int port,
                     Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.DHCP.get(), id);
        this.view = view;
        this.scope = scope;
        this.names = names;
        this.host = host;
        this.port = port;
        this.reachable = reachable;
        this.back = back;
    }

    /**
     * Opens the admin menu for the DHCP application on {@code port} of {@code host}.
     * {@code reachable} decides each tick whether the terminal still reaches it; {@code back} reopens the terminal settings.
     */
    public static OptionalInt open(ServerPlayer player, Component title, View view, DhcpHost host, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var scope = view.subnet().map(host.dhcpScope(port)::within).orElse(DhcpScope.ALL);
        var names = view.subnet().map(host.dhcpNames(port)::within).orElse(NameTable.EMPTY);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new DhcpMenu(id, view, scope, names, host, port, reachable, back), title), buf -> {
            writeView(buf, view);
            writeScope(buf, scope);
            writeNames(buf, names);
        });
    }

    public View view() { return view; }
    /** The scope as this side knows it, limited to the hosts of {@link View#subnet()}. */
    public DhcpScope scope() { return scope; }

    /**
     * Applies an edit to this menu's copy and, on the server, to the PC. A toggle must name a host of the subnet.
     * @return whether the edit was accepted
     */
    public boolean edit(Edit edit, Ipv4Address address) {
        if (view.subnet().isEmpty()) return false;
        var subnet = view.subnet().get();
        UnaryOperator<DhcpScope> change = switch (edit) {
            case TOGGLE -> subnet.allowsHost(address) ? current -> current.toggle(address) : null;
            case OFFER_ALL -> current -> DhcpScope.all(true);
            case OFFER_NONE -> current -> DhcpScope.all(false);
        };
        if (change == null) return false;
        scope = change.apply(scope);
        if (host != null) host.setDhcpScope(port, change.apply(host.dhcpScope(port)));
        return true;
    }

    /** The names as this side knows them, limited to the hosts of {@link View#subnet()}. */
    public NameTable names() { return names; }

    /** Why a name was refused: a {@code caac.*} message and its arguments. */
    public record Refusal(String error, List<String> args) {}

    /**
     * Gives {@code address} the name typed as {@code typed} ("kiln1", read as {@code kiln1.local}), or clears its
     * name when {@code typed} is blank. On the client it changes this menu's copy, so the screen answers at once; on
     * the server it is checked against the PC's own table, which may have changed since the screen opened, and this
     * menu's copy becomes what the PC holds.
     * @return why the name was refused, or empty when it was taken
     */
    public Optional<Refusal> rename(Ipv4Address address, String typed) {
        if (view.subnet().isEmpty() || !view.subnet().get().allowsHost(address)) return Optional.of(new Refusal("invalid_host", List.of()));
        var subnet = view.subnet().get();
        var label = HostName.fold(typed);
        if (label.endsWith("." + HostName.LOCAL)) label = label.substring(0, label.length() - HostName.LOCAL.length() - 1);
        var current = host == null ? names : host.dhcpNames(port);
        Optional<Refusal> refusal = Optional.empty();
        if (label.isEmpty()) {
            current = current.clear(address);
        } else {
            var parsed = HostName.local(label);
            if (!parsed.ok()) return Optional.of(new Refusal(parsed.problem().key(), List.of()));
            var assigned = current.assign(address, parsed.name(), subnet);
            if (assigned.ok()) current = assigned.table();
            else refusal = Optional.of(assigned.taken() == null ? new Refusal(assigned.error(), List.of(Integer.toString(NameTable.MAX_NAMES)))
                    : new Refusal(assigned.error(), List.of(parsed.name().fqdn(), assigned.taken().toString())));
        }
        if (host == null) {
            if (refusal.isEmpty()) names = current;
            return refusal;
        }
        if (refusal.isEmpty()) host.setDhcpNames(port, current);
        names = host.dhcpNames(port).within(subnet);
        return refusal;
    }
    /**
     * Names an address for {@code player}. Every screen open on this DHCP server then gets the names the PC holds, so
     * none keeps a name the server refused or one another player has since taken; {@code player}'s also gets why a
     * refused name was refused.
     */
    public void name(ServerPlayer player, Ipv4Address address, String typed) {
        var refusal = rename(address, typed);
        var players = new java.util.ArrayList<ServerPlayer>(player.level().getServer().getPlayerList().getPlayers());
        if (!players.contains(player)) players.add(player);
        for (var other : players) {
            if (!(other.containerMenu instanceof DhcpMenu open) || open.host != host || open.port != port) continue;
            open.names = names;
            var told = other == player ? refusal.map(r -> new Refused(address, typed, r)) : Optional.<Refused>empty();
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(other,
                    new com.asagistudio.caac.network.payload.DhcpNamesSync(open.containerId, names, told));
        }
    }

    /** A name the server refused: the address and the name as the player sent them, and why. */
    public record Refused(Ipv4Address address, String typed, Refusal refusal) {}
    private Consumer<Optional<Refused>> synced = refusal -> {};
    /** The screen asks to hear when the server sends the names it holds. */
    public void onSynced(Consumer<Optional<Refused>> listener) { synced = listener; }
    /** On the client: the names the server holds now, and, when the name this player sent was refused, which and why. */
    public void synced(NameTable names, Optional<Refused> refusal) {
        this.names = view.subnet().map(names::within).orElse(NameTable.EMPTY);
        synced.accept(refusal);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != 0 || !(player instanceof ServerPlayer server) || !stillValid(player)) return false;
        back.accept(server);
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int slotIndex) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return reachable.test(player); }

    private static void writeView(RegistryFriendlyByteBuf buf, View view) {
        buf.writeInt(view.server().bits());
        buf.writeBoolean(view.subnet().isPresent());
        view.subnet().ifPresent(subnet -> {
            buf.writeInt(subnet.network().bits());
            buf.writeByte(subnet.prefix());
        });
        writeAddresses(buf, view.inUse());
    }
    private static View readView(RegistryFriendlyByteBuf buf) {
        var server = new Ipv4Address(buf.readInt());
        Optional<Ipv4Subnet> subnet = Optional.empty();
        if (buf.readBoolean()) {
            var network = new Ipv4Address(buf.readInt());
            int prefix = buf.readUnsignedByte();
            subnet = Ipv4Subnet.parse(network + "/" + prefix);
            if (subnet.isEmpty()) throw new DecoderException("Invalid DHCP subnet");
        }
        return new View(server, subnet, readAddresses(buf, MAX_IN_USE));
    }
    private static void writeScope(RegistryFriendlyByteBuf buf, DhcpScope scope) {
        buf.writeBoolean(scope.offerByDefault());
        writeAddresses(buf, scope.exceptions());
    }
    private static DhcpScope readScope(RegistryFriendlyByteBuf buf) {
        boolean offerByDefault = buf.readBoolean();
        return new DhcpScope(offerByDefault, readAddresses(buf, DhcpScope.MAX_EXCEPTIONS));
    }
    public static void writeNames(net.minecraft.network.FriendlyByteBuf buf, NameTable names) {
        buf.writeVarInt(names.labels().size());
        names.labels().forEach((ip, label) -> {
            buf.writeInt(ip.bits());
            buf.writeUtf(label, HostName.MAX_LABEL);
        });
    }
    public static NameTable readNames(net.minecraft.network.FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > NameTable.MAX_NAMES) throw new DecoderException("Too many names: " + count);
        var labels = new HashMap<Ipv4Address, String>();
        for (int i = 0; i < count; i++) {
            var ip = new Ipv4Address(buf.readInt());
            var label = buf.readUtf(HostName.MAX_LABEL);
            if (HostName.problem(label).isPresent()) throw new DecoderException("Bad name: " + label);
            labels.put(ip, label);
        }
        return new NameTable(labels);
    }
    private static void writeAddresses(RegistryFriendlyByteBuf buf, Set<Ipv4Address> addresses) {
        buf.writeVarInt(addresses.size());
        for (var ip : addresses) buf.writeInt(ip.bits());
    }
    private static Set<Ipv4Address> readAddresses(RegistryFriendlyByteBuf buf, int limit) {
        int count = buf.readVarInt();
        if (count < 0 || count > limit) throw new DecoderException("Too many addresses: " + count);
        var addresses = new HashSet<Ipv4Address>();
        for (int i = 0; i < count; i++) addresses.add(new Ipv4Address(buf.readInt()));
        return addresses;
    }
}
