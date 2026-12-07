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
 * routers. It has nothing to set and no slots. The charge is sent in two halves, being larger than a short.
 */
public final class BatteryMenu extends AbstractContainerMenu {
    private static final int FIELDS = 6;
    private final BatteryBlockEntity battery;
    private final ContainerData data;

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
                    default -> Math.min(battery.poweredRouters(), Short.MAX_VALUE);
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    public int stored() { return (data.get(0) << 16) | (data.get(1) & 65535); }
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
