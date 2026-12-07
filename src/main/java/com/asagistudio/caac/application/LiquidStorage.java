package com.asagistudio.caac.application;

import com.asagistudio.caac.network.transfer.DataReceiver;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * A Simple Liquid Storage on one PC port: {@link #SLOTS} slots like a large chest, each holding one kind of liquid up
 * to {@link #SLOT_MB} mB. Liquid goes first into slots that hold the same liquid, then into empty ones. It is kept in
 * the PC when the card is taken out. A liquid cannot be dropped as an item, so it is lost when the PC breaks.
 */
public final class LiquidStorage {
    /** As many slots as a large chest: 9 by 6. */
    public static final int SLOTS = 54;
    /** One slot holds 64 buckets, as a slot of a chest holds 64 items. */
    public static final int SLOT_MB = 64_000;
    /** All the slots together: 3,456 buckets. */
    public static final long CAPACITY_MB = (long) SLOTS * SLOT_MB;

    private final Runnable changed;
    private final FluidStacksResourceHandler slots = new FluidStacksResourceHandler(SLOTS, SLOT_MB) {
        @Override protected void onContentsChanged(int index, FluidStack previous) { changed.run(); }
    };

    public LiquidStorage(Runnable changed) { this.changed = changed; }

    public FluidResource liquid(int slot) { return slots.getResource(slot); }
    public int amount(int slot) { return (int) slots.getAmountAsLong(slot); }
    /** Everything held, in mB. */
    public long total() {
        long total = 0;
        for (int slot = 0; slot < SLOTS; slot++) total += amount(slot);
        return total;
    }
    public boolean isEmpty() { return total() == 0; }
    /** Puts {@code amount} mB of {@code liquid} in {@code slot} outright: for tests and loading. */
    public void set(int slot, FluidResource liquid, int amount) { slots.set(slot, liquid, amount); }

    /** How many mB of {@code liquid}, up to {@code most}, fit: room in its own slots and in empty ones. */
    public int room(FluidResource liquid, int most) {
        if (liquid.isEmpty()) return 0;
        long room = 0;
        for (int slot = 0; slot < SLOTS && room < most; slot++) {
            var held = liquid(slot);
            if (held.isEmpty() || held.equals(liquid)) room += SLOT_MB - amount(slot);
        }
        return (int) Math.min(most, room);
    }
    /** Fills up to {@code most} mB of {@code liquid}: its own slots first, then empty ones. Answers how much went in. */
    public int fill(FluidResource liquid, int most) { return fill(-1, liquid, most); }
    /**
     * Fills up to {@code most} mB of {@code liquid}, into {@code first} first when it is empty or holds that liquid,
     * then its own slots, then empty ones. Answers how much went in.
     */
    public int fill(int first, FluidResource liquid, int most) {
        if (liquid.isEmpty() || most <= 0) return 0;
        int filled = 0;
        try (var tx = Transaction.openRoot()) {
            if (first >= 0 && first < SLOTS) filled += slots.insert(first, liquid, most, tx);
            for (int slot = 0; slot < SLOTS && filled < most; slot++)
                if (liquid(slot).equals(liquid)) filled += slots.insert(slot, liquid, most - filled, tx);
            for (int slot = 0; slot < SLOTS && filled < most; slot++)
                if (liquid(slot).isEmpty()) filled += slots.insert(slot, liquid, most - filled, tx);
            tx.commit();
        }
        return filled;
    }
    /** Takes up to {@code most} mB out of {@code slot}; answers how much came out. */
    public int drain(int slot, int most) {
        var liquid = liquid(slot);
        if (liquid.isEmpty() || most <= 0) return 0;
        try (var tx = Transaction.openRoot()) {
            int drained = slots.extract(slot, liquid, most, tx);
            tx.commit();
            return drained;
        }
    }
    /** The first slot whose liquid {@code wanted} accepts, or -1. */
    public int first(Predicate<FluidResource> wanted) {
        for (int slot = 0; slot < SLOTS; slot++) if (!liquid(slot).isEmpty() && wanted.test(liquid(slot))) return slot;
        return -1;
    }

    /** Takes liquid sent over the network into the slots, never more than fits. It takes no items. */
    public final DataReceiver receiver = new DataReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return false; }
        @Override public void receive(ItemStack item) {}
        @Override public boolean takesItems() { return false; }
        @Override public boolean takesLiquids() { return true; }
        @Override public int liquidRoom(FluidResource liquid, int most) { return LiquidStorage.this.room(liquid, most); }
        @Override public int receiveLiquid(FluidResource liquid, int most) { return LiquidStorage.this.fill(liquid, Math.min(most, LiquidStorage.this.room(liquid, most))); }
    };

    public void save(ValueOutput out) { slots.serialize(out); }
    public void load(ValueInput in) {
        for (int slot = 0; slot < SLOTS; slot++) slots.set(slot, FluidResource.EMPTY, 0);
        slots.deserialize(in);
    }
}
