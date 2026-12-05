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
}
