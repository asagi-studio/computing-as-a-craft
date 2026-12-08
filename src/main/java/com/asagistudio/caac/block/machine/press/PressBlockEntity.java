package com.asagistudio.caac.block.machine.press;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.MachineBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.item.material.MaterialTags;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

/**
 * The Simple Press. Its two mold slots are its ports 0 and 1: what is sent to a port is pressed in that port's mold,
 * so the port a sender names decides the mold. A Plate Mold presses an ingot into a plate; a Wire Mold presses a
 * copper plate into three copper wire. Molds do not wear. One piece every {@link #DURATION} ticks, the ports in turn.
 */
public final class PressBlockEntity extends MachineBlockEntity {
    public static final Layout LAYOUT = new Layout(2, 1, 1, 1);
    /** Four seconds a piece. */
    public static final int DURATION = 80;
    public static final int USE = 8;

    public PressBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.PRESS_ENTITY.get(), pos, state, LAYOUT, DURATION); }

    @Override protected int workUse() { return USE; }
    @Override public boolean isTool(ItemStack stack) { return stack.is(ModItems.PLATE_MOLD.get()) || stack.is(ModItems.WIRE_MOLD.get()); }
    @Override public boolean acceptsWith(ItemStack tool, int index, ItemStack stack) { return !pressed(tool, stack).isEmpty(); }
    @Override protected Optional<Work> work(int port) {
        var material = input(port, 0);
        if (material.isEmpty()) return Optional.empty();
        var made = pressed(tool(port), material);
        return made.isEmpty() ? Optional.empty() : Optional.of(new Work(new int[] {1}, List.of(made)));
    }

    /** What {@code mold} presses one of {@code material} into, or nothing when the mold does not take it. */
    public static ItemStack pressed(ItemStack mold, ItemStack material) {
        if (mold.is(ModItems.PLATE_MOLD.get())) {
            if (material.is(Tags.Items.INGOTS_IRON)) return new ItemStack(ModItems.IRON_PLATE.get());
            if (material.is(Tags.Items.INGOTS_COPPER)) return new ItemStack(ModItems.COPPER_PLATE.get());
        }
        if (mold.is(ModItems.WIRE_MOLD.get()) && material.is(MaterialTags.PLATES_COPPER)) return new ItemStack(ModItems.COPPER_WIRE.get(), 3);
        return ItemStack.EMPTY;
    }
}
