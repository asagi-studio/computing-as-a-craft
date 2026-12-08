package com.asagistudio.caac.network.queue;

import java.util.List;
import java.util.Optional;
import java.util.function.IntPredicate;

/**
 * How a Simple Consumer picks the next event: the kinds in the order of their oldest event, each sent by the first
 * route that names it. A kind whose destination cannot take it waits, and the next kind goes ahead; a kind no route
 * names stays in the topic.
 */
public final class Dispatch {
    /** The event to send: one of {@code kind}, by route {@code route}. */
    public record Pick<K>(K kind, int route) {}

    private Dispatch() {}

    /** The first route (by index) whose item is {@code kind}, or -1. Routes without an item are skipped. */
    public static <K> int routeOf(List<Optional<K>> routes, K kind) {
        for (int i = 0; i < routes.size(); i++) if (routes.get(i).filter(kind::equals).isPresent()) return i;
        return -1;
    }

    /**
     * Picks the oldest kind whose route's destination can take it. {@code ready} answers, by route index, whether
     * its destination can take an item now; it is asked at most once per route.
     */
    public static <K> Optional<Pick<K>> choose(List<K> kindsInOrder, List<Optional<K>> routes, IntPredicate ready) {
        var asked = new Boolean[routes.size()];
        for (var kind : kindsInOrder) {
            int route = routeOf(routes, kind);
            if (route < 0) continue;
            if (asked[route] == null) asked[route] = ready.test(route);
            if (asked[route]) return Optional.of(new Pick<>(kind, route));
        }
        return Optional.empty();
    }

    /**
     * How much of the topic no route names (its weight): it stays in the topic. It reads the topic's totals per kind,
     * not its runs, so a topic of many short runs costs no more than its kinds (a consumer counts this every move).
     */
    public static <K> long unrouted(Topic<K> topic, List<Optional<K>> routes) {
        long count = 0;
        for (var total : topic.totals().entrySet()) {
            if (routeOf(routes, total.getKey()) < 0) count += topic.weightOf(new Topic.Run<>(total.getKey(), 1)) * total.getValue();
        }
        return count;
    }
}
