package com.asagistudio.caac.menu;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.dhcp.DhcpHost;
import com.asagistudio.caac.network.dhcp.DhcpScope;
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
 * The DHCP application as seen through a terminal: which hosts of the router subnet the server may lease.
 * The server side edits the PC's {@link DhcpScope}; the client side keeps a copy for the screen.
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
    private final DhcpHost host;
    private final int port;
    private final Predicate<Player> reachable;
    private final Consumer<ServerPlayer> back;

    DhcpMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, readView(buf), readScope(buf), null, 0, player -> true, player -> {});
    }
    private DhcpMenu(int id, View view, DhcpScope scope, DhcpHost host, int port,
                     Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.DHCP.get(), id);
        this.view = view;
        this.scope = scope;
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
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new DhcpMenu(id, view, scope, host, port, reachable, back), title), buf -> {
            writeView(buf, view);
            writeScope(buf, scope);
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
