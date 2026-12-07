package com.asagistudio.caac.network.balance;

import java.util.ArrayList;
import java.util.List;

/**
 * The load balancers a request has passed through, outermost first. A balancer may stand behind another, up to
 * {@link #MAX_DEPTH} deep, as many as a packet may cross routers; a balancer that is already on the trail closes a
 * loop and is not entered again.
 *
 * @param <K> what tells two balancers apart (a PC and its port)
 */
public record Trail<K>(List<K> stations) {
    /** How many balancers one request may pass through, the outermost included. */
    public static final int MAX_DEPTH = 16;

    public enum Step { OK, LOOP, TOO_DEEP }
    /** Where entering a balancer leads: on {@link Step#OK} the longer trail. */
    public record Entry<K>(Step step, Trail<K> trail) {}

    public Trail { stations = List.copyOf(stations); }

    public static <K> Trail<K> start(K first) { return new Trail<>(List.of(first)); }

    public int depth() { return stations.size(); }

    /** Enters the balancer {@code next}, behind the last one on the trail. */
    public Entry<K> enter(K next) {
        if (stations.contains(next)) return new Entry<>(Step.LOOP, this);
        if (stations.size() >= MAX_DEPTH) return new Entry<>(Step.TOO_DEEP, this);
        var longer = new ArrayList<>(stations);
        longer.add(next);
        return new Entry<>(Step.OK, new Trail<>(longer));
    }
}
