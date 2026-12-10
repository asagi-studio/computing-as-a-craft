package com.asagistudio.caac.application;

import com.asagistudio.caac.network.transfer.DataReceiver;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A Simple Storage on one PC port, counted by kind: {@link TransferSettings#STORAGE_KINDS} kinds and
 * {@link TransferSettings#STORAGE_CAPACITY} items in all. A kind is an item down to its components (durability,
 * enchantments), so two unworn diamond swords are one kind of two, and a worn one is a kind of its own; an item that
 * stacks to 1 is counted like any other. One kind has no limit of its own. It is kept in the PC when the card is taken
 * out; when the PC breaks it drops, split into stacks of the item's own size.
 *
 * <p>As a {@link Container} it shows one kind per index, with all of it in one stack: a view for tests and tools. Code
 * that moves items uses {@link #insert} and {@link #extract}.
 */
public final class ItemStorage implements Container {
    private final KindCounts<ItemResource> counts;

    public ItemStorage(Runnable changed) {
        counts = new KindCounts<>(TransferSettings.STORAGE_KINDS, TransferSettings.STORAGE_CAPACITY, changed);
    }

    public KindCounts<ItemResource> counts() { return counts; }
    /** How many kinds it holds. */
    public int kinds() { return counts.size(); }
    public ItemResource kind(int index) { return counts.kind(index); }
    public int count(int index) { return (int) counts.amount(index); }
    public int countOf(ItemResource kind) { return (int) counts.amountOf(kind); }
    /** Every item held, all kinds together. */
    public int total() { return (int) counts.total(); }

    /** How many of {@code stack}'s kind go in now. */
    public int room(ItemStack stack) {
        return stack.isEmpty() ? 0 : (int) counts.room(ItemResource.of(stack));
    }
    /** Puts in as many of {@code stack} as there is room for (the stack itself is left as it is); answers how many went in. */
    public int insert(ItemStack stack) {
        return stack.isEmpty() ? 0 : (int) counts.add(ItemResource.of(stack), stack.getCount());
    }
    /** Takes out up to {@code most} of {@code kind}, as one stack that may be larger than the item stacks to. */
    public ItemStack extract(ItemResource kind, int most) {
        int taken = (int) counts.remove(kind, most);
        return taken == 0 ? ItemStack.EMPTY : kind.toStack(taken);
    }

    /** Takes items sent over the network while there is room for them. It takes no liquid. */
    public final DataReceiver receiver = new DataReceiver() {
        @Override public boolean hasRoom(ItemStack item) { return ItemStorage.this.room(item) > 0; }
        @Override public void receive(ItemStack item) { ItemStorage.this.insert(item.copyWithCount(1)); }
    };

    /** Drops everything at {@code pos}, in stacks no larger than each item stacks to. */
    public void drop(Level level, BlockPos pos) {
        for (int index = 0; index < kinds(); index++) {
            var kind = kind(index);
            int left = count(index), most = Math.max(1, kind.getMaxStackSize());
            while (left > 0) {
                int n = Math.min(left, most);
                // Whole stacks, not the random pieces a chest breaks into, so 130 cobblestone drop as 64, 64 and 2.
                var item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, kind.toStack(n));
                item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
                left -= n;
            }
        }
        counts.clear();
    }

    /** One saved kind and how many of it. */
    private record Saved(ItemResource kind, int count) {}
    private static final Codec<Saved> SAVED = RecordCodecBuilder.create(saved -> saved.group(
            ItemResource.CODEC.fieldOf("item").forGetter(Saved::kind),
            Codec.INT.fieldOf("count").forGetter(Saved::count)).apply(saved, Saved::new));

    public void save(ValueOutput out, String key) {
        var list = out.list(key, SAVED);
        for (int index = 0; index < kinds(); index++) list.add(new Saved(kind(index), count(index)));
    }
    /** Loads what {@link #save} wrote; kinds past the limit, and empty ones, are left out. */
    public void load(ValueInput in, String key) {
        counts.clear();
        for (var saved : in.listOrEmpty(key, SAVED).stream().toList()) {
            if (counts.size() >= counts.maxKinds()) break;
            if (!saved.kind().isEmpty() && saved.count() > 0) counts.set(counts.size(), saved.kind(), saved.count());
        }
    }

    // The Container view: one kind per index, all of it in one stack.
    @Override public int getContainerSize() { return TransferSettings.STORAGE_KINDS; }
    @Override public boolean isEmpty() { return counts.isEmpty(); }
    @Override public ItemStack getItem(int index) {
        return index >= 0 && index < kinds() ? kind(index).toStack(count(index)) : ItemStack.EMPTY;
    }
    @Override public ItemStack removeItem(int index, int count) {
        return index >= 0 && index < kinds() ? extract(kind(index), count) : ItemStack.EMPTY;
    }
    @Override public ItemStack removeItemNoUpdate(int index) {
        return index >= 0 && index < kinds() ? extract(kind(index), count(index)) : ItemStack.EMPTY;
    }
    /**
     * Makes {@code index} hold {@code stack}'s kind and count, beyond the limits; an index past the kinds held adds
     * the kind (to the same kind when it is held), and an empty stack takes the kind at {@code index} out.
     */
    @Override public void setItem(int index, ItemStack stack) {
        if (stack.isEmpty()) {
            if (index >= 0 && index < kinds()) counts.set(index, kind(index), 0);
            return;
        }
        counts.set(Math.max(0, index), ItemResource.of(stack), stack.getCount());
    }
    @Override public void setChanged() {}
    @Override public boolean stillValid(Player player) { return true; }
    @Override public void clearContent() { counts.clear(); }
}
