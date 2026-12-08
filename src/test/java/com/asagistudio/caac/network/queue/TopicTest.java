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

    /**
     * A little water, a little lava, a million times each: taking 1,000 mB of water reads only the runs up to where it
     * stops (about 2,000), not the whole topic, and does not shift the rest once per run.
     */
    @Test
    public void manyShortRunsTakeOnePass() {
        int pairs = 1_000_000;
        var topic = new Topic<String>(Long.MAX_VALUE, key -> 1);
        for (int i = 0; i < pairs; i++) {
            topic.offer("water");
            topic.offer("lava");
        }
        for (int send = 0; send < 20; send++) {
            long before = topic.runsRead();
            assertEquals(1_000, topic.take("water", 1_000));
            long read = topic.runsRead() - before;
            assertTrue("one take reads " + read + " runs", read <= 2_002);
        }
        assertEquals(pairs - 20_000, topic.count("water"));
        // The first 20,000 lava units now stand together in one run, ahead of the water and lava that still alternate.
        assertEquals(new Topic.Run<>("lava", 20_000), topic.view().getFirst());
        assertEquals((long) 2 * pairs - 20_000, topic.size());
    }
    /** Against a plain list of units: whatever is offered and taken, the runs, totals and order stay the same. */
    @Test
    public void matchesAPlainListOfUnits() {
        var random = new java.util.Random(7);
        var keys = List.of("water", "lava", "coal", "milk");
        var topic = new Topic<String>(500);
        var units = new java.util.ArrayList<String>();
        for (int step = 0; step < 20_000; step++) {
            var key = keys.get(random.nextInt(keys.size()));
            if (random.nextInt(3) > 0) {
                int count = 1 + random.nextInt(4);
                if (topic.offer(key, count)) for (int i = 0; i < count; i++) units.add(key);
            } else {
                int most = random.nextInt(8);
                int expected = 0;
                for (var it = units.iterator(); it.hasNext() && expected < most; ) if (it.next().equals(key)) { it.remove(); expected++; }
                assertEquals(expected, topic.take(key, most));
            }
            var runs = new java.util.ArrayList<Topic.Run<String>>();
            for (var unit : units) {
                if (!runs.isEmpty() && runs.getLast().key().equals(unit)) runs.set(runs.size() - 1, new Topic.Run<>(unit, runs.getLast().count() + 1));
                else runs.add(new Topic.Run<>(unit, 1));
            }
            assertEquals("step " + step, runs, topic.runs());
            for (var k : keys) assertEquals(units.stream().filter(k::equals).count(), topic.count(k));
            assertEquals(new java.util.ArrayList<>(new java.util.LinkedHashSet<>(units)), topic.kinds());
            assertEquals(units.size(), topic.size());
        }
    }

    /**
     * A full Simple CraftMQ of 1 mB runs, water and lava by turns: what a consumer does each send (its kinds, how much
     * of one waits, taking 1,000 mB, what no route names) does not read the whole topic.
     */
    @Test
    public void aConsumerSendDoesNotReadTheWholeTopic() {
        long capacity = 6_912_000;
        var topic = new Topic<String>(capacity, key -> 1);
        for (long i = 0; i < capacity / 2; i++) {
            topic.offer("water");
            topic.offer("lava");
        }
        var routes = List.of(java.util.Optional.of("water"));
        long start = topic.runsRead();
        for (int send = 0; send < 50; send++) {
            assertEquals(java.util.Set.of("water", "lava"), java.util.Set.copyOf(topic.kinds()));
            assertEquals(capacity / 2 - send * 1_000L, topic.count("water"));
            assertEquals(1_000, topic.take("water", 1_000));
            assertEquals(capacity / 2, Dispatch.unrouted(topic, routes));
        }
        // Counted, not timed: each send reads its kinds (two runs) and the runs up to where taking stops (about
        // 2,000), never the 6.9 million of the whole topic, however slow the machine.
        long read = topic.runsRead() - start;
        assertTrue("50 sends read " + read + " runs", read <= 50 * 2_010L);
    }
}
