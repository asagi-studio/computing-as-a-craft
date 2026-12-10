package com.asagistudio.caac.network.transfer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The half-size figure at a storage slot's bottom right, and how full a liquid storage is beside Sort. */
public final class StorageCountTest {
    @Test
    public void itemsUpTo9999AsTheyAreThenThousands() {
        assertEquals("2", StorageCount.items(2));
        assertEquals("3000", StorageCount.items(3_000));
        assertEquals("9999", StorageCount.items(9_999));
        assertEquals("10k", StorageCount.items(10_000));
        assertEquals("12k", StorageCount.items(12_345));
    }

    @Test
    public void liquidInWholeBucketsCutDown() {
        assertEquals("<1", StorageCount.buckets(1));
        assertEquals("<1", StorageCount.buckets(999));
        assertEquals("1", StorageCount.buckets(1_999));
        assertEquals("21", StorageCount.buckets(21_500));
        assertEquals("9999", StorageCount.buckets(9_999_999));
        assertEquals("12k", StorageCount.buckets(12_000_000));
        assertEquals("0", StorageCount.buckets(0));
    }

    @Test
    public void liquidStorageTotalBesideSort() {
        assertEquals("349.9 / 3,456", LiquidUnits.storageTotal(349_950, 3_456_000));
        assertEquals("<0.1 / 3,456", LiquidUnits.storageTotal(50, 3_456_000));
        assertEquals("999.9 / 3,456", LiquidUnits.storageTotal(999_999, 3_456_000));
        assertEquals("1,000 / 3,456", LiquidUnits.storageTotal(1_000_500, 3_456_000));
        assertEquals("3,456 / 3,456", LiquidUnits.storageTotal(3_456_000, 3_456_000));
    }
}
