package com.asagistudio.caac.menu;

import com.asagistudio.caac.block.machine.crusher.CrusherBlockEntity;
import com.asagistudio.caac.block.machine.hand.HandCrank;
import com.asagistudio.caac.block.machine.hand.HandCrusherBlockEntity;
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
 * A Hand Crusher's screen: the material, the arrow that fills a turn at a time, the dust, how many turns so far, and a
 * Turn button (the same as right-clicking the block). It has no power and no address to show.
 */
public final class HandCrusherMenu extends AbstractContainerMenu {
    /** The "Crush" well, its slots, the arrow, and the column on the right with the turns and the Turn button. */
    public static final int WELL_TOP = 18, WELL_BOTTOM = 74, SLOT_Y = 40, MATERIAL_X = 16, ARROW_X = 40, RESULT_X = 72,
            COLUMN_X = 102, TURNS_Y = 24, TURN_Y = 36, TURN_W = 60, OR_Y = 58, NOTE_Y = 80, INVENTORY_Y = 112;
    /** The button that turns the crank. */
    public static final int TURN_BUTTON = 0;

    private final HandCrusherBlockEntity crusher;
    private final ContainerData data;

    HandCrusherMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, (HandCrusherBlockEntity) null); }
    public HandCrusherMenu(int id, Inventory inventory, HandCrusherBlockEntity crusher) {
        super(DeviceMenu.HAND_CRUSHER.get(), id);
        this.crusher = crusher;
        data = crusher == null ? new SimpleContainerData(1) : new ContainerData() {
            @Override public int get(int index) { return crusher.crank().turns(); }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 1; }
        };
        addDataSlots(data);
        Container items = crusher == null ? new SimpleContainer(2) : crusher;
        addSlot(new Slot(items, HandCrusherBlockEntity.MATERIAL, MATERIAL_X, SLOT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return !CrusherBlockEntity.crushed(stack).isEmpty(); }
        });
        addSlot(new Slot(items, HandCrusherBlockEntity.RESULT, RESULT_X, SLOT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        addStandardInventorySlots(inventory, DeviceMenu.INVENTORY_X, INVENTORY_Y);
    }
    public HandCrusherBlockEntity crusher() { return crusher; }

    /** Turns so far on the material in it. */
    public int turns() { return data.get(0); }
    /** What a turn now would do, from the slots the screen shows. */
    public HandCrank.Turn next() { return HandCrusherBlockEntity.wouldTurn(slots.get(0).getItem(), slots.get(1).getItem()); }

    /** The Turn button: one turn, as right-clicking the block. */
    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != TURN_BUTTON || crusher == null) return false;
        crusher.turn(player);
        return true;
    }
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
    @Override public boolean stillValid(Player player) { return crusher == null || Container.stillValidBlockEntity(crusher, player); }
}
