package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.ItemStorage;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.payload.StorageClick;
import com.asagistudio.caac.network.payload.StorageSync;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple Storage seen through a terminal: every kind it holds with how many, and the player's inventory. The grid
 * is not made of the menu's slots (the screen sorts and searches what it shows); its clicks come as
 * {@link StorageClick} and the server decides them. A click takes a stack of that kind (as many as the item stacks
 * to), a right click half of that, Shift and a click moves a stack into the inventory. Clicking anywhere on the grid
 * with an item in the cursor puts it in with its own kind, a right click one of it; what does not fit stays in the
 * cursor. Shift-clicking the inventory puts that stack in. The kinds reach the screen through {@link StorageSync}.
 */
public final class StorageMenu extends AppMenu implements StorageClick.Target {
    private final ItemStorage storage;
    private final ServerPlayer viewer;
    /** The kinds as the screen shows them; on the server, what the screen was last sent. */
    private List<StorageSync.Entry> shown = List.of();

    StorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, null, null, null, player -> true, player -> {}); }

    private StorageMenu(int id, Inventory inventory, PcBlockEntity pc, ItemStorage storage, ServerPlayer viewer,
                        Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.STORAGE.get(), id, pc, reachable, back);
        this.storage = storage;
        this.viewer = viewer;
        playerInventory(inventory, StorageLayout.INVENTORY_Y);
    }

    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var storage = pc.storage(port);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new StorageMenu(id, inventory, pc, storage, (ServerPlayer) p, reachable, back), title), buf -> {});
    }

    /** The kinds held, in the order they came in, as this side knows them. */
    public List<StorageSync.Entry> shown() { return shown; }
    /** Every item held, as this side knows it. */
    public int total() {
        int total = 0;
        for (var entry : shown) total += entry.count();
        return total;
    }
    /** On the client: the kinds as the server sent them. */
    public void synced(List<StorageSync.Entry> kinds) { shown = List.copyOf(kinds); }

    private List<StorageSync.Entry> now() {
        var now = new ArrayList<StorageSync.Entry>(storage.kinds());
        for (int index = 0; index < storage.kinds(); index++) now.add(new StorageSync.Entry(storage.kind(index).toStack(1), storage.count(index)));
        return now;
    }
    private static boolean same(List<StorageSync.Entry> a, List<StorageSync.Entry> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++)
            if (a.get(i).count() != b.get(i).count() || !ItemStack.isSameItemSameComponents(a.get(i).kind(), b.get(i).kind())) return false;
        return true;
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (storage == null || viewer == null) return;
        var now = now();
        if (!same(now, shown)) {
            shown = now;
            StorageSync.send(viewer, containerId, now);
        }
    }

    @Override public void storageClick(ServerPlayer player, int button, boolean shift, ItemStack item, FluidStack liquid) {
        click(player, button, shift, item);
    }
    /**
     * What a click on the grid does, on the server: with an item in the cursor, puts it in (a right click one);
     * otherwise takes from {@code kind}: a stack, half a stack with a right click, or a stack into the inventory with
     * Shift.
     */
    public void click(Player player, int button, boolean shift, ItemStack kind) {
        if (storage == null) return;
        var carried = getCarried();
        if (!carried.isEmpty()) {
            int put = storage.insert(carried.copyWithCount(button == 1 ? 1 : carried.getCount()));
            carried.shrink(put);
            setCarried(carried);
            return;
        }
        if (kind.isEmpty()) return;
        var resource = ItemResource.of(kind);
        int stack = Math.min(storage.countOf(resource), Math.max(1, resource.getMaxStackSize()));
        if (stack == 0) return;
        if (shift) {
            int fits = Math.min(stack, room(player.getInventory(), kind));
            if (fits > 0) player.getInventory().add(storage.extract(resource, fits));
        } else {
            setCarried(storage.extract(resource, button == 1 ? (stack + 1) / 2 : stack));
        }
    }
    /** How many of {@code kind} the inventory's 36 slots (the hotbar and the three rows) take. */
    private static int room(Inventory inventory, ItemStack kind) {
        int room = 0;
        for (int slot = 0; slot < 36; slot++) {
            var held = inventory.getItem(slot);
            int most = Math.min(kind.getMaxStackSize(), inventory.getMaxStackSize(kind));
            if (held.isEmpty()) room += most;
            else if (ItemStack.isSameItemSameComponents(held, kind)) room += Math.max(0, most - held.getCount());
        }
        return room;
    }

    /** Shift-clicking a stack in the inventory puts as much of it in as fits; the rest stays. */
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (storage == null || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        var stack = slot.getItem();
        int put = storage.insert(stack);
        if (put > 0) {
            stack.shrink(put);
            slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        return ItemStack.EMPTY;
    }

    /** The storage screen has no fields. */
    @Override public void edit(ServerPlayer player, String action, String ip, int port) {}
}
