package com.asagistudio.caac.network.transfer;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * An application that takes data sent over the network: one item at a time, or liquid up to
 * {@link LiquidUnits#SEND_MB} mB at a time. A receiver takes items, liquid, or both; what it does not take stays with
 * the sender ("takes no liquid", "takes no items").
 */
public interface DataReceiver {
    /** Whether one of {@code item} fits now. A receiver that takes no items answers false. */
    boolean hasRoom(ItemStack item);

    /** Takes one of {@code item}. Only an Item Exporter takes an item that has no room: it drops it above. */
    void receive(ItemStack item);

    /**
     * Whether the receiver keeps items as data (a storage or a queue). The sender keeps an item such a receiver has
     * no room for; an Item Exporter turns data back into items and takes everything.
     */
    default boolean keepsData() { return true; }

    /** Whether items are taken at all: a Simple Liquid Storage takes none. */
    default boolean takesItems() { return true; }
    /** Whether liquid is taken at all: a Simple Storage takes none. */
    default boolean takesLiquids() { return false; }
    /** How many mB of {@code liquid}, up to {@code most}, fit now. Liquid never overflows: what does not fit stays. */
    default int liquidRoom(FluidResource liquid, int most) { return 0; }
    /** Takes up to {@code most} mB of {@code liquid}, no more than {@link #liquidRoom} allows; answers how much it took. */
    default int receiveLiquid(FluidResource liquid, int most) { return 0; }

    /** Sends one of {@code item} by the {@link TransferRule}: answers whether it went. */
    default boolean offer(ItemStack item) {
        if (!takesItems()) return false;
        if (TransferRule.decide(keepsData(), hasRoom(item)) == TransferRule.Outcome.KEEP) return false;
        receive(item.copyWithCount(1));
        return true;
    }

    /** How much of {@code datum}, up to {@code most}, has room now: 0 or 1 item, or mB of liquid. An Item Exporter is asked too. */
    default int room(Datum datum, int most) {
        return switch (datum) {
            case Datum.Item item -> takesItems() && hasRoom(item.stack()) && most > 0 ? 1 : 0;
            case Datum.Liquid liquid -> takesLiquids() ? liquidRoom(liquid.resource(), most) : 0;
        };
    }
    /** Sends up to {@code most} of {@code datum}; answers how much went (items 0 or 1, liquid in mB). */
    default int offer(Datum datum, int most) {
        if (most <= 0) return 0;
        return switch (datum) {
            case Datum.Item item -> offer(item.stack()) ? 1 : 0;
            case Datum.Liquid liquid -> takesLiquids() ? receiveLiquid(liquid.resource(), most) : 0;
        };
    }
    /** Why {@code datum} does not go here: the receiver is full, or it takes no such data at all. */
    default TransferStatus refusal(Datum datum) {
        if (datum.liquid()) return takesLiquids() ? TransferStatus.FULL : TransferStatus.NO_LIQUIDS;
        return takesItems() ? TransferStatus.FULL : TransferStatus.NO_ITEMS;
    }
}
