package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.LoadBalancer;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.balance.BalancedTransfer;
import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;

/**
 * A Simple Load Balancer seen through a terminal: its destinations, each with what it reaches, how many items it
 * passed on or why it is passed over, and Configure, which opens that destination's own screen.
 */
public final class LoadBalancerMenu extends AppMenu {
    public static final int ROWS = LoadBalancer.ROWS;
    /** Per row: why it is passed over (status ordinal + 1, 0 for nothing), the items it passed on in two halves, then what it reaches. */
    private static final int ROW_VALUES = 3 + Probe.VALUES, FIELDS = ROWS * ROW_VALUES;
    private final LoadBalancer balancer;
    private final ContainerData data;
    private final BiConsumer<ServerPlayer, Integer> configure;
    /** What each row's fields showed when the screen opened. */
    public final Endpoint[] destinations = new Endpoint[ROWS];
    /** Whether row {@code row}'s fields, holding {@code typed} and {@code port}, name what the balancer has saved now. */
    public boolean rowShows(int row, String typed, int port) { return shows(field(row), typed, port); }
    /** Whether row {@code row} has a destination saved now: only then can Configure open it. */
    public boolean rowSet(int row) { return savedEndpoint(field(row)).set(); }
    private static String field(int row) { return "dest" + row; }

    LoadBalancerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, null, 0, null, readRows(buf), player -> true, player -> {}, (player, row) -> {});
    }
    private static Endpoint[] readRows(RegistryFriendlyByteBuf buf) {
        var rows = new Endpoint[ROWS];
        for (int i = 0; i < ROWS; i++) rows[i] = readEndpoint(buf);
        return rows;
    }
    private LoadBalancerMenu(int id, PcBlockEntity pc, int port, LoadBalancer balancer, Endpoint[] destinations, Predicate<Player> reachable,
                             Consumer<ServerPlayer> back, BiConsumer<ServerPlayer, Integer> configure) {
        super(DeviceMenu.BALANCER.get(), id, pc, reachable, back);
        this.balancer = balancer;
        this.configure = configure;
        System.arraycopy(destinations, 0, this.destinations, 0, ROWS);
        for (int i = 0; i < ROWS; i++) saved(field(i), destinations[i]);
        data = balancer == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            private long second = Long.MIN_VALUE;
            private final Probe[] probes = new Probe[ROWS];
            private final TransferStatus[] checks = new TransferStatus[ROWS];
            { java.util.Arrays.fill(probes, Probe.NONE); }
            @Override public int get(int index) {
                long now = pc.getLevel().getGameTime() / 20;
                boolean changed = false;
                for (int i = 0; i < ROWS; i++) changed |= !probes[i].saved().equals(balancer.destination(i));
                // Once a second, and at once after a Set, so a row shows what its new destination is.
                if (now != second || changed) {
                    second = now;
                    for (int i = 0; i < ROWS; i++) {
                        probes[i] = probe(balancer.destination(i));
                        checks[i] = BalancedTransfer.check(pc, port, balancer.destination(i));
                    }
                }
                int row = index / ROW_VALUES, value = index % ROW_VALUES;
                return switch (value) {
                    case 0 -> reason(row, checks[row]).map(s -> s.ordinal() + 1).orElse(0);
                    case 1 -> balancer.sent(row) >>> 16;
                    case 2 -> balancer.sent(row) & 65535;
                    default -> probes[row].value(value - 3);
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }
    /**
     * Why a set row is passed over now: what is wrong with the way there or the device ({@code check}), else what it
     * last answered when it could not serve (full, read by another consumer). Empty while it serves.
     */
    private Optional<TransferStatus> reason(int row, TransferStatus check) {
        if (!balancer.destination(row).set()) return Optional.empty();
        if (check != null) return Optional.of(check);
        var state = balancer.state(row);
        return state == null || state.fine() ? Optional.empty() : Optional.of(state);
    }

    /** Opens the balancer on {@code port} of {@code pc}; {@code configure} opens the screen of one of its destinations. */
    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port, Predicate<Player> reachable,
                                   Consumer<ServerPlayer> back, BiConsumer<ServerPlayer, Integer> configure) {
        var balancer = pc.loadBalancer(port);
        var rows = new Endpoint[ROWS];
        for (int i = 0; i < ROWS; i++) rows[i] = balancer.destination(i);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new LoadBalancerMenu(id, pc, port, balancer, rows, reachable, back, configure), title), buf -> {
            for (var row : rows) writeEndpoint(buf, row);
        });
    }

    /** Why row {@code row} is passed over now, or empty while it serves (or is not set). */
    public Optional<TransferStatus> reason(int row) {
        int code = data.get(row * ROW_VALUES);
        return code == 0 ? Optional.empty() : Optional.of(TransferStatus.byOrdinal(code - 1));
    }
    /** How many items row {@code row} has passed on. */
    public int sent(int row) { return (data.get(row * ROW_VALUES + 1) << 16) | (data.get(row * ROW_VALUES + 2) & 65535); }
    /** What row {@code row}'s saved destination reaches: an application code as {@link AppMenu#probe} gives it. */
    public int rowApp(int row) { return data.get(row * ROW_VALUES + 3); }
    public NameNote rowNote(int row) {
        int at = row * ROW_VALUES + 4;
        return NameNote.read(data.get(at), data.get(at + 1), data.get(at + 2));
    }

    @Override public void edit(ServerPlayer player, String action, String ip, int port) {
        if (action.length() != 5 && action.length() != 4) return;
        int row = action.charAt(action.length() - 1) - '0';
        if (row < 0 || row >= ROWS) return;
        var kind = action.substring(0, action.length() - 1);
        if (kind.equals("cfg")) {
            configure.accept(player, row);
            return;
        }
        if (!kind.equals("dest")) return;
        if (ip.isEmpty()) {
            balancer.setDestination(row, Endpoint.NONE);
            accepted(player, action, Endpoint.NONE);
        } else endpoint(player, ip, port).ifPresent(endpoint -> {
            balancer.setDestination(row, endpoint);
            accepted(player, action, endpoint);
        });
        pc.setChanged();
    }
    /** For tests: the balancer this menu edits. */
    public LoadBalancer balancer() { return balancer; }
}
