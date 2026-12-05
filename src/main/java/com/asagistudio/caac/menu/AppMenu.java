package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.network.address.Ipv4Address;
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
 * terminal's settings. Item slots that only name a kind of item (a filter, a route) are ghosts: clicking with an item
 * shows one of it there, clicking with an empty hand clears it, and no item moves.
 */
public abstract class AppMenu extends AbstractContainerMenu {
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
                ghost.set(getCarried().isEmpty() ? ItemStack.EMPTY : getCarried().copyWithCount(1));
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
                ghost.set(stack.copyWithCount(1));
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

    /** A change typed on the screen: {@code action} names the field, {@code ip} and {@code port} its value. */
    public abstract void edit(ServerPlayer player, String action, String ip, int port);

    /** Parses what the player typed, or tells them it is no address. */
    protected static Optional<Endpoint> endpoint(ServerPlayer player, String ip, int port) {
        var address = Ipv4Address.parse(ip);
        if (address.isEmpty() || port < 0) {
            NetworkDeviceEntity.message(player, address.isEmpty() ? "invalid" : "invalid_port");
            return Optional.empty();
        }
        return Optional.of(Endpoint.of(address.get(), port));
    }

    /**
     * What runs at {@code endpoint} for the screen's field label (application ordinal + 1, or the device a fuel or
     * buffer belongs to as {@link #DEVICE}), 0 when nothing is reached.
     */
    protected int probe(Endpoint endpoint) {
        if (pc == null || !endpoint.set()) return 0;
        var target = ItemTransfer.target(pc, endpoint.address(), endpoint.port());
        if (target.service() != null) return target.service().ordinal() + 1;
        return target.receiver() != null ? DEVICE : 0;
    }
    /** A field label code for a device that takes items without an application. */
    public static final int DEVICE = 1000;
    public static Optional<Service> service(int code) {
        int ordinal = code - 1;
        return ordinal >= 0 && ordinal < Service.values().length ? Optional.of(Service.values()[ordinal]) : Optional.empty();
    }

    protected static void writeEndpoint(RegistryFriendlyByteBuf buf, Endpoint endpoint) {
        buf.writeUtf(endpoint.addressText(), 15);
        buf.writeVarInt(endpoint.port());
    }
    protected static Endpoint readEndpoint(RegistryFriendlyByteBuf buf) {
        var address = Ipv4Address.parse(buf.readUtf(15));
        int port = buf.readVarInt();
        return address.map(ip -> Endpoint.of(ip, port)).orElse(Endpoint.NONE);
    }
    /** The player's inventory, centred under the screen. */
    protected void playerInventory(Inventory inventory, int top) { addStandardInventorySlots(inventory, DeviceMenu.INVENTORY_X, top); }
}
