package com.asagistudio.caac.menu;

import com.asagistudio.caac.application.LiquidStorage;
import com.asagistudio.caac.block.computer.pc.PcBlockEntity;
import com.asagistudio.caac.network.payload.LiquidStorageSync;
import com.asagistudio.caac.network.payload.StorageClick;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Liquid Storage seen through a terminal, laid out like the Simple Storage: every liquid it holds with how
 * much, and the player's inventory. Clicking the grid with a container of liquid (a bucket, another mod's tank) pours
 * in as much as fits, into that liquid's own kind wherever it was clicked; clicking a liquid with an empty container
 * draws out of it as much as the container holds. The liquids reach the screen through {@link LiquidStorageSync},
 * while it is open.
 */
public final class LiquidStorageMenu extends AppMenu implements StorageClick.Target {
    private final LiquidStorage storage;
    private final ServerPlayer viewer;
    /** The liquids as the screen shows them; on the server, what the screen was last sent. */
    private List<FluidStack> shown = List.of();

    LiquidStorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, null, null, null, player -> true, player -> {}); }

    private LiquidStorageMenu(int id, Inventory inventory, PcBlockEntity pc, LiquidStorage storage, ServerPlayer viewer,
                              Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(DeviceMenu.LIQUID_STORAGE.get(), id, pc, reachable, back);
        this.storage = storage;
        this.viewer = viewer;
        playerInventory(inventory, StorageLayout.INVENTORY_Y);
    }

    public static OptionalInt open(ServerPlayer player, Component title, PcBlockEntity pc, int port,
                                   Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        var storage = pc.liquids(port);
        return player.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new LiquidStorageMenu(id, inventory, pc, storage, (ServerPlayer) p, reachable, back), title), buf -> {});
    }

    /** The liquids held, in the order they came in, as this side knows them. */
    public List<FluidStack> shown() { return shown; }
    /** Everything held, in mB, as this side knows it. */
    public long total() {
        long total = 0;
        for (var stack : shown) total += stack.getAmount();
        return total;
    }
    /** On the client: the liquids as the server sent them. */
    public void synced(List<FluidStack> liquids) { shown = List.copyOf(liquids); }

    private List<FluidStack> now() {
        var now = new ArrayList<FluidStack>(storage.kinds());
        for (int index = 0; index < storage.kinds(); index++) now.add(storage.liquid(index).toStack(storage.amount(index)));
        return now;
    }
    private static boolean same(List<FluidStack> a, List<FluidStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!FluidStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (storage == null || viewer == null) return;
        var now = now();
        if (!same(now, shown)) {
            shown = now;
            LiquidStorageSync.send(viewer, containerId, now);
        }
    }

    @Override public void storageClick(ServerPlayer player, int button, boolean shift, ItemStack item, FluidStack liquid) {
        if (!getCarried().isEmpty()) click(player, liquid.isEmpty() ? FluidResource.EMPTY : FluidResource.of(liquid));
    }
    /** The liquid in {@code stack}, if it is a container holding some; empty for an empty container or anything else. */
    public static FluidResource held(ItemStack stack) {
        if (stack.isEmpty()) return FluidResource.EMPTY;
        var container = ItemAccess.forStack(stack.copyWithCount(1)).getCapability(Capabilities.Fluid.ITEM);
        if (container == null) return FluidResource.EMPTY;
        for (int i = 0; i < container.size(); i++) if (container.getAmountAsLong(i) > 0) return container.getResource(i);
        return FluidResource.EMPTY;
    }
    /**
     * Pours from, or draws into, the container {@code player} holds in the cursor: a container with liquid pours
     * into that liquid's kind, an empty one draws {@code clicked}.
     */
    public void click(Player player, FluidResource clicked) {
        if (storage == null) return;
        // One container at a time: a stack of empty buckets would otherwise share one bucket's worth and take none.
        var container = ItemAccess.forPlayerCursor(player, this).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (container == null) return;
        var held = FluidResource.EMPTY;
        for (int i = 0; i < container.size() && held.isEmpty(); i++) if (container.getAmountAsLong(i) > 0) held = container.getResource(i);
        if (!held.isEmpty()) pour(container, held);
        else draw(container, clicked);
    }
    private void pour(ResourceHandler<FluidResource> container, FluidResource liquid) {
        int room = storage.room(liquid, Integer.MAX_VALUE);
        if (room <= 0) return;
        int poured;
        try (var tx = Transaction.openRoot()) {
            poured = container.extract(liquid, room, tx);
            if (poured <= 0) return;
            tx.commit();
        }
        storage.fill(liquid, poured);
    }
    private void draw(ResourceHandler<FluidResource> container, FluidResource liquid) {
        int held = liquid.isEmpty() ? 0 : storage.amountOf(liquid);
        if (held <= 0) return;
        int drawn;
        try (var tx = Transaction.openRoot()) {
            drawn = container.insert(liquid, held, tx);
            if (drawn <= 0) return;
            tx.commit();
        }
        storage.drain(liquid, drawn);
    }

    /** Shift-clicking the inventory moves nothing: liquid goes in by clicking the grid. */
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    /** The liquid storage screen has no fields. */
    @Override public void edit(ServerPlayer player, String action, String ip, int port) {}
}
