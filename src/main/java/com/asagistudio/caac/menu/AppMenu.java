package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.naming.Destination;
import com.asagistudio.caac.network.naming.NameNote;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.transfer.Endpoint;
import com.asagistudio.caac.network.transfer.ItemTransfer;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * An application screen a terminal opens on a PC port: the Simple Data Transporter, Simple CraftMQ and Simple
 * Consumer. Like the DHCP screen, it stays open while the terminal still reaches the port, and Back returns to the
 * terminal's settings. Slots that only name a kind of item or liquid (a filter, a route) are ghosts: clicking with an item
 * shows one of it there (a container of liquid shows its liquid, or itself with Shift), clicking with an empty hand
 * clears it, and no item moves.
 */
public abstract class AppMenu extends AbstractContainerMenu implements SavedField.Holder {
    private final Predicate<Player> reachable;
    private final Consumer<ServerPlayer> back;
    /** The PC, on the server; it asks what runs at the addresses the screen names. */
    protected final NetworkDeviceEntity pc;

    protected AppMenu(MenuType<?> type, int id, NetworkDeviceEntity pc, Predicate<Player> reachable, Consumer<ServerPlayer> back) {
        super(type, id);
        this.pc = pc;
        this.reachable = reachable;
        this.back = back;
    }

    /** A slot that only names a kind of item. */
    public static class GhostSlot extends Slot {
        public GhostSlot(Container container, int index, int x, int y) { super(container, index, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
    }
    /** A slot that only shows an item and takes no clicks. */
    public static final class ShowSlot extends GhostSlot {
        public ShowSlot(Container container, int index, int x, int y) { super(container, index, x, y); }
    }

    @Override public void clicked(int slotIndex, int button, ContainerInput input, Player player) {
        if (slotIndex >= 0 && slotIndex < slots.size() && slots.get(slotIndex) instanceof GhostSlot ghost) {
            if (!(ghost instanceof ShowSlot) && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
                // A container of liquid names its liquid; with Shift (a quick move) it names the container itself.
                ghost.set(com.asagistudio.caac.item.liquid.LiquidSample.ghost(getCarried(), input == ContainerInput.QUICK_MOVE));
            }
            return;
        }
        super.clicked(slotIndex, button, input, player);
    }
    /** Shift-clicking an item in the inventory shows it in the first empty ghost slot. */
    @Override public ItemStack quickMoveStack(Player player, int index) {
        var stack = slots.get(index).getItem();
        if (stack.isEmpty() || slots.get(index) instanceof GhostSlot) return ItemStack.EMPTY;
        for (var slot : slots) {
            if (slot instanceof GhostSlot ghost && !(ghost instanceof ShowSlot) && !ghost.hasItem()) {
                ghost.set(com.asagistudio.caac.item.liquid.LiquidSample.ghost(stack, false));
                break;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != 0 || !(player instanceof ServerPlayer server) || !stillValid(player)) return false;
        back.accept(server);
        return true;
    }
    @Override public boolean stillValid(Player player) { return reachable.test(player); }

    /** What the server has saved for each destination field, as this side knows it. */
    private final java.util.Map<String, Endpoint> saved = new java.util.HashMap<>();
    @Override public void saved(String field, Endpoint endpoint) { saved.put(field, endpoint); }
    /** What the server has saved for {@code field}, as this side knows it. */
    public Endpoint savedEndpoint(String field) { return saved.getOrDefault(field, Endpoint.NONE); }
    /** Whether {@code field}'s inputs, holding {@code typed} and {@code port}, name what the server has saved for it. */
    public boolean shows(String field, String typed, int port) {
        return SavedField.shows(saved.getOrDefault(field, Endpoint.NONE), typed, port);
    }
    /** On the server: {@code field} now holds {@code endpoint}; {@code player}'s screen hears it at once. */
    protected void accepted(ServerPlayer player, String field, Endpoint endpoint) {
        saved(field, endpoint);
        com.asagistudio.caac.network.payload.SavedDestination.send(player, containerId, field, endpoint);
    }

    /** A change typed on the screen: {@code action} names the field, {@code ip} and {@code port} its value. */
    public abstract void edit(ServerPlayer player, String action, String ip, int port);

    /** Longest text a destination field takes: a name with its domain, or an address. */
    public static final int FIELD_MAX = 32;

    /** Parses what the player typed (an address or a name), or tells them why it is neither. */
    protected static Optional<Endpoint> endpoint(ServerPlayer player, String typed, int port) {
        var parsed = Destination.parse(typed);
        if (!parsed.ok()) {
            NetworkDeviceEntity.message(player, parsed.error(), parsed.details().toArray());
            return Optional.empty();
        }
        if (port < 0) {
            NetworkDeviceEntity.message(player, "invalid_port");
            return Optional.empty();
        }
        return Optional.of(Endpoint.of(parsed.destination(), port));
    }

    /**
     * What runs at {@code endpoint} for the screen's field label (application ordinal + 1, or the device a fuel or
     * buffer belongs to as {@link #DEVICE}), 0 when nothing is reached.
     */
    protected Probe probe(Endpoint endpoint) {
        if (pc == null || !endpoint.set()) return new Probe(0, NameNote.NONE, endpoint);
        var target = ItemTransfer.target(pc, endpoint);
        int app = target.service() != null ? target.service().ordinal() + 1 : target.receiver() != null ? DEVICE : 0;
        return new Probe(app, NameNote.of(endpoint.destination().get(), target.address(), target.nameProblem()), endpoint);
    }
    /**
     * What a field's saved endpoint reaches: the application code and what its name stands for. {@code saved} is the
     * endpoint it was found for, so a menu probes again at once when the field changes.
     */
    protected record Probe(int app, NameNote note, Endpoint saved) {
        static final Probe NONE = new Probe(0, NameNote.NONE, Endpoint.NONE);
        /** The values a menu sends for it: the application code, then the {@link NameNote}'s. */
        int value(int index) { return index == 0 ? app : note.value(index - 1); }
        static final int VALUES = 1 + NameNote.VALUES;
    }
    /** A field label code for a device that takes items without an application. */
    public static final int DEVICE = 1000;
    public static Optional<Service> service(int code) {
        int ordinal = code - 1;
        return ordinal >= 0 && ordinal < Service.values().length ? Optional.of(Service.values()[ordinal]) : Optional.empty();
    }

    protected static void writeEndpoint(RegistryFriendlyByteBuf buf, Endpoint endpoint) {
        buf.writeUtf(endpoint.text(), FIELD_MAX);
        buf.writeVarInt(endpoint.port());
    }
    protected static Endpoint readEndpoint(RegistryFriendlyByteBuf buf) {
        var text = buf.readUtf(FIELD_MAX);
        return Endpoint.parse(text, buf.readVarInt());
    }
    /** The player's inventory, centred under the screen. */
    protected void playerInventory(Inventory inventory, int top) { addStandardInventorySlots(inventory, DeviceMenu.INVENTORY_X, top); }
}
