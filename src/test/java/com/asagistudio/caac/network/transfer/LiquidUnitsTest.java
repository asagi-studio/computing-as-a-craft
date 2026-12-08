package com.asagistudio.caac.network.transfer;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class LiquidUnitsTest {
    @Test
    public void slotsShowWholeBucketsCutDown() {
        assertEquals("0", LiquidUnits.buckets(0));
        assertEquals("<1", LiquidUnits.buckets(1));
        assertEquals("<1", LiquidUnits.buckets(999));
        assertEquals("1", LiquidUnits.buckets(1_000));
        assertEquals("21", LiquidUnits.buckets(21_999));
        assertEquals("64", LiquidUnits.buckets(64_000));
        assertEquals("3,456", LiquidUnits.buckets(3_456_000));
    }

    @Test
    public void totalsShowTenthsCutDown() {
        assertEquals("0", LiquidUnits.bucketsTenths(0));
        assertEquals("<0.1", LiquidUnits.bucketsTenths(99));
        assertEquals("0.1", LiquidUnits.bucketsTenths(100));
        assertEquals("349.9", LiquidUnits.bucketsTenths(349_999));
        assertEquals("350", LiquidUnits.bucketsTenths(350_000));
        assertEquals("3,456", LiquidUnits.bucketsTenths(3_456_000));
        assertEquals("1,234.5", LiquidUnits.bucketsTenths(1_234_567));
    }

    @Test
    public void hoversShowMilliBuckets() {
        assertEquals("21,500", LiquidUnits.milli(21_500));
        assertEquals("64,000", LiquidUnits.milli(64_000));
        assertEquals("0", LiquidUnits.milli(0));
    }

    @Test
    public void aThousandMilliBucketsWeighOneItem() {
        long capacity = (long) TransferSettings.CRAFTMQ_CAPACITY * LiquidUnits.ITEM_WEIGHT;
        assertEquals(TransferSettings.CRAFTMQ_CAPACITY, LiquidUnits.fits(capacity, LiquidUnits.ITEM_WEIGHT));
        assertEquals(6_912_000, LiquidUnits.fits(capacity, 1));
        // One item in, and the rest of the room for liquid is a bucket less.
        assertEquals(6_911_000, LiquidUnits.fits(capacity - LiquidUnits.ITEM_WEIGHT, 1));
        assertEquals(0, LiquidUnits.fits(999, LiquidUnits.ITEM_WEIGHT));
        assertEquals(0, LiquidUnits.fits(-5, 1));
        assertEquals("6,912", LiquidUnits.units(capacity));
        assertEquals("<1", LiquidUnits.units(500));
    }
}
