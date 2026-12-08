package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.battery.BatteryBlockEntity;
import com.asagistudio.caac.power.PowerSettings;
import com.asagistudio.caac.power.SimpleBatteryCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/**
 * A Simple Battery's screen: its charge, what comes in and from how many generators, and what goes out to how many
 * routers. It has nothing to set and no slots. The charge is sent in two halves, being larger than a short, with a
 * check of both: the halves arrive one by one, and the screen shows a charge only once its halves and check agree.
 */
public final class BatteryMenu extends AbstractContainerMenu {
    private static final int FIELDS = 7;
    private final BatteryBlockEntity battery;
    private final ContainerData data;
    /** The last charge whose halves and check agreed, on the client. */
    private int lastStored;

    BatteryMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, (BatteryBlockEntity) null); }
    public BatteryMenu(int id, Inventory inventory, BatteryBlockEntity battery) {
        super(DeviceMenu.BATTERY.get(), id);
        this.battery = battery;
        data = battery == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            @Override public int get(int index) {
                var core = battery.core();
                return switch (index) {
                    case 0 -> core.stored() >>> 16;
                    case 1 -> core.stored() & 65535;
                    case 2 -> Math.min(core.inRate(), Short.MAX_VALUE);
                    case 3 -> Math.min(core.outRate(), Short.MAX_VALUE);
                    case 4 -> Math.min(battery.chargingGenerators(), Short.MAX_VALUE);
                    case 6 -> check(core.stored() >>> 16, core.stored() & 65535);
                    default -> Math.min(battery.poweredRouters(), Short.MAX_VALUE);
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    public int stored() {
        lastStored = stored(data.get(0), data.get(1), data.get(6), lastStored, capacity());
        return lastStored;
    }
    /** The check sent with the halves {@code high} and {@code low} of a charge. */
    static int check(int high, int low) { return ((high & 65535) * 40503 + (low & 65535) * 7 + 1) & 65535; }
    /**
     * The charge from its halves and their {@code check}, as they have arrived; {@code last} while they do not agree
     * yet (one half is newer than the other), so a screen never shows a charge that was never held.
     */
    static int stored(int high, int low, int check, int last, int capacity) {
        if ((check(high, low) & 65535) != (check & 65535)) return last;
        return Math.clamp(((high & 65535) << 16) | (low & 65535), 0, capacity);
    }
    public int capacity() { return PowerSettings.BATTERY_CAPACITY; }
    /** What comes in from generators, and goes out to routers, per tick. */
    public int in() { return data.get(2); }
    public int out() { return data.get(3); }
    /** How many generators charge it, and how many routers draw on it, lately. */
    public int generators() { return data.get(4); }
    public int routers() { return data.get(5); }
    public SimpleBatteryCore.State state() { return SimpleBatteryCore.state(stored(), capacity(), in(), out()); }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return battery == null || Container.stillValidBlockEntity(battery, player); }
}
