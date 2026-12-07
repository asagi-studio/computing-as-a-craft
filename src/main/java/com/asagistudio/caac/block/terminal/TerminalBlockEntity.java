package com.asagistudio.caac.block.terminal;

import com.asagistudio.caac.block.*;
import com.asagistudio.caac.menu.DeviceMenu;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.menu.CraftMqMenu;
import com.asagistudio.caac.menu.ConsumerMenu;
import com.asagistudio.caac.menu.LoadBalancerMenu;
import java.util.function.Consumer;
import java.util.function.Predicate;
import com.asagistudio.caac.network.diagnostics.Ping;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.service.ServiceHost;
import com.asagistudio.caac.network.topology.CableNetwork;
import com.asagistudio.caac.network.service.ServiceLocator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

public final class TerminalBlockEntity extends NetworkDeviceEntity {
    private Optional<Destination> target = Optional.empty();
    private Direction targetFace;
    private int targetPort;
    @Override public int savedApplicationPort() { return targetPort; }
    public TerminalBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.TERMINAL_ENTITY.get(), pos, state); }
    @Override public int powerUse() { return com.asagistudio.caac.power.PowerSettings.TERMINAL_USE; }
    @Override public String savedTarget() { return target.map(Destination::text).orElse(""); }

    /** The PC and application reached at an address and port, with the LAN where that address lives. */
    private record Resolution(PcBlockEntity pc, Service service, CableNetwork lan, Ipv4Address address, String error, List<String> details) {}

    private Resolution resolve(Direction face, Destination destination, int port) {
        var located = ServiceLocator.locate(this, face, destination, port);
        if (located.error() != null) return new Resolution(null, null, null, null, located.error(), located.details());
        return located.host() instanceof PcBlockEntity pc
                ? new Resolution(pc, located.service(), located.lan(), located.address(), null, List.of())
                : new Resolution(null, null, null, null, "no_terminal_app", List.of());
    }

    @Override public void open(ServerPlayer player, Direction preferred) {
        Direction face = targetFace == null ? preferred : targetFace;
        if (target.isPresent()) {
            // Older saves stored only the address. Recover its port from the live LAN.
            if (targetFace == null && resolve(face, target.get(), targetPort).pc() == null) {
                for (Direction candidate : Direction.values()) {
                    if (resolve(candidate, target.get(), targetPort).pc() != null) {
                        face = candidate;
                        break;
                    }
                }
            }
            if (openApplication(player, face, target.get(), targetPort)) return;
        }
        openSettings(player, face);
    }

    public void connect(ServerPlayer player, Direction face, Ipv4Address destination, int port) {
        connect(player, face, new Destination.Address(destination), port);
    }
    public void connect(ServerPlayer player, Direction face, Destination destination, int port) {
        openApplication(player, face, destination, port);
    }

    /** Reports in chat whether {@code destination} answers through this face, the route, and what its ports run. */
    public Ping.Result ping(ServerPlayer player, Direction face, Ipv4Address destination) {
        return ping(player, face, new Destination.Address(destination));
    }
    public Ping.Result ping(ServerPlayer player, Direction face, Destination destination) {
        var result = Ping.probe(this, face, destination);
        if (result.error() != null) {
            player.sendSystemMessage(Component.translatable("caac.ping.failed", destination.text(),
                    Component.translatable("caac." + result.error(), result.details().toArray())));
            return result;
        }
        var path = String.join(" → ", result.hops().stream().map(Ipv4Address::toString).toList());
        // The address that answered, with its name on this LAN when it has one: "kiln1.local (192.168.20.7)".
        var who = result.name().map(name -> name + " (" + result.address() + ")").orElse(result.address().toString());
        player.sendSystemMessage(result.hops().isEmpty()
                ? Component.translatable("caac.ping.reply", who)
                : Component.translatable("caac.ping.reply_routed", who, path));
        var host = result.host().getBlockState().getBlock().getName();
        if (result.host() instanceof ServiceHost services && services.servicePorts() > 0) {
            var ports = Component.empty();
            for (int port = 0; port < services.servicePorts(); port++) {
                if (port > 0) ports.append(Component.translatable("caac.ping.separator"));
                var service = services.service(port).map(s -> "caac.service." + s.name().toLowerCase(Locale.ROOT)).orElse("caac.service.none");
                ports.append(Component.translatable("caac.ping.port", Integer.toString(port), Component.translatable(service)));
            }
            player.sendSystemMessage(Component.translatable("caac.ping.host_ports", host, ports));
        } else {
            player.sendSystemMessage(Component.translatable("caac.ping.host", host));
        }
        return result;
    }

    /** Opens whatever application runs at the destination port and remembers the destination on success. */
    private boolean openApplication(ServerPlayer player, Direction face, Destination destination, int port) {
        var result = resolve(face, destination, port);
        if (result.pc() == null) { message(player, result.error(), result.details().toArray()); return false; }
        var opened = openApp(player, result, destination.text(), port,
                viewer -> stillReaches(viewer, face, destination, port, result), viewer -> openSettings(viewer, face), List.of());
        if (opened.isEmpty()) return false;
        if (port != targetPort || face != targetFace || !target.equals(Optional.of(destination))) {
            target = Optional.of(destination);
            targetFace = face;
            targetPort = port;
            setChanged();
        }
        return true;
    }

    /** Whether the viewer can still use the application found as {@code opened}; tells the viewer why not. */
    private boolean stillReaches(Player viewer, Direction face, Destination destination, int port, Resolution opened) {
        if (!Container.stillValidBlockEntity(this, viewer)) return false;
        var current = resolve(face, destination, port);
        if (current.pc() == opened.pc() && current.service() == opened.service()) return true;
        if (current.error() != null) message(viewer, current.error(), current.details().toArray());
        else message(viewer, current.pc() == opened.pc() ? "app_changed" : "disconnected");
        return false;
    }

    /** A load balancer whose screen is open, under the one shown now: Back leads through them in turn. */
    private record OpenBalancer(PcBlockEntity pc, int port) {}

    /**
     * Opens the screen of the application {@code result} found at {@code text}:{@code port}. It stays open while
     * {@code reachable} holds, and its Back runs {@code back}. {@code way} lists the load balancers whose Configure led
     * here, the first one first.
     */
    private OptionalInt openApp(ServerPlayer player, Resolution result, String text, int port, Predicate<Player> reachable,
                                Consumer<ServerPlayer> back, List<OpenBalancer> way) {
        var where = Integer.toString(port);
        return switch (result.service()) {
            case STORAGE -> openStorage(player, result, port, reachable, back);
            case DHCP -> openDhcp(player, result, text, port, reachable, back);
            case TRANSPORTER -> TransporterMenu.open(player, Component.translatable("caac.transporter.title", text, where), result.pc(), port, reachable, back);
            case CRAFTMQ -> CraftMqMenu.open(player, Component.translatable("caac.craftmq.title", text, where), result.pc(), port, reachable, back);
            case CONSUMER -> ConsumerMenu.open(player, Component.translatable("caac.consumer.title", text, where), result.pc(), port, reachable, back);
            case BALANCER -> openBalancer(player, result, text, port, reachable, back, way);
            case LIQUID_STORAGE -> com.asagistudio.caac.menu.LiquidStorageMenu.open(player, Component.translatable("caac.liquid_storage.title", text, where),
                    result.pc(), port, reachable, back);
            // An exporter is no PC: resolve() has already turned it away.
            case EXPORTER, LIQUID_EXPORTER -> OptionalInt.empty();
        };
    }

    /**
     * Opens a load balancer. Configure on one of its rows opens that destination's screen as if this terminal had
     * connected to it, found the way the balancer finds it (a name on the balancer's LAN); Back there returns to the
     * balancer, and Back on the balancer runs {@code back}. A row that leads back to a balancer on {@code way} (itself,
     * or one whose Configure led here) is not opened again: Back would only grow longer. The player is told it loops.
     */
    private OptionalInt openBalancer(ServerPlayer player, Resolution balancer, String text, int port, Predicate<Player> reachable,
                                     Consumer<ServerPlayer> back, List<OpenBalancer> way) {
        var here = new java.util.ArrayList<>(way);
        here.add(new OpenBalancer(balancer.pc(), port));
        var onTheWay = List.copyOf(here);
        Consumer<ServerPlayer> reopen = viewer -> openBalancer(viewer, balancer, text, port, reachable, back, way);
        return LoadBalancerMenu.open(player, Component.translatable("caac.balancer.title", text, Integer.toString(port)), balancer.pc(), port,
                reachable, back, (viewer, row) -> {
                    var destination = balancer.pc().loadBalancer(port).destination(row);
                    if (!destination.set() || !reachable.test(viewer)) return;
                    var found = rowResolution(balancer, port, destination);
                    if (found.pc() == null) { message(viewer, found.error(), found.details().toArray()); return; }
                    if (found.service() == Service.BALANCER && onTheWay.contains(new OpenBalancer(found.pc(), destination.port()))) {
                        message(viewer, "balancer.configure_loop", destination.label());
                        return;
                    }
                    openApp(viewer, found, destination.text(), destination.port(),
                            p -> reachable.test(p) && rowStillReaches(p, balancer, port, row, destination, found), reopen, onTheWay);
                });
    }
    /** The application row {@code destination} of the balancer on {@code port} of {@code balancer} reaches, from that balancer's PC. */
    private static Resolution rowResolution(Resolution balancer, int port, com.asagistudio.caac.network.transfer.Endpoint destination) {
        var located = ServiceLocator.locate(balancer.pc(), Direction.NORTH, destination.destination().get(), destination.port());
        if (located.error() != null) return new Resolution(null, null, null, null, located.error(), located.details());
        return located.host() instanceof PcBlockEntity pc
                ? new Resolution(pc, located.service(), located.lan(), located.address(), null, List.of())
                : new Resolution(null, null, null, null, "no_terminal_app", List.of());
    }
    /** Whether the balancer's row still names the same destination and reaches the same application; tells the viewer why not. */
    private static boolean rowStillReaches(Player viewer, Resolution balancer, int port, int row,
                                           com.asagistudio.caac.network.transfer.Endpoint destination, Resolution opened) {
        if (!balancer.pc().loadBalancer(port).destination(row).equals(destination)) {
            message(viewer, "app_changed");
            return false;
        }
        var current = rowResolution(balancer, port, destination);
        if (current.pc() == opened.pc() && current.service() == opened.service()) return true;
        if (current.error() != null) message(viewer, current.error(), current.details().toArray());
        else message(viewer, current.pc() == opened.pc() ? "app_changed" : "disconnected");
        return false;
    }

    private OptionalInt openStorage(ServerPlayer player, Resolution result, int port, Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        return player.openMenu(new SimpleMenuProvider((id, inv, p) ->
            new ChestMenu(DeviceMenu.STORAGE.get(), id, inv, result.pc().storage(port), 6) {
                @Override public boolean clickMenuButton(Player viewer, int button) {
                    if (button != 0 || !(viewer instanceof ServerPlayer server) || !stillValid(viewer)) return false;
                    back.accept(server);
                    return true;
                }
                @Override public boolean stillValid(Player viewer) { return reachable.test(viewer); }
            }, Component.translatable("item.caac.simple_storage_card")));
    }

    private OptionalInt openDhcp(ServerPlayer player, Resolution result, String text, int port, Predicate<Player> reachable,
                                 Consumer<ServerPlayer> back) {
        var lan = result.lan();
        var subnet = lan.gateways().stream().findFirst().map(CableNetwork.Gateway::subnet);
        var inUse = new HashSet<Ipv4Address>();
        for (var ip : lan.addresses()) if (subnet.isEmpty() || subnet.get().allowsHost(ip)) inUse.add(ip);
        var view = new DhcpMenu.View(result.address(), subnet, inUse);
        return DhcpMenu.open(player, Component.translatable("caac.dhcp.title", text), view, result.pc(), port, reachable, back);
    }
    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putString("target", savedTarget());
        out.putInt("target_port", targetPort);
        if (targetFace != null) out.putString("target_face", targetFace.getSerializedName());
    }
    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        targetPort = in.getIntOr("target_port", 0);
        targetFace = Direction.byName(in.getStringOr("target_face", ""));
        var saved = Destination.parse(in.getStringOr("target", ""));
        target = saved.ok() ? Optional.of(saved.destination()) : Optional.empty();
    }
}
