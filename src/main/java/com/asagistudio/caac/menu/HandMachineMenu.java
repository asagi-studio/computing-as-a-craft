package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.machine.hand.HandCrank;
import com.asagistudio.caac.block.machine.hand.HandMachineBlockEntity;
import com.asagistudio.caac.block.machine.hand.HandWork;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A hand machine's screen: only for putting the material in and taking the result out. It shows the material, the
 * arrow that fills a turn at a time, the result, the turns so far and that the block is turned by right-clicking it.
 * It has no button to turn the crank, and no power and no address to show.
 */
public final class HandMachineMenu extends AbstractContainerMenu {
    /** The well, its slots, the arrow, and the column on the right with the turns and how to turn it. */
    public static final int WELL_TOP = 18, WELL_BOTTOM = 74, SLOT_Y = 40, MATERIAL_X = 16, ARROW_X = 40, RESULT_X = 72,
            COLUMN_X = 102, TURNS_Y = 24, CLICK_Y = 40, NOTE_Y = 80, INVENTORY_Y = 112;

    private final HandMachineBlockEntity machine;
    private final HandWork work;
    private final ContainerData data;

    HandMachineMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, null, buf.readEnum(HandWork.class)); }
    public HandMachineMenu(int id, Inventory inventory, HandMachineBlockEntity machine) { this(id, inventory, machine, machine.work()); }
    private HandMachineMenu(int id, Inventory inventory, HandMachineBlockEntity machine, HandWork work) {
        super(DeviceMenu.HAND_MACHINE.get(), id);
        this.machine = machine;
        this.work = work;
        data = machine == null ? new SimpleContainerData(1) : new ContainerData() {
            @Override public int get(int index) { return machine.crank().turns(); }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 1; }
        };
        addDataSlots(data);
        Container items = machine == null ? new SimpleContainer(2) : machine;
        addSlot(new Slot(items, HandMachineBlockEntity.MATERIAL, MATERIAL_X, SLOT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return !work().made(stack).isEmpty(); }
        });
        addSlot(new Slot(items, HandMachineBlockEntity.RESULT, RESULT_X, SLOT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        addStandardInventorySlots(inventory, DeviceMenu.INVENTORY_X, INVENTORY_Y);
    }
    public HandMachineBlockEntity machine() { return machine; }

    /** Which machine this is: the client is told when the screen opens. */
    public HandWork work() { return work; }
    /** Turns so far on the material in it. */
    public int turns() { return data.get(0); }
    /** What a turn now would do, from the slots the screen shows. */
    public HandCrank.Turn next() { return HandMachineBlockEntity.wouldTurn(work(), slots.get(0).getItem(), slots.get(1).getItem()); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved = index < 2 ? moveItemStackTo(stack, 2, slots.size(), true)
                : slots.get(0).mayPlace(stack) && moveItemStackTo(stack, 0, 1, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
    @Override public boolean stillValid(Player player) { return machine == null || Container.stillValidBlockEntity(machine, player); }
}
