package com.asagistudio.caac.network.transfer;

import net.minecraft.world.item.ItemStack;

/** An application that takes items sent over the network, one at a time. */
public interface ItemReceiver {
    /** Whether one of {@code item} fits now. */
    boolean hasRoom(ItemStack item);

    /** Takes one of {@code item}. Only an exporter takes an item that has no room: it drops it above. */
    void receive(ItemStack item);

    /**
     * Whether the receiver keeps items as data (a storage or a queue). The sender keeps an item such a receiver has
     * no room for; an exporter turns data back into items and takes everything.
     */
    default boolean keepsData() { return true; }

    /** Sends one of {@code item} by the {@link TransferRule}: answers whether it went. */
    default boolean offer(ItemStack item) {
        if (TransferRule.decide(keepsData(), hasRoom(item)) == TransferRule.Outcome.KEEP) return false;
        receive(item.copyWithCount(1));
        return true;
    }
}
