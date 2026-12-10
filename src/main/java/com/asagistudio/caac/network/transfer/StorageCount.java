package com.asagistudio.caac.network.transfer;

/**
 * How a storage slot shows how much it holds, in half-size digits at its bottom right (the hover tells the exact
 * figure): up to 9,999 as it is, without the thousands mark, then thousands with "k" ("12k").
 */
public final class StorageCount {
    private StorageCount() {}

    /** Items: "9999", then "12k" for 12,345. */
    public static String items(long count) {
        return count < 10_000 ? Long.toString(count) : count / 1_000 + "k";
    }
    /** Liquid in whole buckets, cut down: "&lt;1" for 1 to 999 mB, "9999", then "12k" for 12,000 B or more. */
    public static String buckets(long mB) {
        if (mB > 0 && mB < LiquidUnits.BUCKET) return "<1";
        return items(mB / LiquidUnits.BUCKET);
    }
}
