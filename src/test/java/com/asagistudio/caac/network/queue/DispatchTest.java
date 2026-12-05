package com.asagistudio.caac.network.queue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DispatchTest {
    private static final List<Optional<String>> ROUTES = List.of(Optional.of("coal"), Optional.empty(), Optional.of("iron"));

    @Test
    public void findsTheFirstRouteForAKind() {
        assertEquals(0, Dispatch.routeOf(ROUTES, "coal"));
        assertEquals(2, Dispatch.routeOf(ROUTES, "iron"));
        assertEquals(-1, Dispatch.routeOf(ROUTES, "gold"));
        assertEquals(0, Dispatch.routeOf(List.of(Optional.of("coal"), Optional.of("coal")), "coal"));
    }

    @Test
    public void sendsTheOldestKindWhoseDestinationTakesIt() {
        var pick = Dispatch.choose(List.of("coal", "iron"), ROUTES, route -> true).orElseThrow();
        assertEquals(new Dispatch.Pick<>("coal", 0), pick);
    }

    @Test
    public void aFullDestinationLetsOtherKindsGoAhead() {
        var asked = new ArrayList<Integer>();
        var pick = Dispatch.choose(List.of("coal", "gold", "iron"), ROUTES, route -> { asked.add(route); return route != 0; });
        assertEquals(new Dispatch.Pick<>("iron", 2), pick.orElseThrow());
        assertEquals("each destination is asked once, unrouted kinds not at all", List.of(0, 2), asked);
        assertTrue(Dispatch.choose(List.of("coal"), ROUTES, route -> false).isEmpty());
    }

    @Test
    public void kindsNoRouteNamesStayInTheTopic() {
        var topic = new Topic<String>(10);
        for (var item : List.of("gold", "coal", "gold", "dirt")) topic.offer(item);
        assertEquals(3, Dispatch.unrouted(topic, ROUTES));
        assertTrue(Dispatch.choose(List.of("gold", "dirt"), ROUTES, route -> true).isEmpty());
    }

    @Test
    public void unroutedCountsManyKindsAsTheSlowWayDoes() {
        var topic = new Topic<String>(100_000);
        var random = new java.util.Random(4);
        for (int i = 0; i < 20_000; i++) topic.offer("item" + random.nextInt(500));
        topic.take("item7");
        topic.take("item300");
        // The plain definition: every kind no route names, counted on its own.
        int expected = 0;
        for (var kind : topic.kinds()) if (Dispatch.routeOf(ROUTES, kind) < 0) expected += topic.count(kind);
        assertEquals(expected, Dispatch.unrouted(topic, ROUTES));
        var named = List.of(Optional.of("item1"), Optional.<String>empty(), Optional.of("item2"));
        assertEquals(topic.size() - topic.count("item1") - topic.count("item2"), Dispatch.unrouted(topic, named));
        assertEquals(topic.size(), Dispatch.unrouted(topic, List.of()));
    }
}
