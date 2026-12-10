package com.asagistudio.caac.network.transfer;

import java.util.Locale;

/**
 * Liquid amounts and how they are shown. The network counts liquid in mB (1,000 mB = 1 B = one bucket). Slots and
 * totals show B, cut down to whole buckets (or tenths for a total), with "&lt;1" for a little; hovers, status lines and
 * buffers show mB. Room is weighed with 1,000 mB worth one item, so a topic of 6,912 holds items and liquid together.
 */
public final class LiquidUnits {
    private LiquidUnits() {}

    /** One bucket, in mB. */
    public static final int BUCKET = 1_000;
    /** The most liquid one send carries, in mB: one bucket, as one item is one send. */
    public static final int SEND_MB = BUCKET;
    /** What one item weighs against liquid: as much as {@link #BUCKET} mB. */
    public static final int ITEM_WEIGHT = BUCKET;

    /** Whole buckets, cut down: "21" for 21,500 mB, "&lt;1" for 1 to 999 mB, "0" for none. */
    public static String buckets(long mB) {
        if (mB > 0 && mB < BUCKET) return "<1";
        return String.format(Locale.US, "%,d", mB / BUCKET);
    }
    /** Buckets to a tenth, cut down: "349.9" for 349,950 mB; "0" for none, "&lt;0.1" for 1 to 99 mB. */
    public static String bucketsTenths(long mB) {
        if (mB > 0 && mB < BUCKET / 10) return "<0.1";
        long tenths = mB / (BUCKET / 10);
        return tenths % 10 == 0 ? String.format(Locale.US, "%,d", tenths / 10)
                : String.format(Locale.US, "%,d.%d", tenths / 10, tenths % 10);
    }
    /**
     * How full a Simple Liquid Storage is, as its screen shows it beside Sort: "349.9 / 3,456", buckets to a tenth
     * below 1,000 B and whole from there ("3,455 / 3,456"), without the unit so it stays clear of Sort.
     */
    public static String storageTotal(long mB, long capacityMB) {
        return (mB < 1_000L * BUCKET ? bucketsTenths(mB) : buckets(mB)) + " / " + buckets(capacityMB);
    }
    /** mB with thousands marked: "21,500". */
    public static String milli(long mB) { return String.format(Locale.US, "%,d", mB); }

    /** How many items' worth {@code weight} thousandths are, as {@link #buckets} shows them: whole, "&lt;1" for a little. */
    public static String units(long weight) { return buckets(weight); }

    /** How much of a kind weighing {@code weight} a room of {@code free} thousandths holds. */
    public static int fits(long free, int weight) { return (int) Math.min(Integer.MAX_VALUE, Math.max(0, free) / weight); }
}
