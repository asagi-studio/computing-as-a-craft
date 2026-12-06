package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.DataTransporter;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.FilterMode;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferSpeed;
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

/** A Simple Data Transporter seen through a terminal: From, To, the filter, the speed and what it is doing. */
public final class TransporterMenu extends AppMenu {
    public static final int FILTER_Y = 105, FILTER_STEP = 21, INVENTORY_Y = 174;
    /** Speed, status, its application, the filter mode, then what From and To reach. */
    private static final int HEAD = 4, FIELDS = HEAD + Probe.VALUES * 2;
    private final DataTransporter transporter;
    private final ContainerData data;
    /** What the fields showed when the screen opened. */
    public final Endpoint from, to;
    /** Whether the From and To fields, holding {@code typed} and {@code port}, name what the transporter has saved now. */
    public boolean fromShows(String typed, int port) { return shows("from", typed, port); }
    public boolean toShows(String typed, int port) { return shows("to", typed, port); }

    TransporterMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, null, readEndpoint(buf), readEndpoint(buf), player -> true, player -> {});
    }
    private TransporterMenu(int id, Inventory inventory, PcBlockEntity pc, DataTransporter transporter, Endpoint from, Endpoint to,
                            Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.TRANSPORTER.get(), id, pc, reachable, back);
        this.transporter = transporter;
        this.from = from;
        this.to = to;
        saved("from", from);
        saved("to", to);
        Container filter = transporter == null ? new SimpleContainer(TransferSettings.FILTER_SLOTS) : transporter.filter();
        for (int i = 0; i < TransferSettings.FILTER_SLOTS; i++) addSlot(new GhostSlot(filter, i, 12 + i * FILTER_STEP, FILTER_Y));
        playerInventory(inventory, INVENTORY_Y);
        data = transporter == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            private long second = Long.MIN_VALUE;
            private Probe fromProbe = Probe.NONE, toProbe = Probe.NONE;
            @Override public int get(int index) {
                long now = pc.getLevel().getGameTime() / 20;
                // Once a second, and at once after a Set, so the screen shows what a new destination reaches.
                if (now != second || !fromProbe.saved().equals(transporter.from()) || !toProbe.saved().equals(transporter.to())) {
                    second = now;
                    fromProbe = probe(transporter.from());
                    toProbe = probe(transporter.to());
                }
                if (index >= HEAD) {
                    int i = index - HEAD;
                    return i < Probe.VALUES ? fromProbe.value(i) : toProbe.value(i - Probe.VALUES);
                }
                return switch (index) {
                    case 0 -> transporter.speed().ordinal();
                    case 1 -> transporter.status().ordinal();
                    case 2 -> transporter.statusService().map(s -> s.ordinal() + 1).orElse(0);
                    default -> transporter.filterMode().ordinal();
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var transporter = pc.transporter(port);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new TransporterMenu(id, inventory, pc, transporter, transporter.from(), transporter.to(), reachable, back), title), buf -> {
            writeEndpoint(buf, transporter.from());
            writeEndpoint(buf, transporter.to());
        });
    }

    public TransferSpeed speed() { return TransferSpeed.byOrdinal(data.get(0)); }
    public TransferStatus status() { return TransferStatus.byOrdinal(data.get(1)); }
    public int statusService() { return data.get(2); }
    public FilterMode filterMode() { return FilterMode.byOrdinal(data.get(3)); }
    public int fromApp() { return data.get(HEAD); }
    public int toApp() { return data.get(HEAD + Probe.VALUES); }
    /** What the saved From and To names stand for now. */
    public NameNote fromNote() { return note(HEAD + 1); }
    public NameNote toNote() { return note(HEAD + Probe.VALUES + 1); }
    private NameNote note(int at) { return NameNote.read(data.get(at), data.get(at + 1), data.get(at + 2)); }

    @Override public void edit(ServerPlayer player, String action, String ip, int port) {
        switch (action) {
            case "faster" -> transporter.setSpeed(transporter.speed().faster());
            case "slower" -> transporter.setSpeed(transporter.speed().slower());
            case "mode" -> transporter.setFilterMode(transporter.filterMode().toggled());
            case "from" -> endpoint(player, ip, port).ifPresent(endpoint -> {
                transporter.setFrom(endpoint);
                accepted(player, action, endpoint);
            });
            case "to" -> endpoint(player, ip, port).ifPresent(endpoint -> {
                transporter.setTo(endpoint);
                accepted(player, action, endpoint);
            });
            default -> { return; }
        }
        pc.setChanged();
    }
    /** For tests: the transporter this menu edits. */
    public DataTransporter transporter() { return transporter; }
}
