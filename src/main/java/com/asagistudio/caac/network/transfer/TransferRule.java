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

    /** Whether {@code item} goes, by the mode: every item, or only the kinds the filter names (none while it is empty). */
    public static <K> boolean passes(FilterMode mode, Collection<K> filter, K item) {
        return mode == FilterMode.ALL || filter.contains(item);
    }
    /** Whether the filter stops everything: only the filter's items are to go, and it names none. */
    public static boolean filterEmptyStops(FilterMode mode, boolean filterEmpty) { return mode == FilterMode.LISTED && filterEmpty; }

    /**
     * Whether a consumer takes the next event out of its CraftMQ for a destination. Unlike a transporter, it asks every
     * destination, an exporter too, whether it can take the item now; when it cannot, the event stays in the topic.
     */
    public static boolean consumerTakes(boolean destinationHasRoom) { return destinationHasRoom; }
}
