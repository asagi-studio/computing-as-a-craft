package com.asagistudio.caac.block.machine.exposure;

import com.asagistudio.caac.block.ModBlocks;
import com.asagistudio.caac.block.machine.MachineBlockEntity;
import com.asagistudio.caac.item.ModItems;
import com.asagistudio.caac.item.material.MaterialTags;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

/**
 * The Simple Exposure Machine. Its three mask slots are its ports 0, 1 and 2: what is sent to a port is exposed
 * through that port's mask, so the port a sender names decides the chip. A wafer and the mask's additive make two
 * chips, each good three times in four and otherwise defective. Masks do not wear. One wafer every
 * {@link #DURATION} ticks, the ports in turn.
 */
public final class ExposureBlockEntity extends MachineBlockEntity {
    public static final Layout LAYOUT = new Layout(3, 1, 2, 2);
    /** Fifteen seconds a wafer. */
    public static final int DURATION = 300;
    public static final int USE = 24;

    /** What a mask makes, and the additive it takes with each wafer: a tag, how many, and an item to name it by. */
    public record Mask(Item mask, Item chip, TagKey<Item> additive, int count, Item shown) {}

    private DoubleSupplier roll;

    public ExposureBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.EXPOSURE_ENTITY.get(), pos, state, LAYOUT, DURATION); }

    public static List<Mask> masks() {
        return List.of(new Mask(ModItems.LOGIC_MASK.get(), ModItems.LOGIC_CHIP.get(), Tags.Items.NUGGETS_GOLD, 1, Items.GOLD_NUGGET),
                new Mask(ModItems.MEMORY_MASK.get(), ModItems.MEMORY_CHIP.get(), Tags.Items.GEMS_LAPIS, 1, Items.LAPIS_LAZULI),
                new Mask(ModItems.IO_MASK.get(), ModItems.IO_CHIP.get(), MaterialTags.WIRES_COPPER, 2, ModItems.COPPER_WIRE.get()));
    }
    /** The mask {@code stack} is, if it is one. */
    public static Optional<Mask> mask(ItemStack stack) {
        return masks().stream().filter(mask -> stack.is(mask.mask())).findFirst();
    }

    @Override protected int workUse() { return USE; }
    @Override public boolean isTool(ItemStack stack) { return mask(stack).isPresent(); }
    @Override public boolean acceptsWith(ItemStack tool, int index, ItemStack stack) {
        var mask = mask(tool);
        if (mask.isEmpty()) return false;
        return index == 0 ? stack.is(ModItems.SILICON_WAFER.get()) : stack.is(mask.get().additive());
    }
    @Override protected Optional<Work> work(int port) {
        var mask = mask(tool(port));
        if (mask.isEmpty()) return Optional.empty();
        var wafer = input(port, 0);
        var additive = input(port, 1);
        if (!wafer.is(ModItems.SILICON_WAFER.get()) || !additive.is(mask.get().additive()) || additive.getCount() < mask.get().count()) return Optional.empty();
        // The kinds of chip it may make; outcomes() says how many of each.
        return Optional.of(new Work(new int[] {1, mask.get().count()},
                List.of(new ItemStack(mask.get().chip(), ChipYield.CHIPS), new ItemStack(ModItems.DEFECTIVE_CHIP.get(), ChipYield.CHIPS))));
    }
    /** Every yield a wafer may give: none good to all good. Each has to fit the results on its own, not all together. */
    @Override protected List<List<ItemStack>> outcomes(int port, Work work) {
        var all = new ArrayList<List<ItemStack>>();
        for (int good = 0; good <= ChipYield.CHIPS; good++) all.add(made(work, good));
        return all;
    }
    private static List<ItemStack> made(Work work, int good) {
        var made = new ArrayList<ItemStack>();
        if (good > 0) made.add(work.results().get(0).copyWithCount(good));
        if (good < ChipYield.CHIPS) made.add(work.results().get(1).copyWithCount(ChipYield.CHIPS - good));
        return made;
    }
    @Override protected List<ItemStack> finish(int port, Work work) {
        int good = ChipYield.good(ChipYield.CHIPS, roll != null ? roll : () -> getLevel().getRandom().nextDouble(), ChipYield.GOOD);
        return made(work, good);
    }
    /** For tests: the rolls that decide which chips come out good, in place of the world's randomness. */
    public void setRoll(DoubleSupplier roll) { this.roll = roll; }

    /** What the port's mask takes with each wafer: "Additive: Gold Nugget ×1", or that a mask goes in first. */
    @Override public Optional<Component> hint(ItemStack tool) {
        return Optional.of(mask(tool).map(mask -> Component.translatable("caac.machine.additive",
                        new ItemStack(mask.shown()).getHoverName(), Integer.toString(mask.count())))
                .orElseGet(() -> Component.translatable("caac.machine.no_mask")));
    }
}
