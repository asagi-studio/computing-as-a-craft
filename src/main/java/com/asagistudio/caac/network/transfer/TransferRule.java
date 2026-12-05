package com.asagistudio.caac.network.transfer;

import java.util.Collection;

/**
 * What happens to an item on its way. A receiver that keeps data (a Simple Storage, a Simple CraftMQ) takes it only
 * when it has room; otherwise the item stays with the sender. An Item Exporter turns data back into items and takes
 * everything: what does not fit in its buffer drops above it.
 */
public final class TransferRule {
    public enum Outcome { SEND, KEEP }
    public enum Landing { STORED, DROPPED }

    private TransferRule() {}

    /** Whether the sender lets the item go. */
    public static Outcome decide(boolean keepsData, boolean hasRoom) {
        return !keepsData || hasRoom ? Outcome.SEND : Outcome.KEEP;
    }

    /** Where an item lands at an exporter: in its buffer when it fits, above it when it does not. */
    public static Landing land(boolean fitsBuffer) { return fitsBuffer ? Landing.STORED : Landing.DROPPED; }

    /** A filter passes everything while it is empty, and otherwise only the kinds it names. */
    public static <K> boolean passes(Collection<K> filter, K item) { return filter.isEmpty() || filter.contains(item); }
}
