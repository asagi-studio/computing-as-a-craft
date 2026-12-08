package com.asagistudio.caac.block.machine.crusher;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.MachineBlockEntity;
import com.asagistudio.caac.item.ModItems;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

/**
 * The Simple Crusher: one port (0). It crushes raw iron, copper or gold, or their ore blocks, into two dusts each;
 * a furnace smelts a dust into an ingot, so an ore gives two ingots. One piece every {@link #DURATION} ticks.
 */
public final class CrusherBlockEntity extends MachineBlockEntity {
    public static final Layout LAYOUT = new Layout(1, 0, 1, 1);
    /** Six seconds a piece. */
    public static final int DURATION = 120;
    public static final int USE = 16;

    public CrusherBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.CRUSHER_ENTITY.get(), pos, state, LAYOUT, DURATION); }

    @Override protected int workUse() { return USE; }
    @Override public boolean isTool(ItemStack stack) { return false; }
    @Override public boolean acceptsWith(ItemStack tool, int index, ItemStack stack) { return !crushed(stack).isEmpty(); }
    @Override protected Optional<Work> work(int port) {
        var made = crushed(input(port, 0));
        return made.isEmpty() ? Optional.empty() : Optional.of(new Work(new int[] {1}, List.of(made)));
    }

    /** The dust one of {@code material} crushes into, or nothing for anything else. */
    public static ItemStack crushed(ItemStack material) {
        if (material.isEmpty()) return ItemStack.EMPTY;
        if (material.is(Tags.Items.RAW_MATERIALS_IRON) || material.is(Tags.Items.ORES_IRON)) return new ItemStack(ModItems.IRON_DUST.get(), 2);
        if (material.is(Tags.Items.RAW_MATERIALS_COPPER) || material.is(Tags.Items.ORES_COPPER)) return new ItemStack(ModItems.COPPER_DUST.get(), 2);
        if (material.is(Tags.Items.RAW_MATERIALS_GOLD) || material.is(Tags.Items.ORES_GOLD)) return new ItemStack(ModItems.GOLD_DUST.get(), 2);
        return ItemStack.EMPTY;
    }
}
