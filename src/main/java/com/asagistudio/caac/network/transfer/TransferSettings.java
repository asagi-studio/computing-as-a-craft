package com.asagistudio.caac.network.transfer;

/**
 * Every figure of item transport and the queue in one place, like {@link com.asagistudio.caac.power.PowerSettings}.
 * The values are provisional; they may become a config later.
 */
public final class TransferSettings {
    private TransferSettings() {}

    /** The ticks between two items at the Simple speed limit: 2.5 items a second, as fast as a hopper. */
    public static final int SIMPLE_INTERVAL = 8;
    /** How many slots an Item Importer or Item Exporter keeps for items on their way (9 before 2026-12-06): one slot at the Simple tier; the Basic tier is to add more. */
    public static final int BUFFER_SLOTS = 1;
    /** How many kinds of item one Simple Storage holds: as many as a large chest has slots. */
    public static final int STORAGE_KINDS = 54;
    /** How many items one Simple Storage holds in all, every kind together: two large chests' worth (2026-12-09). */
    public static final int STORAGE_CAPACITY = 6_912;
    /** How many kinds of liquid one Simple Liquid Storage holds. */
    public static final int LIQUID_STORAGE_KINDS = 54;
    /** How much liquid one Simple Liquid Storage holds in all, in mB: 3,456 buckets. */
    public static final long LIQUID_STORAGE_CAPACITY_MB = 3_456_000;
    /** How many items one Simple CraftMQ topic holds. */
    public static final int CRAFTMQ_CAPACITY = 6_912;
    /** How many routes a Simple Consumer has, each "one kind of item → one address". */
    public static final int CONSUMER_ROUTES = 3;
    /** How many filter slots a Simple Data Transporter has. */
    public static final int FILTER_SLOTS = 9;
    /** How many seconds the CraftMQ graphs look back. */
    public static final int HISTORY_SECONDS = 60;
    /** How long a consumer keeps its claim on a queue after it last read, in ticks. */
    public static final int CONSUMER_CLAIM_TICKS = 60;
    /** How many destinations a Simple Load Balancer shares out to. */
    public static final int BALANCER_ROWS = 8;
}
