package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.LiquidStorage;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.payload.LiquidStorageSync;
import java.util.Arrays;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Liquid Storage seen through a terminal: its {@link LiquidStorage#SLOTS} slots like a large chest, and the
 * player's inventory. Clicking a slot with a container of liquid (a bucket, another mod's tank, a Simple Liquid Tank)
 * pours in as much as fits, into that slot first; clicking with an empty container draws out of that slot as much as
 * the container holds. The slots' liquid reaches the screen through {@link LiquidStorageSync}, while it is open.
 */
public final class LiquidStorageMenu extends AppMenu {
    /** The grid's top left corner, the same as the player's inventory below it. */
    public static final int GRID_X = DeviceMenu.INVENTORY_X, GRID_Y = 30, INVENTORY_Y = GRID_Y + 6 * 18 + 14;
    private final LiquidStorage storage;
    private final ServerPlayer viewer;
    /** What each slot holds, as the screen shows it; on the server, what the screen was last sent. */
    private final FluidStack[] shown = new FluidStack[LiquidStorage.SLOTS];

    LiquidStorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, null, null, null, player -> true, player -> {}); }

    private LiquidStorageMenu(int id, Inventory inventory, PcBlockEntity pc, LiquidStorage storage, ServerPlayer viewer,
                              Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.LIQUID_STORAGE.get(), id, pc, reachable, back);
        this.storage = storage;
        this.viewer = viewer;
        Arrays.fill(shown, FluidStack.EMPTY);
        playerInventory(inventory, INVENTORY_Y);
    }

    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var storage = pc.liquids(port);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new LiquidStorageMenu(id, inventory, pc, storage, (ServerPlayer) p, reachable, back), title), buf -> {});
    }

    /** What slot {@code slot} holds, as this side knows it. */
    public FluidStack slot(int slot) { return shown[slot]; }
    /** Everything held, in mB, as this side knows it. */
    public long total() {
        long total = 0;
        for (var stack : shown) total += stack.getAmount();
        return total;
    }
    /** On the client: the slots as the server sent them. */
    public void synced(List<FluidStack> slots) {
        for (int i = 0; i < Math.min(slots.size(), shown.length); i++) shown[i] = slots.get(i);
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (storage == null || viewer == null) return;
        boolean changed = false;
        for (int slot = 0; slot < LiquidStorage.SLOTS; slot++) {
            var now = storage.liquid(slot).toStack(storage.amount(slot));
            if (!FluidStack.matches(now, shown[slot])) {
                shown[slot] = now;
                changed = true;
            }
        }
        if (changed) LiquidStorageSync.send(viewer, containerId, List.of(shown));
    }

    /** A click on slot {@code port}: pours in from the container in the cursor, or draws out into it. */
    @Override public void edit(ServerPlayer player, String action, String ip, int port) {
        if (!action.equals("slot") || port < 0 || port >= LiquidStorage.SLOTS || getCarried().isEmpty()) return;
        click(player, port);
    }
    /** Pours from, or draws into, the container {@code player} holds in the cursor, at slot {@code slot}. */
    public void click(Player player, int slot) {
        // One container at a time: a stack of empty buckets would otherwise share one bucket's worth and take none.
        var container = ItemAccess.forPlayerCursor(player, this).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (container == null) return;
        var held = FluidResource.EMPTY;
        for (int i = 0; i < container.size() && held.isEmpty(); i++) if (container.getAmountAsLong(i) > 0) held = container.getResource(i);
        if (!held.isEmpty()) pour(container, held, slot);
        else draw(container, slot);
    }
    private void pour(net.neoforged.neoforge.transfer.ResourceHandler<FluidResource> container, FluidResource liquid, int slot) {
        int room = storage.room(liquid, Integer.MAX_VALUE);
        if (room <= 0) return;
        int poured;
        try (var tx = Transaction.openRoot()) {
            poured = container.extract(liquid, room, tx);
            if (poured <= 0) return;
            tx.commit();
        }
        storage.fill(slot, liquid, poured);
    }
    private void draw(net.neoforged.neoforge.transfer.ResourceHandler<FluidResource> container, int slot) {
        var liquid = storage.liquid(slot);
        if (liquid.isEmpty()) return;
        int drawn;
        try (var tx = Transaction.openRoot()) {
            drawn = container.insert(liquid, storage.amount(slot), tx);
            if (drawn <= 0) return;
            tx.commit();
        }
        storage.drain(slot, drawn);
    }

    /** Shift-clicking the inventory moves nothing: liquid goes in by clicking a slot. */
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
