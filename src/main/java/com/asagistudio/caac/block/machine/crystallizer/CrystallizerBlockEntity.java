package com.asagistudio.caac.block.machine.crystallizer;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.MachineBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.item.material.MaterialTags;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Simple Crystallizer: one port (0). It grows four silicon into a wafer, and melts a defective chip back into two
 * silicon, so a failed exposure costs time and not the silicon. One piece every {@link #DURATION} ticks. Silicon and
 * defective chips have a material slot each, so silicon left short of a wafer never keeps a returned chip out; a
 * chip waiting is melted first, unless its silicon has no room and a wafer does. Two result slots keep the wafers and the silicon apart.
 */
public final class CrystallizerBlockEntity extends MachineBlockEntity {
    public static final Layout LAYOUT = new Layout(1, 0, 2, 2);
    /** Forty seconds a piece. */
    public static final int DURATION = 800;
    public static final int USE = 16;
    /** Silicon one wafer takes. */
    public static final int SILICON_PER_WAFER = 4;

    public CrystallizerBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.CRYSTALLIZER_ENTITY.get(), pos, state, LAYOUT, DURATION); }

    @Override protected int workUse() { return USE; }
    @Override public boolean isTool(ItemStack stack) { return false; }
    @Override public boolean acceptsWith(ItemStack tool, int index, ItemStack stack) {
        return index == 0 ? stack.is(MaterialTags.SILICON) : stack.is(ModItems.DEFECTIVE_CHIP.get());
    }
    @Override protected Optional<Work> work(int port) {
        var melt = input(port, 1).is(ModItems.DEFECTIVE_CHIP.get())
                ? Optional.of(new Work(new int[] {0, 1}, List.of(new ItemStack(ModItems.SILICON.get(), 2)))) : Optional.<Work>empty();
        var silicon = input(port, 0);
        var grow = silicon.is(MaterialTags.SILICON) && silicon.getCount() >= SILICON_PER_WAFER
                ? Optional.of(new Work(new int[] {SILICON_PER_WAFER, 0}, List.of(new ItemStack(ModItems.SILICON_WAFER.get())))) : Optional.<Work>empty();
        // A chip first; but a chip whose silicon has no room does not hold up a wafer that has.
        if (melt.isPresent() && (fitsAll(port, melt.get()) || grow.isEmpty() || !fitsAll(port, grow.get()))) return melt;
        return grow.isPresent() ? grow : melt;
    }
}
