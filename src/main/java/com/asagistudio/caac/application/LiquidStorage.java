package com.asagistudio.caac.application;

import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * A Simple Liquid Storage on one PC port, counted by kind like the Simple Storage: {@link #KINDS} kinds of liquid and
 * {@link #CAPACITY_MB} mB in all. One liquid is one kind however much of it there is; one kind has no limit of its own.
 * It is kept in the PC when the card is taken out. A liquid cannot be dropped as an item, so it is lost when the PC
 * breaks.
 */
public final class LiquidStorage {
    /** How many kinds of liquid: as many as a large chest has slots. */
    public static final int KINDS = TransferSettings.LIQUID_STORAGE_KINDS;
    /** All of it together: 3,456 buckets. */
    public static final long CAPACITY_MB = TransferSettings.LIQUID_STORAGE_CAPACITY_MB;

    private final KindCounts<FluidResource> counts;

    public LiquidStorage(Runnable changed) { counts = new KindCounts<>(KINDS, CAPACITY_MB, changed); }

    public KindCounts<FluidResource> counts() { return counts; }
    /** How many kinds it holds. */
    public int kinds() { return counts.size(); }
    public FluidResource liquid(int index) { return index >= 0 && index < kinds() ? counts.kind(index) : FluidResource.EMPTY; }
    public int amount(int index) { return index >= 0 && index < kinds() ? (int) counts.amount(index) : 0; }
    public int amountOf(FluidResource liquid) { return (int) counts.amountOf(liquid); }
    /** Everything held, in mB. */
    public long total() { return counts.total(); }
    public boolean isEmpty() { return counts.isEmpty(); }
    /** Makes {@code liquid} {@code amount} mB, beyond the limits: for tests. */
    public void set(FluidResource liquid, long amount) {
        int index = counts.indexOf(liquid);
        counts.set(index < 0 ? counts.size() : index, liquid, amount);
    }
    /** Makes kind {@code index} {@code amount} mB of {@code liquid}, beyond the limits: for tests. */
    public void set(int index, FluidResource liquid, long amount) { counts.set(index, liquid, amount); }

    /** How many mB of {@code liquid}, up to {@code most}, fit: none of a new liquid once the kinds are full. */
    public int room(FluidResource liquid, int most) {
        if (liquid.isEmpty() || most <= 0) return 0;
        return (int) Math.min(most, counts.room(liquid));
    }
    /** Fills up to {@code most} mB of {@code liquid}, into its own kind; answers how much went in. */
    public int fill(FluidResource liquid, int most) {
        return liquid.isEmpty() ? 0 : (int) counts.add(liquid, most);
    }
    /** Takes up to {@code most} mB of {@code liquid} out; answers how much came out. */
    public int drain(FluidResource liquid, int most) {
        return liquid.isEmpty() ? 0 : (int) counts.remove(liquid, most);
    }
    /** The first liquid {@code wanted} accepts, as its index, or -1. */
    public int first(Predicate<FluidResource> wanted) {
        for (int index = 0; index < kinds(); index++) if (wanted.test(liquid(index))) return index;
        return -1;
    }

    /** Takes liquid sent over the network, never more than fits. It takes no items. */
    public final DataReceiver receiver = new DataReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return false; }
        @Override public void receive(ItemStack item) {}
        @Override public boolean takesItems() { return false; }
        @Override public boolean takesLiquids() { return true; }
        @Override public int liquidRoom(FluidResource liquid, int most) { return LiquidStorage.this.room(liquid, most); }
        @Override public int receiveLiquid(FluidResource liquid, int most) { return LiquidStorage.this.fill(liquid, Math.min(most, LiquidStorage.this.room(liquid, most))); }
    };

    /** One saved liquid and how many mB of it. */
    private record Saved(FluidResource liquid, long amount) {}
    private static final Codec<Saved> SAVED = RecordCodecBuilder.create(saved -> saved.group(
            FluidResource.CODEC.fieldOf("liquid").forGetter(Saved::liquid),
            Codec.LONG.fieldOf("amount").forGetter(Saved::amount)).apply(saved, Saved::new));

    public void save(ValueOutput out) {
        var list = out.list("liquids", SAVED);
        for (int index = 0; index < kinds(); index++) list.add(new Saved(liquid(index), amount(index)));
    }
    /** Loads what {@link #save} wrote; kinds past the limit, and empty ones, are left out. */
    public void load(ValueInput in) {
        counts.clear();
        for (var saved : in.listOrEmpty("liquids", SAVED).stream().toList()) {
            if (counts.size() >= KINDS) break;
            if (!saved.liquid().isEmpty() && saved.amount() > 0) counts.set(counts.size(), saved.liquid(), saved.amount());
        }
    }
}
