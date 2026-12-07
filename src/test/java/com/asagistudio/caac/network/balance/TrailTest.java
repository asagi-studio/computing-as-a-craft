package com.asagistudio.caac.network.balance;

import org.junit.Test;
import static org.junit.Assert.*;

public final class TrailTest {
    @Test
    public void aBalancerAlreadyOnTheWayClosesALoop() {
        var trail = Trail.start("A").enter("B").trail();
        assertEquals(Trail.Step.LOOP, trail.enter("A").step());
        assertEquals(Trail.Step.LOOP, trail.enter("B").step());
        assertEquals(Trail.Step.OK, trail.enter("C").step());
        assertEquals("entering does not change the trail it came from", 2, trail.depth());
    }

    @Test
    public void balancersStandSixteenDeepAtMost() {
        var trail = Trail.start(0);
        for (int i = 1; i < Trail.MAX_DEPTH; i++) {
            var entry = trail.enter(i);
            assertEquals("balancer " + (i + 1), Trail.Step.OK, entry.step());
            trail = entry.trail();
        }
        assertEquals(16, trail.depth());
        assertEquals("a seventeenth is too deep", Trail.Step.TOO_DEEP, trail.enter(99).step());
    }
}
