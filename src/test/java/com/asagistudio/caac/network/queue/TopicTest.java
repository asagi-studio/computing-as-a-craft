package com.asagistudio.caac.network.queue;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TopicTest {
    @Test
    public void holdsUpToItsCapacity() {
        var topic = new Topic<String>(3);
        assertTrue(topic.offer("coal"));
        assertTrue(topic.offer("coal"));
        assertTrue(topic.offer("iron"));
        assertTrue(topic.full());
        assertFalse("a full topic takes nothing", topic.offer("coal"));
        assertEquals(3, topic.size());
    }

    @Test
    public void keepsOrderWithinAKindAndLetsOtherKindsPass() {
        var topic = new Topic<String>(100);
        for (var item : List.of("coal", "iron", "coal", "gold", "iron")) topic.offer(item);
        assertEquals("coal", topic.head().orElseThrow());
        assertEquals(List.of("coal", "iron", "gold"), topic.kinds());
        // The coal's destination is full: iron goes ahead of it.
        assertTrue(topic.take("iron"));
        assertEquals(List.of("coal", "gold", "iron"), topic.kinds());
        assertEquals(2, topic.count("coal"));
        assertFalse(topic.take("diamond"));
        assertEquals(4, topic.size());
    }

    @Test
    public void runsOfOneKindMergeWhenTheKindBetweenLeaves() {
        var topic = new Topic<String>(100);
        for (var item : List.of("coal", "iron", "coal")) topic.offer(item);
        assertEquals(3, topic.runs().size());
        topic.take("iron");
        assertEquals(List.of(new Topic.Run<>("coal", 2)), topic.runs());
    }

    @Test
    public void loadsSavedRunsUpToTheCapacity() {
        var topic = new Topic<String>(5);
        topic.load(List.of(new Topic.Run<>("coal", 4), new Topic.Run<>("iron", 4)));
        assertEquals(5, topic.size());
        assertEquals(1, topic.count("iron"));
        topic.clear();
        assertTrue(topic.isEmpty());
        assertTrue(topic.head().isEmpty());
    }

    @Test
    public void theSimpleCapacityIs6912Items() {
        assertEquals(6_912, com.asagistudio.caac.network.transfer.TransferSettings.CRAFTMQ_CAPACITY);
    }

    @Test
    public void itemsAndLiquidShareTheCapacityByWeight() {
        // An item weighs 1,000; a mB of water weighs 1. Room for three items.
        var topic = new Topic<String>(3_000, key -> key.equals("water") ? 1 : 1_000);
        assertTrue(topic.offer("coal"));
        assertTrue(topic.offer("water", 1_500));
        assertEquals(2_500, topic.size());
        assertEquals("half an item of room left: no coal fits", 0, topic.room("coal"));
        assertEquals(500, topic.room("water"));
        assertFalse("all or nothing", topic.offer("water", 501));
        assertTrue(topic.offer("water", 500));
        assertTrue(topic.full());
        // The water is one run of 2,000 mB: a send takes at most what it asks for, oldest first.
        assertEquals(2_000, topic.count("water"));
        assertEquals(1_000, topic.take("water", 1_000));
        assertEquals(1_000, topic.weightOf(topic.view().get(1)));
        assertEquals(1, topic.room("coal"));
        assertEquals(1_000, topic.take("water", 5_000));
        assertEquals(List.of("coal"), topic.kinds());
        assertEquals(1_000, topic.size());
    }
    @Test
    public void takingFromManyShortRunsJoinsWhatComesTogether() {
        var topic = new Topic<String>(100);
        for (var key : List.of("water", "lava", "water", "coal", "water", "lava", "lava")) topic.offer(key);
        assertEquals(3, topic.take("water", 3));
        assertEquals(List.of(new Topic.Run<>("lava", 1), new Topic.Run<>("coal", 1), new Topic.Run<>("lava", 2)), topic.runs());
        assertEquals(4, topic.size());
        topic.offer("water", 2);
        assertEquals(1, topic.take("coal", 5));
        assertEquals("the lava on either side of the coal is one run again",
                List.of(new Topic.Run<>("lava", 3), new Topic.Run<>("water", 2)), topic.runs());
        assertEquals(1, topic.take("water", 1));
        assertEquals(List.of(new Topic.Run<>("lava", 3), new Topic.Run<>("water", 1)), topic.runs());
        assertEquals(0, topic.take("coal", 1));
        assertEquals(0, topic.take("lava", 0));
    }

    /** A little water, a little lava, two million times: taking 1,000 mB of water is one pass, not a shift per run. */
    @Test(timeout = 5_000)
    public void manyShortRunsTakeOnePass() {
        int pairs = 1_000_000;
        var topic = new Topic<String>(Long.MAX_VALUE, key -> 1);
        for (int i = 0; i < pairs; i++) {
            topic.offer("water");
            topic.offer("lava");
        }
        for (int send = 0; send < 20; send++) assertEquals(1_000, topic.take("water", 1_000));
        assertEquals(pairs - 20_000, topic.count("water"));
        // The first 20,000 lava units now stand together in one run, ahead of the water and lava that still alternate.
        assertEquals(new Topic.Run<>("lava", 20_000), topic.view().getFirst());
        assertEquals((long) 2 * pairs - 20_000, topic.size());
    }
}
