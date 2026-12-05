package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.CraftMq;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/**
 * A Simple CraftMQ seen through a terminal: how full its topic is, the item that goes next, the consumer that reads it,
 * and the last {@link TransferSettings#HISTORY_SECONDS} seconds of events in and out and of the lag. The history stays
 * on the server and is sent only while this screen is open.
 */
public final class CraftMqMenu extends AppMenu {
    public static final int NEXT_X = 12, NEXT_Y = 50;
    private static final int HISTORY = TransferSettings.HISTORY_SECONDS;
    private static final int HEAD = 7, FIELDS = HEAD + HISTORY * 3;
    private final ContainerData data;
    private final SimpleContainer next = new SimpleContainer(1);
    private final CraftMq queue;

    CraftMqMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, null, null, player -> true, player -> {}); }

    private CraftMqMenu(int id, PcBlockEntity pc, CraftMq queue, Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.CRAFTMQ.get(), id, pc, reachable, back);
        this.queue = queue;
        addSlot(new ShowSlot(next, 0, NEXT_X, NEXT_Y));
        data = queue == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            private long tick = Long.MIN_VALUE;
            private int[] in = new int[HISTORY], out = new int[HISTORY], lag = new int[HISTORY];
            @Override public int get(int index) {
                long now = pc.getLevel().getGameTime();
                if (now != tick) {
                    tick = now;
                    in = queue.meter().inHistory();
                    out = queue.meter().outHistory();
                    lag = queue.meter().lagHistory();
                }
                var reader = queue.reader(now);
                int bits = reader.flatMap(r -> Ipv4Address.parse(r.label().split(":")[0])).map(Ipv4Address::bits).orElse(0);
                if (index >= HEAD) {
                    int i = index - HEAD;
                    return i < HISTORY ? in[i] : i < HISTORY * 2 ? out[i - HISTORY] : lag[i - HISTORY * 2];
                }
                return switch (index) {
                    case 0 -> queue.topic().size();
                    case 1 -> reader.map(CraftMq.Reader::unrouted).orElse(0);
                    case 2 -> reader.isPresent() ? 1 : 0;
                    case 3 -> reader.map(r -> r.status().ordinal()).orElse(0);
                    case 4 -> bits >>> 16;
                    case 5 -> bits & 65535;
                    default -> reader.map(CraftMq.Reader::port).orElse(0);
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var queue = pc.queue(port);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new CraftMqMenu(id, pc, queue, reachable, back), title), buf -> {});
    }

    @Override public void broadcastChanges() {
        if (queue != null) {
            var head = queue.topic().head().map(kind -> kind.toStack(1)).orElse(ItemStack.EMPTY);
            if (!ItemStack.matches(head, next.getItem(0))) next.setItem(0, head);
        }
        super.broadcastChanges();
    }

    public int lag() { return data.get(0); }
    public int capacity() { return TransferSettings.CRAFTMQ_CAPACITY; }
    public int unrouted() { return data.get(1); }
    /** The consumer reading the queue, as "IP:port", while one reads it. */
    public Optional<String> reader() {
        if (data.get(2) == 0) return Optional.empty();
        return Optional.of(new Ipv4Address((data.get(4) << 16) | (data.get(5) & 65535)) + ":" + data.get(6));
    }
    public TransferStatus readerStatus() { return TransferStatus.byOrdinal(data.get(3)); }
    public int in(int second) { return data.get(HEAD + second); }
    public int out(int second) { return data.get(HEAD + HISTORY + second); }
    public int lagAt(int second) { return data.get(HEAD + HISTORY * 2 + second); }
    public int history() { return HISTORY; }

    @Override public void edit(ServerPlayer player, String action, String ip, int port) {}
}
